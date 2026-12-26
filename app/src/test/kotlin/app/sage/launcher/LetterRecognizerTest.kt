package app.sage.launcher

import app.sage.launcher.util.LetterRecognizer
import app.sage.launcher.util.StrokePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LetterRecognizerTest {

  private fun stroke(vararg points: Pair<Float, Float>): List<StrokePoint> =
    points.map { (x, y) -> StrokePoint(x, y) }

  private fun assertReads(expected: Char, vararg strokes: List<StrokePoint>) {
    val result = LetterRecognizer.recognize(strokes.toList())
    assertNotNull(result)
    val candidates = result!!.candidates.map { it.letter }
    assertEquals("Best candidates were $candidates", expected, result.best)
    assertTrue(candidates.contains(expected))
  }

  @Test
  fun recognizesMultiStrokeA() {
    assertReads(
      'A',
      stroke(0f to 100f, 50f to 0f, 100f to 100f),
      stroke(22f to 63f, 78f to 63f),
    )
  }

  @Test
  fun recognizesCurvedC() {
    assertReads(
      'C',
      stroke(
        92f to 14f,
        60f to 6f,
        30f to 10f,
        12f to 38f,
        12f to 65f,
        32f to 93f,
        62f to 96f,
        92f to 88f,
      ),
    )
  }

  @Test
  fun recognizesVerticalI() {
    assertReads('I', stroke(50f to 5f, 50f to 95f))
  }

  @Test
  fun recognizesThreeStrokeH() {
    assertReads(
      'H',
      stroke(10f to 5f, 10f to 100f),
      stroke(85f to 5f, 85f to 100f),
      stroke(10f to 52f, 85f to 52f),
    )
  }

  @Test
  fun recognizesLoopingO() {
    val circle = (0..15).map { index ->
      val angle = index / 16.0 * Math.PI * 2.0
      val x = 60f + (40.0 * Math.cos(angle)).toFloat()
      val y = 60f + (46.0 * Math.sin(angle)).toFloat()
      x to y
    }
    assertReads('O', stroke(*circle.toTypedArray()))
  }

  @Test
  fun recognizesZigZagZ() {
    assertReads(
      'Z',
      stroke(10f to 8f, 92f to 8f, 10f to 94f, 92f to 94f),
    )
  }

  @Test
  fun allCapitalLettersHaveTemplates() {
    for (letter in 'A'..'Z') {
      assertTrue("Missing template for $letter", LetterRecognizer.supports(letter))
    }
  }

  @Test
  fun returnsUpToThreeDistinctCandidates() {
    val result = LetterRecognizer.recognize(listOf(stroke(0f to 0f, 100f to 100f)))
    assertNotNull(result)
    assertEquals(3, result!!.candidates.size)
    assertEquals(3, result.candidates.map { it.letter }.distinct().size)
    assertTrue(result.candidates[0].score >= result.candidates[1].score)
    assertTrue(result.candidates[1].score >= result.candidates[2].score)
  }

  @Test
  fun degenerateInputIsIgnored() {
    assertNull(LetterRecognizer.recognize(emptyList()))
    assertNull(LetterRecognizer.recognize(listOf(emptyList())))
    assertNull(LetterRecognizer.recognize(listOf(stroke(12f to 12f, 12f to 12f))))
  }
}
