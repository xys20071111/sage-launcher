package app.sage.launcher.util

import java.util.ArrayDeque
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class StrokePoint(
  val x: Float,
  val y: Float,
  /** Monotonic milliseconds since boot; used by temporal ink models. */
  val timestampMillis: Long = 0L,
)

data class LetterScore(val letter: Char, val score: Float)

data class RecognitionResult(
  val best: Char,
  val candidates: List<LetterScore>,
  val bestText: String = best.toString(),
)

/**
 * A clean-room, fully offline recognizer for hand-drawn capital letters.
 *
 * Strokes are normalized by their bounding box and rasterized onto a 24 x 24
 * field. Each candidate is scored with a symmetric Chamfer distance to an
 * original set of stroke templates. The templates are made of plain points
 * authored for this project, not copied from a recognizer or font.
 *
 * Multiple strokes accumulate into one letter. The score reported to the UI is
 * a convenience similarity value (1 / (1 + distance)); only ordering matters.
 */
object LetterRecognizer {

  const val GRID = 24
  private const val MARGIN = 3f
  private const val BRUSH_RADIUS = 0.92f
  private const val EXTREME_ASPECT_RATIO = 0.22f
  private const val HOLE_MISMATCH_COST = 0.42f
  private const val MAX_CANDIDATES = 3

  private data class Pt(val x: Float, val y: Float)

  private data class Template(
    val letter: Char,
    val mask: BooleanArray,
    val distanceField: FloatArray,
    val holeCount: Int,
  )

  private val templates: List<Template> by lazy {
    Templates.strokes.flatMap { (letter, variants) ->
      variants.map { strokes ->
        val mask = rasterize(strokes)
          ?: error("Invalid stroke template for $letter")
        Template(letter, mask, distanceTransform(mask), countHoles(mask))
      }
    }
  }

  /**
   * Returns null for empty or degenerate input. Coordinates may be in any unit;
   * only their relative geometry and aspect ratio matter.
   */
  fun recognize(
    strokes: List<List<StrokePoint>>,
    maxCandidates: Int = MAX_CANDIDATES,
  ): RecognitionResult? {
    val sanitized = strokes.map { stroke ->
      stroke.filter { it.x.isFinite() && it.y.isFinite() }
        .map { Pt(it.x, it.y) }
    }.filter { it.isNotEmpty() }
    if (sanitized.sumOf { it.size } < 2) return null

    val inputMask = rasterize(sanitized) ?: return null
    val inputDistance = distanceTransform(inputMask)
    val inputHoles = countHoles(inputMask)

    val bestByLetter = LinkedHashMap<Char, Float>()
    for (template in templates) {
      val toTemplate = meanDistance(inputMask, template.distanceField)
      val fromTemplate = meanDistance(template.mask, inputDistance)
      val topologyCost = kotlin.math.abs(inputHoles - template.holeCount) * HOLE_MISMATCH_COST
      val similarity = 1f / (1f + toTemplate + fromTemplate + topologyCost)
      val previous = bestByLetter[template.letter]
      if (previous == null || similarity > previous) {
        bestByLetter[template.letter] = similarity
      }
    }
    if (bestByLetter.isEmpty()) return null

    val ranked = bestByLetter.map { (letter, score) -> LetterScore(letter, score) }
      .sortedWith(
        compareByDescending<LetterScore> { it.score }.thenBy { it.letter },
      )
    return RecognitionResult(
      best = ranked.first().letter,
      candidates = ranked.take(maxCandidates.coerceAtLeast(1)),
    )
  }

  /** Recognizes several side-by-side letters written in one continuous session. */
  fun recognizeText(strokes: List<List<StrokePoint>>): RecognitionResult? {
    val valid = strokes.mapNotNull { stroke ->
      val clean = stroke.filter { it.x.isFinite() && it.y.isFinite() }
      clean.takeIf { it.size >= 2 }
    }
    if (valid.isEmpty()) return null
    val points = valid.flatten()
    if (points.size < 2) return null
    val minX = points.minOf { it.x }
    val maxX = points.maxOf { it.x }
    val totalWidth = (maxX - minX).coerceAtLeast(1f)
    val intervals = valid.mapNotNull { stroke ->
      val xs = stroke.mapNotNull { it.x.takeIf(Float::isFinite) }
      if (xs.isEmpty()) null else Triple(xs.minOrNull()!!, xs.maxOrNull()!!, stroke)
    }.sortedBy { it.first }
    val medianStrokeWidth = intervals.map { it.second - it.first }.sorted()
      .let { it[it.size / 2] }
    val gapThreshold = max(totalWidth * 0.08f, medianStrokeWidth * 0.7f)
    val groups = mutableListOf<MutableList<List<StrokePoint>>>()
    var right = Float.NEGATIVE_INFINITY
    for ((left, strokeRight, stroke) in intervals) {
      if (groups.isEmpty() || left - right > gapThreshold) groups.add(mutableListOf())
      groups.last().add(stroke)
      right = max(right, strokeRight)
    }
    val recognized = groups.mapNotNull { recognize(it) }
    if (recognized.isEmpty()) return recognize(valid)
    val text = recognized.joinToString("") { it.bestText }
    return RecognitionResult(
      best = text.first(),
      candidates = recognized.first().candidates,
      bestText = text,
    )
  }

  /** True if [letter] has at least one template. */
  fun supports(letter: Char): Boolean =
    Templates.strokes.containsKey(letter.uppercaseChar())

  private fun rasterize(strokes: List<List<Pt>>): BooleanArray? {
    val points = strokes.flatten()
    if (points.size < 2) return null

    val minX = points.minOf { it.x }
    val maxX = points.maxOf { it.x }
    val minY = points.minOf { it.y }
    val maxY = points.maxOf { it.y }
    val width = maxX - minX
    val height = maxY - minY
    if (!width.isFinite() || !height.isFinite()) return null
    if (width <= 0.001f && height <= 0.001f) return null

    // Fit ordinary letters to the canvas on each axis. A tiny wobble on an
    // almost straight line can otherwise be stretched into a false diagonal,
    // so keep uniform scale only for extremely elongated bounds.
    val inner = GRID - 2f * MARGIN
    var scaleX = if (width > 0.001f) inner / width else 1f
    var scaleY = if (height > 0.001f) inner / height else 1f
    if (width > 0.001f && height > 0.001f) {
      val aspectRatio = width / height
      if (aspectRatio < EXTREME_ASPECT_RATIO) {
        scaleX = scaleY
      } else if (aspectRatio > 1f / EXTREME_ASPECT_RATIO) {
        scaleY = scaleX
      }
    }
    val offsetX = (GRID - width * scaleX) / 2f - minX * scaleX
    val offsetY = (GRID - height * scaleY) / 2f - minY * scaleY

    val mask = BooleanArray(GRID * GRID)
    for (stroke in strokes) {
      if (stroke.isEmpty()) continue
      var previous: Pt? = null
      for (point in stroke) {
        val current = Pt(point.x * scaleX + offsetX, point.y * scaleY + offsetY)
        val last = previous
        if (last == null) {
          stamp(mask, current.x, current.y)
        } else {
          val distance = hypot(current.x - last.x, current.y - last.y)
          val steps = max(1, ceil(distance / 0.35f).toInt())
          for (step in 1..steps) {
            val t = step.toFloat() / steps
            stamp(mask, last.x + (current.x - last.x) * t, last.y + (current.y - last.y) * t)
          }
        }
        previous = current
      }
    }
    return if (mask.any { it }) mask else null
  }

  private fun stamp(mask: BooleanArray, x: Float, y: Float) {
    val minX = floor(x - BRUSH_RADIUS).toInt().coerceAtLeast(0)
    val maxX = ceil(x + BRUSH_RADIUS).toInt().coerceAtMost(GRID - 1)
    val minY = floor(y - BRUSH_RADIUS).toInt().coerceAtLeast(0)
    val maxY = ceil(y + BRUSH_RADIUS).toInt().coerceAtMost(GRID - 1)
    val radiusSquared = BRUSH_RADIUS * BRUSH_RADIUS
    for (gy in minY..maxY) {
      for (gx in minX..maxX) {
        val dx = (gx + 0.5f) - x
        val dy = (gy + 0.5f) - y
        if (dx * dx + dy * dy <= radiusSquared) {
          mask[gy * GRID + gx] = true
        }
      }
    }
  }

  /**
   * Two-pass Chamfer distance field: for every cell, the approximate Euclidean
   * distance to the nearest ink cell. Distances are measured in grid cells.
   */
  private fun distanceTransform(mask: BooleanArray): FloatArray {
    val inf = 1_000f
    val diagonal = sqrt(2f)
    val distance = FloatArray(mask.size) { if (mask[it]) 0f else inf }

    // Forward pass: left, up-left, up, up-right.
    for (y in 0 until GRID) {
      for (x in 0 until GRID) {
        val index = y * GRID + x
        var best = distance[index]
        if (x > 0) best = min(best, distance[index - 1] + 1f)
        if (y > 0) {
          best = min(best, distance[index - GRID] + 1f)
          if (x > 0) best = min(best, distance[index - GRID - 1] + diagonal)
          if (x < GRID - 1) best = min(best, distance[index - GRID + 1] + diagonal)
        }
        distance[index] = best
      }
    }

    // Backward pass: right, down-right, down, down-left.
    for (y in GRID - 1 downTo 0) {
      for (x in GRID - 1 downTo 0) {
        val index = y * GRID + x
        var best = distance[index]
        if (x < GRID - 1) best = min(best, distance[index + 1] + 1f)
        if (y < GRID - 1) {
          best = min(best, distance[index + GRID] + 1f)
          if (x < GRID - 1) best = min(best, distance[index + GRID + 1] + diagonal)
          if (x > 0) best = min(best, distance[index + GRID - 1] + diagonal)
        }
        distance[index] = best
      }
    }
    return distance
  }

  private fun meanDistance(source: BooleanArray, targetField: FloatArray): Float {
    var sum = 0f
    var count = 0
    for (index in source.indices) {
      if (!source[index]) continue
      sum += targetField[index]
      count++
    }
    return if (count == 0) 1_000f else sum / count
  }

  /** Counts enclosed background regions, a useful structural cue for O, P, B, D and A. */
  private fun countHoles(mask: BooleanArray): Int {
    val exterior = BooleanArray(mask.size)
    val queue = ArrayDeque<Int>()

    fun addExterior(index: Int) {
      if (!mask[index] && !exterior[index]) {
        exterior[index] = true
        queue.addLast(index)
      }
    }

    for (x in 0 until GRID) {
      addExterior(x)
      addExterior((GRID - 1) * GRID + x)
    }
    for (y in 0 until GRID) {
      addExterior(y * GRID)
      addExterior(y * GRID + GRID - 1)
    }
    floodBackground(mask, exterior, queue)

    var holes = 0
    for (index in mask.indices) {
      if (mask[index] || exterior[index]) continue
      holes++
      exterior[index] = true
      queue.addLast(index)
      floodBackground(mask, exterior, queue)
    }
    return holes
  }

  private fun floodBackground(mask: BooleanArray, visited: BooleanArray, queue: ArrayDeque<Int>) {
    while (queue.isNotEmpty()) {
      val index = queue.removeFirst()
      val x = index % GRID
      val y = index / GRID
      if (x > 0) enqueueBackground(index - 1, mask, visited, queue)
      if (x < GRID - 1) enqueueBackground(index + 1, mask, visited, queue)
      if (y > 0) enqueueBackground(index - GRID, mask, visited, queue)
      if (y < GRID - 1) enqueueBackground(index + GRID, mask, visited, queue)
    }
  }

  private fun enqueueBackground(
    index: Int,
    mask: BooleanArray,
    visited: BooleanArray,
    queue: ArrayDeque<Int>,
  ) {
    if (!mask[index] && !visited[index]) {
      visited[index] = true
      queue.addLast(index)
    }
  }

  /** Stroke templates authored for this project. Coordinates are arbitrary units. */
  private object Templates {
    private fun p(vararg coordinates: Float): List<Pt> {
      require(coordinates.size % 2 == 0)
      return buildList {
        var index = 0
        while (index < coordinates.size) {
          add(Pt(coordinates[index], coordinates[index + 1]))
          index += 2
        }
      }
    }

    private fun ellipse(): List<Pt> {
      val result = ArrayList<Pt>(17)
      for (index in 0..16) {
        val angle = (index / 16.0) * Math.PI * 2.0
        result += Pt(0.5f + (0.47 * Math.cos(angle)).toFloat(), 0.5f + (0.49 * Math.sin(angle)).toFloat())
      }
      return result
    }

    val strokes: Map<Char, List<List<List<Pt>>>> = linkedMapOf(
      'A' to listOf(
        listOf(
          p(0f, 1f, 0.5f, 0f),
          p(0.5f, 0f, 1f, 1f),
          p(0.2f, 0.64f, 0.8f, 0.64f),
        ),
      ),
      'B' to listOf(
        listOf(
          p(0f, 0f, 0f, 1f),
          p(
            0f, 0f, 0.55f, 0f, 0.78f, 0.11f, 0.89f, 0.28f, 0.82f, 0.43f, 0.6f, 0.5f, 0f, 0.5f,
          ),
          p(
            0f, 0.5f, 0.58f, 0.5f, 0.83f, 0.58f, 0.94f, 0.73f, 0.86f, 0.88f, 0.62f, 0.99f, 0f, 1f,
          ),
        ),
      ),
      'C' to listOf(
        listOf(
          p(
            0.93f, 0.13f, 0.7f, 0.02f, 0.43f, 0.05f, 0.19f, 0.22f, 0.07f, 0.48f, 0.14f, 0.74f,
            0.37f, 0.92f, 0.65f, 0.99f, 0.93f, 0.88f,
          ),
        ),
      ),
      'D' to listOf(
        listOf(
          p(0f, 0f, 0f, 1f),
          p(
            0f, 0f, 0.42f, 0f, 0.68f, 0.08f, 0.87f, 0.26f, 0.95f, 0.5f, 0.87f, 0.74f,
            0.66f, 0.92f, 0.39f, 1f, 0f, 1f,
          ),
        ),
      ),
      'E' to listOf(
        listOf(
          p(0f, 0f, 0f, 1f),
          p(0f, 0f, 0.9f, 0f),
          p(0f, 0.5f, 0.7f, 0.5f),
          p(0f, 1f, 0.9f, 1f),
        ),
      ),
      'F' to listOf(
        listOf(
          p(0f, 0f, 0f, 1f),
          p(0f, 0f, 0.9f, 0f),
          p(0f, 0.5f, 0.7f, 0.5f),
        ),
      ),
      'G' to listOf(
        listOf(
          p(
            0.93f, 0.14f, 0.7f, 0.03f, 0.42f, 0.05f, 0.18f, 0.23f, 0.07f, 0.49f, 0.15f, 0.75f,
            0.38f, 0.92f, 0.66f, 0.98f, 0.88f, 0.9f, 0.94f, 0.73f, 0.94f, 0.56f,
          ),
          p(0.94f, 0.56f, 0.63f, 0.56f),
        ),
      ),
      'H' to listOf(
        listOf(
          p(0f, 0f, 0f, 1f),
          p(1f, 0f, 1f, 1f),
          p(0f, 0.52f, 1f, 0.52f),
        ),
      ),
      'I' to listOf(
        listOf(p(0.5f, 0f, 0.5f, 1f)),
      ),
      'J' to listOf(
        listOf(p(0.73f, 0f, 0.73f, 0.7f, 0.66f, 0.87f, 0.5f, 0.98f, 0.3f, 1f, 0.12f, 0.92f, 0.05f, 0.78f)),
      ),
      'K' to listOf(
        listOf(
          p(0f, 0f, 0f, 1f),
          p(0f, 0.5f, 0.9f, 0f),
          p(0f, 0.5f, 0.9f, 1f),
        ),
      ),
      'L' to listOf(
        listOf(
          p(0f, 0f, 0f, 1f),
          p(0f, 1f, 0.9f, 1f),
        ),
      ),
      'M' to listOf(
        listOf(
          p(0f, 1f, 0f, 0f),
          p(0f, 0f, 0.5f, 0.55f),
          p(0.5f, 0.55f, 1f, 0f),
          p(1f, 0f, 1f, 1f),
        ),
      ),
      'N' to listOf(
        listOf(
          p(0f, 1f, 0f, 0f),
          p(0f, 0f, 1f, 1f),
          p(1f, 1f, 1f, 0f),
        ),
      ),
      'O' to listOf(listOf(ellipse())),
      'P' to listOf(
        listOf(
          p(0f, 0f, 0f, 1f),
          p(0f, 0f, 0.58f, 0f, 0.82f, 0.12f, 0.9f, 0.3f, 0.82f, 0.46f, 0.62f, 0.52f, 0f, 0.52f),
        ),
      ),
      'Q' to listOf(
        listOf(
          ellipse(),
          p(0.63f, 0.78f, 0.97f, 1.0f),
        ),
      ),
      'R' to listOf(
        listOf(
          p(0f, 0f, 0f, 1f),
          p(0f, 0f, 0.58f, 0f, 0.82f, 0.12f, 0.9f, 0.3f, 0.82f, 0.46f, 0.62f, 0.52f, 0f, 0.52f),
          p(0.52f, 0.52f, 0.94f, 1f),
        ),
      ),
      'S' to listOf(
        listOf(
          p(
            0.9f, 0.12f, 0.68f, 0.02f, 0.4f, 0.04f, 0.19f, 0.16f, 0.12f, 0.32f, 0.28f, 0.48f,
            0.52f, 0.55f, 0.75f, 0.64f, 0.9f, 0.78f, 0.84f, 0.91f, 0.62f, 0.98f, 0.34f, 0.99f, 0.08f, 0.88f,
          ),
        ),
      ),
      'T' to listOf(
        listOf(
          p(0f, 0f, 1f, 0f),
          p(0.5f, 0f, 0.5f, 1f),
        ),
      ),
      'U' to listOf(
        listOf(
          p(0f, 0f, 0f, 0.68f, 0.09f, 0.86f, 0.28f, 0.97f, 0.5f, 1f, 0.72f, 0.97f, 0.91f, 0.86f, 1f, 0.68f, 1f, 0f),
        ),
      ),
      'V' to listOf(
        listOf(
          p(0f, 0f, 0.5f, 1f),
          p(1f, 0f, 0.5f, 1f),
        ),
      ),
      'W' to listOf(
        listOf(
          p(0f, 0f, 0.22f, 1f),
          p(0.22f, 1f, 0.5f, 0.45f),
          p(0.5f, 0.45f, 0.75f, 1f),
          p(0.75f, 1f, 1f, 0f),
        ),
      ),
      'X' to listOf(
        listOf(
          p(0f, 0f, 1f, 1f),
          p(1f, 0f, 0f, 1f),
        ),
      ),
      'Y' to listOf(
        listOf(
          p(0f, 0f, 0.5f, 0.5f),
          p(1f, 0f, 0.5f, 0.5f),
          p(0.5f, 0.5f, 0.5f, 1f),
        ),
      ),
      'Z' to listOf(
        listOf(
          p(0f, 0f, 1f, 0f),
          p(0f, 1f, 1f, 0f),
          p(0f, 1f, 1f, 1f),
        ),
      ),
    ).also { all ->
      require(all.size == 26) { "Expected 26 letter templates" }
      for ((letter, variants) in all) {
        require(variants.isNotEmpty()) { "$letter needs at least one variant" }
        for (variant in variants) {
          require(variant.any { it.size >= 2 }) { "$letter has an empty variant" }
        }
      }
    }
  }
}
