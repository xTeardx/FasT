import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { FastTouchSettings, GestureBinding, TriggerZone } from '../data/defaultGestures';
import { APP_MAP, MockApp } from '../data/mockApps';
import {
  computeTotalLength,
  Point,
  recognizeGesture,
  RecognitionResult,
} from '../engine/recognizer';
import { ThumbCloud } from './ThumbCloud';

interface GestureOverlayProps {
  screenRef: React.RefObject<HTMLDivElement>;
  gestures: GestureBinding[];
  settings: FastTouchSettings;
  enabled: boolean;
  onLaunchApp: (app: MockApp) => void;
}

interface SparkleParticle {
  x: number;
  y: number;
  vx: number;
  vy: number;
  life: number;
  maxLife: number;
  size: number;
  color: string;
}

type OverlayPhase = 'idle' | 'drawing' | 'cloud';

const SPARKLE_COLORS = ['#4285F4', '#34A853', '#FBBC05', '#EA4335', '#FFFFFF'];
const WAKE_DISTANCE_PX = 14;
const MULTI_STROKE_WINDOW_MS = 520;
const DWELL_RADIUS_PX = 11;
const MIN_DWELL_PATH_PX = 42;
const MAGNET_RADIUS_PX = 46;
const EMA_ALPHA = 0.42;
const MIN_POINT_SPACING_PX = 4;

function isPointInZone(
  x: number,
  y: number,
  width: number,
  height: number,
  zone: TriggerZone
): boolean {
  if (!zone.enabled) return true;
  if (width <= 0 || height <= 0) return true;
  const px = (x / width) * 100;
  const py = (y / height) * 100;
  return (
    px >= zone.x &&
    px <= zone.x + zone.width &&
    py >= zone.y &&
    py <= zone.y + zone.height
  );
}

/**
 * Traces a smooth quadratic Bézier midpoint spline for a stroke.
 */
function traceSmoothSpline(ctx: CanvasRenderingContext2D, stroke: Point[]) {
  if (stroke.length < 2) return;
  ctx.beginPath();
  ctx.moveTo(stroke[0].x, stroke[0].y);
  if (stroke.length === 2) {
    ctx.lineTo(stroke[1].x, stroke[1].y);
    return;
  }
  for (let i = 1; i < stroke.length - 1; i++) {
    const midX = (stroke[i].x + stroke[i + 1].x) / 2;
    const midY = (stroke[i].y + stroke[i + 1].y) / 2;
    ctx.quadraticCurveTo(stroke[i].x, stroke[i].y, midX, midY);
  }
  const last = stroke[stroke.length - 1];
  ctx.lineTo(last.x, last.y);
}

export const GestureOverlay: React.FC<GestureOverlayProps> = ({
  screenRef,
  gestures,
  settings,
  enabled,
  onLaunchApp,
}) => {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);

  const phaseRef = useRef<OverlayPhase>('idle');
  const [phase, setPhase] = useState<OverlayPhase>('idle');

  const strokesRef = useRef<Point[][]>([]);
  const currentStrokeRef = useRef<Point[]>([]);
  const emaPointRef = useRef<{ x: number; y: number } | null>(null);
  const particlesRef = useRef<SparkleParticle[]>([]);

  const isPointerDownRef = useRef(false);
  const activePointerIdRef = useRef<number | null>(null);
  const downStartRef = useRef<{ x: number; y: number } | null>(null);
  const suppressNextClickRef = useRef(false);
  const multiStrokeTimerRef = useRef<number | null>(null);

  const dwellAnchorRef = useRef<{ x: number; y: number; startTime: number } | null>(
    null
  );

  const [containerSize, setContainerSize] = useState({ width: 390, height: 844 });
  const [cloudState, setCloudState] = useState<{
    gesture: GestureBinding;
    score: number;
    anchorX: number;
    anchorY: number;
    oneStrokeActive: boolean;
  } | null>(null);
  const [hoveredAppId, setHoveredAppId] = useState<string | null>(null);

  const templates = useMemo(
    () =>
      gestures.map((g) => ({
        id: g.id,
        name: g.name,
        samples: g.samples,
      })),
    [gestures]
  );

  const setPhaseSync = useCallback((next: OverlayPhase) => {
    phaseRef.current = next;
    setPhase(next);
  }, []);

  const vibrate = useCallback(
    (ms: number) => {
      if (settings.haptics && typeof navigator !== 'undefined' && navigator.vibrate) {
        navigator.vibrate(ms);
      }
    },
    [settings.haptics]
  );

  const clearMultiStrokeTimer = useCallback(() => {
    if (multiStrokeTimerRef.current !== null) {
      window.clearTimeout(multiStrokeTimerRef.current);
      multiStrokeTimerRef.current = null;
    }
  }, []);

  const resetToIdle = useCallback(() => {
    clearMultiStrokeTimer();
    strokesRef.current = [];
    currentStrokeRef.current = [];
    emaPointRef.current = null;
    isPointerDownRef.current = false;
    activePointerIdRef.current = null;
    downStartRef.current = null;
    dwellAnchorRef.current = null;
    setCloudState(null);
    setHoveredAppId(null);
    setPhaseSync('idle');
  }, [clearMultiStrokeTimer, setPhaseSync]);

  // Reset if disabled (e.g. navigated to Studio or Settings)
  useEffect(() => {
    if (!enabled) {
      resetToIdle();
    }
  }, [enabled, resetToIdle]);

  const getLocalCoords = useCallback(
    (clientX: number, clientY: number) => {
      const rect = screenRef.current?.getBoundingClientRect();
      if (!rect) return { x: clientX, y: clientY };
      return {
        x: clientX - rect.left,
        y: clientY - rect.top,
      };
    },
    [screenRef]
  );

  // Measure container & resize high-DPI canvas
  useEffect(() => {
    const updateSize = () => {
      const container = screenRef.current;
      const canvas = canvasRef.current;
      if (!container || !canvas) return;
      const rect = container.getBoundingClientRect();
      setContainerSize({ width: rect.width, height: rect.height });

      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      canvas.width = Math.round(rect.width * dpr);
      canvas.height = Math.round(rect.height * dpr);
      const ctx = canvas.getContext('2d');
      if (ctx) {
        ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      }
    };

    updateSize();
    window.addEventListener('resize', updateSize);
    return () => window.removeEventListener('resize', updateSize);
  }, [screenRef]);

  const spawnParticles = useCallback((x: number, y: number, count: number = 1) => {
    for (let i = 0; i < count; i++) {
      const angle = Math.random() * Math.PI * 2;
      const speed = 0.35 + Math.random() * 1.1;
      particlesRef.current.push({
        x: x + (Math.random() - 0.5) * 4,
        y: y + (Math.random() - 0.5) * 4,
        vx: Math.cos(angle) * speed,
        vy: Math.sin(angle) * speed,
        life: 0,
        maxLife: 16 + Math.random() * 12,
        size: 1.4 + Math.random() * 2,
        color: SPARKLE_COLORS[Math.floor(Math.random() * SPARKLE_COLORS.length)],
      });
    }
    if (particlesRef.current.length > 70) {
      particlesRef.current.splice(0, particlesRef.current.length - 70);
    }
  }, []);

  const openCloudForMatch = useCallback(
    (
      match: RecognitionResult,
      anchorX: number,
      anchorY: number,
      oneStrokeActive: boolean
    ) => {
      const binding = gestures.find((g) => g.id === match.templateId);
      if (!binding) return;
      clearMultiStrokeTimer();
      vibrate(18);
      setCloudState({
        gesture: binding,
        score: match.score,
        anchorX,
        anchorY,
        oneStrokeActive,
      });
      setPhaseSync('cloud');
    },
    [clearMultiStrokeTimer, gestures, setPhaseSync, vibrate]
  );

  const updateHoveredIcon = useCallback(
    (clientX: number, clientY: number) => {
      const container = screenRef.current;
      if (!container) return;
      const buttons = container.querySelectorAll<HTMLElement>('[data-cloud-app-id]');
      let bestId: string | null = null;
      let bestDist = MAGNET_RADIUS_PX;

      buttons.forEach((btn) => {
        const rect = btn.getBoundingClientRect();
        const cx = rect.left + rect.width / 2;
        const cy = rect.top + rect.height / 2;
        const dist = Math.hypot(clientX - cx, clientY - cy);
        if (dist < bestDist) {
          bestDist = dist;
          bestId = btn.dataset.cloudAppId || null;
        }
      });

      setHoveredAppId((prev) => {
        if (prev !== bestId && bestId) {
          vibrate(12);
        }
        return bestId;
      });
    },
    [screenRef, vibrate]
  );

  // Background capture listeners on `.pixel-screen`
  useEffect(() => {
    const screenEl = screenRef.current;
    if (!screenEl || !enabled) return;

    const handlePointerDown = (e: PointerEvent) => {
      const target = e.target as HTMLElement | null;
      if (target?.closest('[data-no-gesture="true"]')) return;

      // If cloud is open in tap mode, tapping outside dismisses it
      if (phaseRef.current === 'cloud') return;

      const pt = getLocalCoords(e.clientX, e.clientY);

      // Only wake up from idle if touch starts inside the configured Trigger Zone
      if (phaseRef.current === 'idle') {
        const rect = screenEl.getBoundingClientRect();
        if (
          !isPointInZone(
            pt.x,
            pt.y,
            rect.width,
            rect.height,
            settings.triggerZone
          )
        ) {
          return;
        }
      }

      isPointerDownRef.current = true;
      activePointerIdRef.current = e.pointerId;
      downStartRef.current = pt;
      emaPointRef.current = pt;

      // If we are in the multi-stroke grace window, immediately start a new stroke!
      if (phaseRef.current === 'drawing') {
        clearMultiStrokeTimer();
        const newStroke: Point[] = [
          { x: pt.x, y: pt.y, strokeId: strokesRef.current.length },
        ];
        strokesRef.current = [...strokesRef.current, newStroke];
        currentStrokeRef.current = newStroke;
        dwellAnchorRef.current = { x: pt.x, y: pt.y, startTime: performance.now() };
        spawnParticles(pt.x, pt.y, 2);
      }
    };

    const handlePointerMove = (e: PointerEvent) => {
      if (!isPointerDownRef.current) return;
      if (
        activePointerIdRef.current !== null &&
        e.pointerId !== activePointerIdRef.current
      ) {
        return;
      }

      // One-stroke cloud selection
      if (phaseRef.current === 'cloud' && cloudState?.oneStrokeActive) {
        updateHoveredIcon(e.clientX, e.clientY);
        return;
      }

      const rawPt = getLocalCoords(e.clientX, e.clientY);

      // Wake up from idle once pointer moves >= WAKE_DISTANCE_PX
      if (phaseRef.current === 'idle' && downStartRef.current) {
        const dist = Math.hypot(
          rawPt.x - downStartRef.current.x,
          rawPt.y - downStartRef.current.y
        );
        if (dist < WAKE_DISTANCE_PX) return;

        suppressNextClickRef.current = true;
        setPhaseSync('drawing');
        const startPt = downStartRef.current;
        const smoothX = startPt.x + EMA_ALPHA * (rawPt.x - startPt.x);
        const smoothY = startPt.y + EMA_ALPHA * (rawPt.y - startPt.y);
        emaPointRef.current = { x: smoothX, y: smoothY };

        const firstStroke: Point[] = [
          { x: startPt.x, y: startPt.y, strokeId: 0 },
          { x: smoothX, y: smoothY, strokeId: 0 },
        ];
        strokesRef.current = [firstStroke];
        currentStrokeRef.current = firstStroke;
        dwellAnchorRef.current = {
          x: smoothX,
          y: smoothY,
          startTime: performance.now(),
        };
        vibrate(8);
        spawnParticles(smoothX, smoothY, 2);
        return;
      }

      if (phaseRef.current !== 'drawing') return;

      const prevEma = emaPointRef.current || rawPt;
      const sx = prevEma.x + EMA_ALPHA * (rawPt.x - prevEma.x);
      const sy = prevEma.y + EMA_ALPHA * (rawPt.y - prevEma.y);
      emaPointRef.current = { x: sx, y: sy };

      const stroke = currentStrokeRef.current;
      const last = stroke[stroke.length - 1];
      if (last && Math.hypot(sx - last.x, sy - last.y) < MIN_POINT_SPACING_PX) {
        return;
      }

      stroke.push({
        x: sx,
        y: sy,
        strokeId: Math.max(0, strokesRef.current.length - 1),
      });
      spawnParticles(sx, sy, 1);

      if (dwellAnchorRef.current) {
        const d = Math.hypot(
          sx - dwellAnchorRef.current.x,
          sy - dwellAnchorRef.current.y
        );
        if (d > DWELL_RADIUS_PX) {
          dwellAnchorRef.current = {
            x: sx,
            y: sy,
            startTime: performance.now(),
          };
        }
      }
    };

    const handlePointerUp = (e: PointerEvent) => {
      if (!isPointerDownRef.current) return;
      if (
        activePointerIdRef.current !== null &&
        e.pointerId !== activePointerIdRef.current
      ) {
        return;
      }

      isPointerDownRef.current = false;
      activePointerIdRef.current = null;
      downStartRef.current = null;
      dwellAnchorRef.current = null;

      if (phaseRef.current === 'cloud' && cloudState?.oneStrokeActive) {
        if (hoveredAppId && APP_MAP[hoveredAppId]) {
          vibrate(24);
          const targetApp = APP_MAP[hoveredAppId];
          resetToIdle();
          onLaunchApp(targetApp);
        } else {
          resetToIdle();
        }
        return;
      }

      if (phaseRef.current !== 'drawing') return;

      // Wait briefly (`MULTI_STROKE_WINDOW_MS`) so user can lift finger & add another stroke!
      clearMultiStrokeTimer();
      const releaseFallback = getLocalCoords(e.clientX, e.clientY);

      multiStrokeTimerRef.current = window.setTimeout(() => {
        const strokes = strokesRef.current;
        const totalLen = computeTotalLength(strokes);
        if (totalLen < 34) {
          resetToIdle();
          return;
        }

        const match = recognizeGesture(strokes, templates, 0.58);
        const lastStroke = strokes[strokes.length - 1];
        const anchor = lastStroke?.[lastStroke.length - 1] || releaseFallback;

        if (match) {
          openCloudForMatch(match, anchor.x, anchor.y, false);
        } else {
          resetToIdle();
        }
      }, MULTI_STROKE_WINDOW_MS);
    };

    const handleClickCapture = (e: MouseEvent) => {
      const target = e.target as HTMLElement | null;
      if (
        suppressNextClickRef.current ||
        phaseRef.current === 'drawing' ||
        (phaseRef.current === 'cloud' &&
          !target?.closest('.thumb-cloud-wrapper'))
      ) {
        suppressNextClickRef.current = false;
        e.preventDefault();
        e.stopPropagation();
      }
    };

    screenEl.addEventListener('pointerdown', handlePointerDown, true);
    window.addEventListener('pointermove', handlePointerMove);
    window.addEventListener('pointerup', handlePointerUp);
    window.addEventListener('pointercancel', handlePointerUp);
    screenEl.addEventListener('click', handleClickCapture, true);

    return () => {
      screenEl.removeEventListener('pointerdown', handlePointerDown, true);
      window.removeEventListener('pointermove', handlePointerMove);
      window.removeEventListener('pointerup', handlePointerUp);
      window.removeEventListener('pointercancel', handlePointerUp);
      screenEl.removeEventListener('click', handleClickCapture, true);
    };
  }, [
    clearMultiStrokeTimer,
    cloudState,
    enabled,
    getLocalCoords,
    hoveredAppId,
    onLaunchApp,
    openCloudForMatch,
    resetToIdle,
    screenRef,
    setPhaseSync,
    settings.triggerZone,
    spawnParticles,
    templates,
    updateHoveredIcon,
    vibrate,
  ]);

  // Main render + one-stroke dwell loop
  useEffect(() => {
    let rafId = 0;

    const render = (now: number) => {
      const canvas = canvasRef.current;
      const ctx = canvas?.getContext('2d');
      if (canvas && ctx) {
        ctx.clearRect(0, 0, containerSize.width, containerSize.height);

        const allStrokes = strokesRef.current;
        if (allStrokes.length > 0 && phaseRef.current === 'drawing') {
          ctx.save();
          ctx.lineCap = 'round';
          ctx.lineJoin = 'round';

          const grad = ctx.createLinearGradient(
            0,
            0,
            containerSize.width,
            containerSize.height
          );
          grad.addColorStop(0, '#4285F4');
          grad.addColorStop(0.35, '#34A853');
          grad.addColorStop(0.68, '#FBBC05');
          grad.addColorStop(1, '#EA4335');

          for (const stroke of allStrokes) {
            if (stroke.length < 2) continue;

            traceSmoothSpline(ctx, stroke);
            ctx.strokeStyle = grad;
            ctx.lineWidth = 11;
            ctx.shadowColor = '#4285F4';
            ctx.shadowBlur = 16;
            ctx.globalAlpha = 0.52;
            ctx.stroke();

            traceSmoothSpline(ctx, stroke);
            ctx.strokeStyle = '#FFFFFF';
            ctx.lineWidth = 3.8;
            ctx.shadowColor = '#FFFFFF';
            ctx.shadowBlur = 7;
            ctx.globalAlpha = 0.96;
            ctx.stroke();
          }
          ctx.restore();
        }

        // Sparkle particles
        const nextParticles: SparkleParticle[] = [];
        for (const p of particlesRef.current) {
          p.x += p.vx;
          p.y += p.vy;
          p.life += 1;
          if (p.life < p.maxLife) {
            nextParticles.push(p);
            const alpha = 1 - p.life / p.maxLife;
            ctx.save();
            ctx.globalAlpha = alpha * 0.85;
            ctx.fillStyle = p.color;
            ctx.shadowColor = p.color;
            ctx.shadowBlur = 5;
            ctx.beginPath();
            ctx.arc(p.x, p.y, p.size * alpha, 0, Math.PI * 2);
            ctx.fill();
            ctx.restore();
          }
        }
        particlesRef.current = nextParticles;

        // One-stroke dwell ring
        if (
          settings.selectionMode === 'one-stroke' &&
          isPointerDownRef.current &&
          phaseRef.current === 'drawing' &&
          dwellAnchorRef.current
        ) {
          const totalLen = computeTotalLength(strokesRef.current);
          if (totalLen >= MIN_DWELL_PATH_PX) {
            const elapsed = now - dwellAnchorRef.current.startTime;
            const progress = Math.min(1, elapsed / settings.dwellMs);

            if (progress > 0.15) {
              const { x, y } = dwellAnchorRef.current;
              ctx.save();
              ctx.beginPath();
              ctx.arc(
                x,
                y,
                22,
                -Math.PI / 2,
                -Math.PI / 2 + Math.PI * 2 * progress
              );
              ctx.strokeStyle = '#8AB4F8';
              ctx.lineWidth = 3.5;
              ctx.lineCap = 'round';
              ctx.shadowColor = '#4285F4';
              ctx.shadowBlur = 10;
              ctx.stroke();
              ctx.restore();
            }

            if (progress >= 1) {
              const match = recognizeGesture(strokesRef.current, templates, 0.58);
              if (match) {
                openCloudForMatch(
                  match,
                  dwellAnchorRef.current.x,
                  dwellAnchorRef.current.y,
                  true
                );
              } else {
                dwellAnchorRef.current.startTime = now;
              }
            }
          }
        }
      }

      rafId = requestAnimationFrame(render);
    };

    rafId = requestAnimationFrame(render);
    return () => cancelAnimationFrame(rafId);
  }, [
    containerSize.height,
    containerSize.width,
    openCloudForMatch,
    settings.dwellMs,
    settings.selectionMode,
    templates,
  ]);

  return (
    <div
      className={`ambient-gesture-layer is-${phase}`}
      onPointerDown={() => {
        if (phase === 'cloud' && !cloudState?.oneStrokeActive) {
          resetToIdle();
        }
      }}
    >
      {/* Minimal 4-color Circle-to-Search edge wash (only visible while drawing/cloud) */}
      {phase !== 'idle' && <div className="cts-ambient-wash" aria-hidden="true" />}

      {/* High-DPI Liquid Ink Canvas */}
      <canvas ref={canvasRef} className="gesture-canvas" />

      {/* Minimal Floating Thumb Cloud */}
      {phase === 'cloud' && cloudState && (
        <ThumbCloud
          gesture={cloudState.gesture}
          anchorX={cloudState.anchorX}
          anchorY={cloudState.anchorY}
          containerWidth={containerSize.width}
          containerHeight={containerSize.height}
          hoveredAppId={hoveredAppId}
          oneStrokeActive={cloudState.oneStrokeActive}
          onSelectApp={(app) => {
            vibrate(20);
            resetToIdle();
            onLaunchApp(app);
          }}
        />
      )}
    </div>
  );
};
