package app.sage.launcher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import java.io.File
import java.security.MessageDigest

/**
 * Renders launcher app icons once and caches them on disk. System icons whose
 * rendered bounds do not have transparent rounded corners get a rounded frame
 * filled with a colour sampled from their own edge, with the original icon
 * centred inside. Icon-pack icons are rendered as provided.
 */
class IconNormalizer(private val context: Context) {

  private val directory = File(context.cacheDir, "icon-style-v1").apply { mkdirs() }
  private val memory = LruCache<String, Bitmap>(96)

  @Synchronized
  fun loadOrRender(
    cacheKey: String,
    source: Drawable,
    normalizeSystemIcon: Boolean,
  ): Bitmap? {
    memory.get(cacheKey)?.let { return it }
    val file = File(directory, "${sha256(cacheKey)}.png")
    if (file.isFile) {
      val cached = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
      if (cached != null) {
        memory.put(cacheKey, cached)
        return cached
      }
      file.delete()
    }
    val rendered = runCatching {
      source.toBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888)
    }.getOrNull() ?: return null
    val result = if (normalizeSystemIcon) addRoundedFrameIfNeeded(rendered) else rendered
    runCatching {
      val temp = File(directory, "${file.name}.tmp")
      result.compress(Bitmap.CompressFormat.PNG, 100, temp.outputStream())
      if (!temp.renameTo(file)) {
        temp.copyTo(file, overwrite = true)
        temp.delete()
      }
    }
    memory.put(cacheKey, result)
    return result
  }

  private fun addRoundedFrameIfNeeded(source: Bitmap): Bitmap {
    if (source.width < 16 || source.height < 16) return source
    if (hasTransparentCorners(source)) return source
    val width = source.width.toFloat()
    val height = source.height.toFloat()
    val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val cornerRadius = minOf(width, height) * 0.24f
    val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = extractEdgeColor(source)
    }
    canvas.drawRoundRect(0f, 0f, width, height, cornerRadius, cornerRadius, framePaint)
    val inset = minOf(width, height) * 0.08f
    canvas.drawBitmap(
      source,
      null,
      RectF(inset, inset, width - inset, height - inset),
      Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
    )
    return out
  }

  private fun hasTransparentCorners(bitmap: Bitmap): Boolean {
    val width = bitmap.width
    val height = bitmap.height
    val points = listOf(
      1 to 1,
      width - 2 to 1,
      1 to height - 2,
      width - 2 to height - 2,
    )
    return points.any { (x, y) -> Color.alpha(bitmap.getPixel(x, y)) < 160 }
  }

  private fun extractEdgeColor(bitmap: Bitmap): Int {
    val width = bitmap.width
    val height = bitmap.height
    val step = maxOf(1, minOf(width, height) / 48)
    val buckets = HashMap<Int, LongArray>()
    fun sample(x: Int, y: Int) {
      val pixel = bitmap.getPixel(x, y)
      if (Color.alpha(pixel) < 128) return
      val r = Color.red(pixel)
      val g = Color.green(pixel)
      val b = Color.blue(pixel)
      val key = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
      val bucket = buckets.getOrPut(key) { LongArray(4) }
      bucket[0] += 1
      bucket[1] += r.toLong()
      bucket[2] += g.toLong()
      bucket[3] += b.toLong()
    }
    for (x in 0 until width step step) {
      sample(x, 1)
      sample(x, height - 2)
    }
    for (y in 0 until height step step) {
      sample(1, y)
      sample(width - 2, y)
    }
    val dominant = buckets.values.maxByOrNull { it[0] } ?: return Color.BLACK
    val count = dominant[0].coerceAtLeast(1)
    return Color.rgb(
      (dominant[1] / count).toInt().coerceIn(0, 255),
      (dominant[2] / count).toInt().coerceIn(0, 255),
      (dominant[3] / count).toInt().coerceIn(0, 255),
    )
  }

  private fun sha256(value: String): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
    return buildString(bytes.size * 2) {
      for (byte in bytes) {
        append(((byte.toInt() shr 4) and 0x0f).toString(16))
        append((byte.toInt() and 0x0f).toString(16))
      }
    }
  }

  private companion object {
    const val ICON_SIZE = 192
  }
}
