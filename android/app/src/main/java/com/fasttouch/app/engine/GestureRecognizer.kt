package com.fasttouch.app.engine

import java.util.IdentityHashMap
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class Point(
    val x: Float,
    val y: Float,
    val strokeId: Int = 0
)

data class GestureTemplate(
    val id: String,
    val name: String,
    val samples: List<List<List<Point>>>
)

data class RecognitionResult(
    val templateId: String,
    val name: String,
    val score: Float,
    val distance: Float
)

object GestureRecognizer {
    private const val DEFAULT_NUM_POINTS = 32
    private const val MIN_PATH_LENGTH_PX = 36f
    private const val SCORE_DISTANCE_SCALE = 0.62f

    private val sampleCache = IdentityHashMap<List<List<Point>>, List<Point>>()

    private fun normalizedSample(sample: List<List<Point>>): List<Point> =
        synchronized(sampleCache) {
            sampleCache[sample] ?: normalizePoints(sample, DEFAULT_NUM_POINTS).also {
                if (sampleCache.size > 256) sampleCache.clear()
                sampleCache[sample] = it
            }
        }

    private fun euclidean(a: Point, b: Point): Float =
        hypot(a.x - b.x, a.y - b.y)

    fun computeTotalLength(strokes: List<List<Point>>): Float {
        var total = 0f
        for (stroke in strokes) {
            for (i in 1 until stroke.size) {
                total += euclidean(stroke[i - 1], stroke[i])
            }
        }
        return total
    }

    private fun getStrokeDirection(stroke: List<Point>): Pair<Float, Float>? {
        if (stroke.size < 2) return null
        val start = stroke.first()
        val end = stroke.last()
        val dx = end.x - start.x
        val dy = end.y - start.y
        val len = hypot(dx, dy)
        if (len < 10f) return null
        return (dx / len) to (dy / len)
    }

    private fun computeDirectionPenalty(
        candidateStrokes: List<List<Point>>,
        sampleStrokes: List<List<Point>>
    ): Float {
        val validCand = candidateStrokes.filter { it.size >= 2 }
        val validSamp = sampleStrokes.filter { it.size >= 2 }
        if (validCand.size != validSamp.size || validCand.isEmpty()) return 0f

        var penaltySum = 0f
        var counted = 0
        for (i in validCand.indices) {
            val d1 = getStrokeDirection(validCand[i])
            val d2 = getStrokeDirection(validSamp[i])
            if (d1 != null && d2 != null) {
                val dot = d1.first * d2.first + d1.second * d2.second
                penaltySum += 0.5f * (1f - dot)
                counted++
            }
        }
        return if (counted > 0) penaltySum / counted else 0f
    }

    private fun resampleStrokes(strokes: List<List<Point>>, n: Int): List<Point> {
        val cleaned = strokes.mapIndexedNotNull { idx, stroke ->
            if (stroke.isEmpty()) null
            else stroke.map { Point(it.x, it.y, idx) }
        }
        if (cleaned.isEmpty()) return emptyList()

        val totalLen = computeTotalLength(cleaned)
        if (totalLen < 1e-4f) {
            val p0 = cleaned[0][0]
            return List(n) { p0 }
        }

        val interval = totalLen / (n - 1)
        val resampled = mutableListOf(cleaned[0][0])
        var accumulated = 0f

        for (stroke in cleaned) {
            if (stroke.size == 1) continue
            var prev = stroke[0]
            for (i in 1 until stroke.size) {
                val curr = stroke[i]
                var segLen = euclidean(prev, curr)
                while (accumulated + segLen >= interval && resampled.size < n) {
                    val t = (interval - accumulated) / segLen
                    val nx = prev.x + t * (curr.x - prev.x)
                    val ny = prev.y + t * (curr.y - prev.y)
                    val newPt = Point(nx, ny, curr.strokeId)
                    resampled.add(newPt)
                    prev = newPt
                    segLen = euclidean(prev, curr)
                    accumulated = 0f
                }
                accumulated += segLen
                prev = curr
            }
        }

        while (resampled.size < n) {
            resampled.add(cleaned.last().last())
        }
        return resampled.take(n)
    }

    fun normalizePoints(
        strokes: List<List<Point>>,
        n: Int = DEFAULT_NUM_POINTS
    ): List<Point> {
        val resampled = resampleStrokes(strokes, n)
        if (resampled.isEmpty()) return emptyList()

        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY

        for (p in resampled) {
            if (p.x < minX) minX = p.x
            if (p.x > maxX) maxX = p.x
            if (p.y < minY) minY = p.y
            if (p.y > maxY) maxY = p.y
        }

        val size = max(max(maxX - minX, maxY - minY), 1f)
        val scaled = resampled.map {
            Point((it.x - minX) / size, (it.y - minY) / size, it.strokeId)
        }

        var cx = 0f
        var cy = 0f
        for (p in scaled) {
            cx += p.x
            cy += p.y
        }
        cx /= scaled.size
        cy /= scaled.size

        return scaled.map { Point(it.x - cx, it.y - cy, it.strokeId) }
    }

    private fun cloudDistance(
        ptsA: List<Point>,
        ptsB: List<Point>,
        startIndex: Int,
        matched: BooleanArray
    ): Float {
        val n = ptsA.size
        matched.fill(false)
        var sum = 0f
        var i = startIndex

        do {
            var minDist = Float.POSITIVE_INFINITY
            var bestIdx = -1
            for (j in 0 until n) {
                if (!matched[j]) {
                    val d = euclidean(ptsA[i], ptsB[j])
                    if (d < minDist) {
                        minDist = d
                        bestIdx = j
                    }
                }
            }
            if (bestIdx != -1) {
                matched[bestIdx] = true
                val weight = 1f - ((i - startIndex + n) % n).toFloat() / n
                sum += weight * minDist
            }
            i = (i + 1) % n
        } while (i != startIndex)

        return sum
    }

    private fun greedyCloudMatch(ptsA: List<Point>, ptsB: List<Point>, matched: BooleanArray): Float {
        val n = ptsA.size
        if (n == 0 || ptsB.size != n) return Float.POSITIVE_INFINITY

        val eps = 0.5f
        val step = max(1, floor(n.toDouble().pow((1f - eps).toDouble())).toInt())
        val weightSum = (n + 1) / 2f
        var best = Float.POSITIVE_INFINITY

        var i = 0
        while (i < n) {
            val d1 = cloudDistance(ptsA, ptsB, i, matched)
            val d2 = cloudDistance(ptsB, ptsA, i, matched)
            best = min(best, min(d1, d2))
            i += step
        }
        return best / weightSum
    }

    fun recognizeGesture(
        strokes: List<List<Point>>,
        templates: List<GestureTemplate>,
        minScore: Float = 0.58f
    ): RecognitionResult? {
        if (computeTotalLength(strokes) < MIN_PATH_LENGTH_PX) return null

        val candidate = normalizePoints(strokes, DEFAULT_NUM_POINTS)
        if (candidate.isEmpty()) return null

        val matched = BooleanArray(candidate.size)
        var bestDistance = Float.POSITIVE_INFINITY
        var bestTemplate: GestureTemplate? = null

        for (template in templates) {
            for (sample in template.samples) {
                val normalizedSample = normalizedSample(sample)
                if (normalizedSample.isEmpty()) continue

                val cloudDist = greedyCloudMatch(candidate, normalizedSample, matched)
                val dirPenalty = computeDirectionPenalty(strokes, sample)
                val totalDist = cloudDist + 0.35f * dirPenalty

                if (totalDist < bestDistance) {
                    bestDistance = totalDist
                    bestTemplate = template
                }
            }
        }

        val winner = bestTemplate ?: return null
        val score = max(0f, 1f - bestDistance / SCORE_DISTANCE_SCALE)
        if (score < minScore) return null

        return RecognitionResult(
            templateId = winner.id,
            name = winner.name,
            score = score,
            distance = bestDistance
        )
    }
}
