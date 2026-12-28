package app.sage.launcher

import app.sage.launcher.util.LetterRecognizer
import app.sage.launcher.ui.matchesHandwrittenQuery
import app.sage.launcher.data.NowItem
import app.sage.launcher.data.LauncherApp
import app.sage.launcher.data.AppCategory
import app.sage.launcher.util.StrokePoint
import app.sage.launcher.util.mapDigitalInkCandidates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LetterRecognizerTest {

  @Test
  fun recognizesSeparatedLettersFromOneWritingSession() {
    val a = listOf(
      StrokePoint(0f, 10f), StrokePoint(10f, 0f), StrokePoint(20f, 10f),
      StrokePoint(5f, 6f), StrokePoint(15f, 6f),
    )
    val b = listOf(
      StrokePoint(40f, 0f), StrokePoint(40f, 20f),
      StrokePoint(40f, 0f), StrokePoint(50f, 0f), StrokePoint(55f, 5f), StrokePoint(50f, 10f), StrokePoint(40f, 10f),
      StrokePoint(40f, 10f), StrokePoint(50f, 10f), StrokePoint(55f, 15f), StrokePoint(50f, 20f), StrokePoint(40f, 20f),
    )
    val result = LetterRecognizer.recognizeText(listOf(a, b))
    assertEquals("AB", result?.bestText)
  }

  @Test
  fun handwrittenMultiLetterQueryMatchesNamePrefixAndInitials() {
    val app = LauncherApp("pkg", "pkg.Main", "Calendar", null, AppCategory.OTHER, searchKey = "calendar", initials = "cal")
    assertTrue(matchesHandwrittenQuery(NowItem.App(app), "cla"))
    assertFalse(matchesHandwrittenQuery(NowItem.App(app), "calx"))
    assertFalse(matchesHandwrittenQuery(NowItem.App(app), "xyz"))
  }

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
  fun recognizesSlightlyWanderingVerticalIWithoutStretchingIt() {
    assertReads(
      'I',
      stroke(
        49f to 5f,
        53f to 20f,
        47f to 35f,
        54f to 50f,
        48f to 65f,
        52f to 80f,
        50f to 95f,
      ),
    )
  }

  @Test
  fun recognizesTwoLoopBUsingItsEnclosedRegions() {
    assertReads(
      'B',
      stroke(10f to 5f, 10f to 100f),
      stroke(
        10f to 5f,
        50f to 5f,
        75f to 13f,
        90f to 28f,
        83f to 42f,
        60f to 50f,
        10f to 52f,
      ),
      stroke(
        10f to 52f,
        55f to 52f,
        80f to 60f,
        92f to 75f,
        83f to 90f,
        58f to 99f,
        10f to 100f,
      ),
    )
  }

  @Test
  fun distinguishesEFromFByItsLowerBar() {
    assertReads(
      'E',
      stroke(10f to 5f, 10f to 100f),
      stroke(10f to 5f, 90f to 5f),
      stroke(10f to 52f, 68f to 52f),
      stroke(10f to 100f, 90f to 100f),
    )
    assertReads(
      'F',
      stroke(10f to 5f, 10f to 100f),
      stroke(10f to 5f, 90f to 5f),
      stroke(10f to 52f, 68f to 52f),
    )
  }

  @Test
  fun distinguishesPFromRByItsDiagonalLeg() {
    val stem = stroke(10f to 5f, 10f to 100f)
    val bowl = stroke(
      10f to 5f,
      55f to 5f,
      80f to 15f,
      90f to 30f,
      82f to 45f,
      60f to 52f,
      10f to 52f,
    )
    assertReads('P', stem, bowl)
    assertReads('R', stem, bowl, stroke(50f to 52f, 94f to 100f))
  }

  @Test
  fun distinguishesJFromUByItsLeftStem() {
    assertReads(
      'J',
      stroke(75f to 5f, 75f to 68f, 66f to 88f, 48f to 98f, 27f to 98f, 10f to 87f, 6f to 74f),
    )
    assertReads(
      'U',
      stroke(10f to 5f, 10f to 68f, 18f to 88f, 34f to 98f, 52f to 100f, 70f to 98f, 87f to 88f, 95f to 68f, 95f to 5f),
    )
  }

  @Test
  fun distinguishesWFromMByItsValleys() {
    assertReads(
      'W',
      stroke(5f to 5f, 25f to 98f, 50f to 48f, 75f to 98f, 95f to 5f),
    )
    assertReads(
      'M',
      stroke(5f to 98f, 5f to 5f, 50f to 56f, 95f to 5f, 95f to 98f),
    )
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

  @Test
  fun mapsLowercaseDigitalInkCandidatesToLauncherInitials() {
    val result = mapDigitalInkCandidates(listOf("a", "o", "e"))

    assertNotNull(result)
    assertEquals('A', result!!.best)
    assertEquals(listOf('A', 'O', 'E'), result.candidates.map { it.letter })
  }

  @Test
  fun digitalInkMappingSkipsWordsAndDuplicateLetters() {
    val result = mapDigitalInkCandidates(listOf("Apple", "a", "A", "ß", "b", "c"), maxCandidates = 2)

    assertNotNull(result)
    assertEquals(listOf('A', 'B'), result!!.candidates.map { it.letter })
  }

  @Test
  fun digitalInkMappingPreservesMultiLetterRecognition() {
    assertEquals("HELLO", mapDigitalInkCandidates(listOf("hello", "1", "你"))?.bestText)
    assertNull(mapDigitalInkCandidates(listOf("a"), maxCandidates = 0))
  }
}
