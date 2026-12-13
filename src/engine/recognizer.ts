export interface Point {
  x: number;
  y: number;
  strokeId: number;
}

export interface GestureTemplate {
  id: string;
  name: string;
  samples: Point[][][];
}

export interface RecognitionResult {
  templateId: string;
  name: string;
  score: number;
  distance: number;
}

const DEFAULT_NUM_POINTS = 32;
const MIN_PATH_LENGTH_PX = 34;
const SCORE_DISTANCE_SCALE = 0.62;

function euclideanDistance(a: Point, b: Point): number {
  return Math.hypot(a.x - b.x, a.y - b.y);
}

/**
 * Computes total path length across all strokes (ignoring jumps between strokes).
 */
export function computeTotalLength(strokes: Point[][]): number {
  let total = 0;
  for (const stroke of strokes) {
    for (let i = 1; i < stroke.length; i++) {
      total += euclideanDistance(stroke[i - 1], stroke[i]);
    }
  }
  return total;
}

/**
 * Applies lightweight moving-average smoothing to a stroke while preserving endpoints.
 */
export function smoothStroke(points: Point[]): Point[] {
  if (points.length < 3) return points;
  const result: Point[] = [{ ...points[0] }];
  for (let i = 1; i < points.length - 1; i++) {
    result.push({
      x: (points[i - 1].x + points[i].x * 2 + points[i + 1].x) / 4,
      y: (points[i - 1].y + points[i].y * 2 + points[i + 1].y) / 4,
      strokeId: points[i].strokeId,
    });
  }
  result.push({ ...points[points.length - 1] });
  return result;
}

/**
 * Computes unit direction vector from start to end of a stroke.
 */
function getStrokeDirection(stroke: Point[]): { dx: number; dy: number } | null {
  if (stroke.length < 2) return null;
  const start = stroke[0];
  const end = stroke[stroke.length - 1];
  const dx = end.x - start.x;
  const dy = end.y - start.y;
  const len = Math.hypot(dx, dy);
  if (len < 10) return null;
  return { dx: dx / len, dy: dy / len };
}

/**
 * Computes average directional penalty (0 = identical directions, 1 = opposite)
 * when candidate and sample have matching stroke counts.
 */
function computeDirectionPenalty(
  candidateStrokes: Point[][],
  sampleStrokes: Point[][]
): number {
  const validCand = candidateStrokes.filter((s) => s.length >= 2);
  const validSamp = sampleStrokes.filter((s) => s.length >= 2);
  if (validCand.length !== validSamp.length || validCand.length === 0) {
    return 0;
  }

  let penaltySum = 0;
  let counted = 0;
  for (let i = 0; i < validCand.length; i++) {
    const d1 = getStrokeDirection(validCand[i]);
    const d2 = getStrokeDirection(validSamp[i]);
    if (d1 && d2) {
      const dot = d1.dx * d2.dx + d1.dy * d2.dy;
      penaltySum += 0.5 * (1 - dot);
      counted++;
    }
  }

  return counted > 0 ? penaltySum / counted : 0;
}

/**
 * Resamples multi-stroke points into `n` evenly spaced points along the drawn strokes.
 */
function resampleStrokes(strokes: Point[][], n: number): Point[] {
  const cleanedStrokes = strokes
    .map((stroke, idx) =>
      stroke.map((p) => ({ x: p.x, y: p.y, strokeId: p.strokeId ?? idx }))
    )
    .filter((s) => s.length > 0);

  if (cleanedStrokes.length === 0) return [];

  const totalLen = computeTotalLength(cleanedStrokes);
  if (totalLen < 1e-5) {
    const p0 = cleanedStrokes[0][0];
    return Array.from({ length: n }, () => ({ ...p0 }));
  }

  const interval = totalLen / (n - 1);
  const resampled: Point[] = [{ ...cleanedStrokes[0][0] }];
  let accumulated = 0;

  for (const stroke of cleanedStrokes) {
    if (stroke.length === 1) continue;
    let prev = { ...stroke[0] };
    for (let i = 1; i < stroke.length; i++) {
      const curr = stroke[i];
      let segLen = euclideanDistance(prev, curr);
      while (accumulated + segLen >= interval && resampled.length < n) {
        const t = (interval - accumulated) / segLen;
        const nx = prev.x + t * (curr.x - prev.x);
        const ny = prev.y + t * (curr.y - prev.y);
        const newPt: Point = { x: nx, y: ny, strokeId: curr.strokeId };
        resampled.push(newPt);
        prev = newPt;
        segLen = euclideanDistance(prev, curr);
        accumulated = 0;
      }
      accumulated += segLen;
      prev = curr;
    }
  }

  while (resampled.length < n) {
    const lastStroke = cleanedStrokes[cleanedStrokes.length - 1];
    resampled.push({ ...lastStroke[lastStroke.length - 1] });
  }

  return resampled.slice(0, n);
}

/**
 * Normalizes a multi-stroke gesture into a uniform, aspect-preserving,
 * centroid-centered point cloud of `n` points.
 */
export function normalizePoints(
  strokes: Point[][],
  n: number = DEFAULT_NUM_POINTS
): Point[] {
  const resampled = resampleStrokes(strokes, n);
  if (resampled.length === 0) return [];

  let minX = Infinity;
  let maxX = -Infinity;
  let minY = Infinity;
  let maxY = -Infinity;

  for (const p of resampled) {
    if (p.x < minX) minX = p.x;
    if (p.x > maxX) maxX = p.x;
    if (p.y < minY) minY = p.y;
    if (p.y > maxY) maxY = p.y;
  }

  const size = Math.max(maxX - minX, maxY - minY, 1);

  const scaled = resampled.map((p) => ({
    x: (p.x - minX) / size,
    y: (p.y - minY) / size,
    strokeId: p.strokeId,
  }));

  let cx = 0;
  let cy = 0;
  for (const p of scaled) {
    cx += p.x;
    cy += p.y;
  }
  cx /= scaled.length;
  cy /= scaled.length;

  return scaled.map((p) => ({
    x: p.x - cx,
    y: p.y - cy,
    strokeId: p.strokeId,
  }));
}

/**
 * Greedy point-cloud matching distance from cloud A to cloud B.
 */
function cloudDistance(ptsA: Point[], ptsB: Point[], startIndex: number): number {
  const n = ptsA.length;
  const matched = new Uint8Array(n);
  let sum = 0;
  let i = startIndex;

  do {
    let minDist = Infinity;
    let bestIdx = -1;

    for (let j = 0; j < n; j++) {
      if (!matched[j]) {
        const d = euclideanDistance(ptsA[i], ptsB[j]);
        if (d < minDist) {
          minDist = d;
          bestIdx = j;
        }
      }
    }

    if (bestIdx !== -1) {
      matched[bestIdx] = 1;
      const weight = 1 - ((i - startIndex + n) % n) / n;
      sum += weight * minDist;
    }

    i = (i + 1) % n;
  } while (i !== startIndex);

  return sum;
}

/**
 * Bidirectional greedy cloud distance between two normalized point clouds.
 */
function greedyCloudMatch(ptsA: Point[], ptsB: Point[]): number {
  const n = ptsA.length;
  if (n === 0 || ptsB.length !== n) return Infinity;

  const eps = 0.5;
  const step = Math.max(1, Math.floor(Math.pow(n, 1 - eps)));
  const weightSum = (n + 1) / 2;
  let min = Infinity;

  for (let i = 0; i < n; i += step) {
    const d1 = cloudDistance(ptsA, ptsB, i);
    const d2 = cloudDistance(ptsB, ptsA, i);
    min = Math.min(min, d1, d2);
  }

  return min / weightSum;
}

/**
 * Recognizes a drawn multi-stroke gesture against a list of templates,
 * blending $P point-cloud distance with per-stroke direction similarity.
 */
export function recognizeGesture(
  strokes: Point[][],
  templates: GestureTemplate[],
  minScore: number = 0.58
): RecognitionResult | null {
  if (computeTotalLength(strokes) < MIN_PATH_LENGTH_PX) {
    return null;
  }

  const candidate = normalizePoints(strokes, DEFAULT_NUM_POINTS);
  if (candidate.length === 0) return null;

  let bestDistance = Infinity;
  let bestTemplate: GestureTemplate | null = null;

  for (const template of templates) {
    for (const sample of template.samples) {
      const normalizedSample = normalizePoints(sample, DEFAULT_NUM_POINTS);
      if (normalizedSample.length === 0) continue;

      const cloudDist = greedyCloudMatch(candidate, normalizedSample);
      const dirPenalty = computeDirectionPenalty(strokes, sample);
      const totalDist = cloudDist + 0.35 * dirPenalty;

      if (totalDist < bestDistance) {
        bestDistance = totalDist;
        bestTemplate = template;
      }
    }
  }

  if (!bestTemplate) return null;

  const score = Math.max(0, 1 - bestDistance / SCORE_DISTANCE_SCALE);
  if (score < minScore) {
    return null;
  }

  return {
    templateId: bestTemplate.id,
    name: bestTemplate.name,
    score,
    distance: bestDistance,
  };
}

/**
 * Converts a multi-stroke gesture into a smoothed SVG quadratic Bézier path string
 * for crisp mini-previews in the UI.
 */
export function strokesToSvgPath(
  strokes: Point[][],
  size: number = 48,
  padding: number = 6
): string {
  const valid = strokes.filter((s) => s.length > 0);
  if (valid.length === 0) return '';

  let minX = Infinity;
  let maxX = -Infinity;
  let minY = Infinity;
  let maxY = -Infinity;

  for (const stroke of valid) {
    for (const p of stroke) {
      if (p.x < minX) minX = p.x;
      if (p.x > maxX) maxX = p.x;
      if (p.y < minY) minY = p.y;
      if (p.y > maxY) maxY = p.y;
    }
  }

  const width = maxX - minX;
  const height = maxY - minY;
  const maxDim = Math.max(width, height, 1);
  const drawSize = size - padding * 2;
  const scale = drawSize / maxDim;

  const offsetX = padding + (drawSize - width * scale) / 2;
  const offsetY = padding + (drawSize - height * scale) / 2;

  const commands: string[] = [];

  for (const stroke of valid) {
    const mapped = stroke.map((p) => ({
      x: offsetX + (p.x - minX) * scale,
      y: offsetY + (p.y - minY) * scale,
    }));

    if (mapped.length === 1) {
      commands.push(`M${mapped[0].x.toFixed(1)} ${mapped[0].y.toFixed(1)}`);
      continue;
    }

    commands.push(`M${mapped[0].x.toFixed(1)} ${mapped[0].y.toFixed(1)}`);
    if (mapped.length === 2) {
      commands.push(`L${mapped[1].x.toFixed(1)} ${mapped[1].y.toFixed(1)}`);
      continue;
    }

    for (let i = 1; i < mapped.length - 1; i++) {
      const mx = ((mapped[i].x + mapped[i + 1].x) / 2).toFixed(1);
      const my = ((mapped[i].y + mapped[i + 1].y) / 2).toFixed(1);
      commands.push(
        `Q${mapped[i].x.toFixed(1)} ${mapped[i].y.toFixed(1)} ${mx} ${my}`
      );
    }
    const last = mapped[mapped.length - 1];
    commands.push(`L${last.x.toFixed(1)} ${last.y.toFixed(1)}`);
  }

  return commands.join(' ');
}
