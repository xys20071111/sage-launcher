package app.sage.launcher.util

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizer
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink
import com.google.mlkit.vision.digitalink.recognition.RecognitionContext
import com.google.mlkit.vision.digitalink.recognition.WritingArea
import com.google.android.gms.tasks.Task
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/** Optional locally-run ML Kit backend. Its model is downloaded only on request. */
class DigitalInkLetterRecognizer {

  private val modelIdentifier = runCatching {
    DigitalInkRecognitionModelIdentifier.fromLanguageTag("en-US")
  }.getOrNull()
  private val model = modelIdentifier?.let { identifier ->
    runCatching { DigitalInkRecognitionModel.builder(identifier).build() }.getOrNull()
  }
  private val remoteModelManager = runCatching { RemoteModelManager.getInstance() }.getOrNull()
  private val recognizer: DigitalInkRecognizer? = model?.let {
    runCatching {
      DigitalInkRecognition.getClient(
        DigitalInkRecognizerOptions.builder(it).setMaxResultCount(5).build(),
      )
    }
      .getOrNull()
  }

  suspend fun isModelDownloaded(): Boolean {
    val currentModel = model ?: return false
    val manager = remoteModelManager ?: return false
    return runCatching { manager.isModelDownloaded(currentModel).await() }
      .getOrDefault(false)
  }

  suspend fun downloadModel() {
    val currentModel = model ?: error("No English digital ink model is available")
    val manager = remoteModelManager ?: error("Model download service is unavailable")
    manager.download(currentModel, DownloadConditions.Builder().build()).await()
  }

  suspend fun recognize(
    strokes: List<List<StrokePoint>>,
    areaLeft: Float,
    areaTop: Float,
    areaWidth: Float,
    areaHeight: Float,
  ): RecognitionResult? {
    val activeRecognizer = recognizer ?: return null
    val inkBuilder = Ink.builder()
    var pointCount = 0
    for (stroke in strokes) {
      val points = stroke.filter { it.x.isFinite() && it.y.isFinite() }
      if (points.size < 2) continue
      val strokeBuilder = Ink.Stroke.builder()
      for (point in points) {
        strokeBuilder.addPoint(
          Ink.Point.create(
            point.x - areaLeft,
            point.y - areaTop,
            point.timestampMillis,
          ),
        )
        pointCount++
      }
      inkBuilder.addStroke(strokeBuilder.build())
    }
    if (pointCount < 2 || inkBuilder.isEmpty) return null

    val context = RecognitionContext.builder()
      .setWritingArea(WritingArea(areaWidth.coerceAtLeast(1f), areaHeight.coerceAtLeast(1f)))
      .build()
    val result = activeRecognizer.recognize(inkBuilder.build(), context).await()
    return mapDigitalInkCandidates(result.candidates.map { it.text })
  }

  fun close() {
    recognizer?.close()
  }

  private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { result ->
      if (continuation.isActive) continuation.resume(result)
    }
    addOnFailureListener { error ->
      if (continuation.isActive) continuation.resumeWithException(error)
    }
    addOnCanceledListener {
      continuation.cancel()
    }
  }
}

/** Converts recognized text candidates to the launcher's case-insensitive initials. */
fun mapDigitalInkCandidates(texts: Iterable<String>, maxCandidates: Int = 3): RecognitionResult? {
  if (maxCandidates <= 0) return null
  val letters = texts.mapNotNull { text ->
    val trimmed = text.trim()
    if (trimmed.length != 1) return@mapNotNull null
    val candidate = trimmed.single()
    candidate.uppercaseChar().takeIf { candidate in 'A'..'Z' || candidate in 'a'..'z' }
  }.distinct().take(maxCandidates)
  val candidates = letters.mapIndexed { index, letter ->
    LetterScore(letter, 1f / (index + 1))
  }
  return candidates.firstOrNull()?.let { RecognitionResult(it.letter, candidates) }
}
