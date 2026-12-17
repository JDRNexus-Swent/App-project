// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.text

import org.junit.Assert.assertEquals
import org.junit.Test

/** Tests of [cutToLength], the cut that never splits a character the user sees as one. */
class TextCutTest {

  @Test
  fun aTextWithinTheLimitIsKept() {
    assertEquals("Maps", "Maps".cutToLength(4))
    assertEquals("", "".cutToLength(4))
  }

  @Test
  fun aLongPlainTextIsCutAtTheLimit() {
    assertEquals("Map", "Maps".cutToLength(3))
  }

  @Test
  fun anEmojiAcrossTheLimitIsDroppedWhole() {
    // 😀 takes two UTF-16 units: with "abc" it ends at 5, past the limit of 4.
    assertEquals("abc", "abc😀d".cutToLength(4))
  }

  @Test
  fun anEmojiEndingAtTheLimitIsKept() {
    assertEquals("ab😀", "ab😀d".cutToLength(4))
  }

  @Test
  fun anEmojiWithModifiersOrAFlagIsNeverSplit() {
    val family = "👨‍👩‍👧" // three emoji joined by zero-width joiners, 8 units
    val thumbsUp = "👍🏽" // emoji + skin tone, 4 units
    val flag = "🇨🇭" // two regional indicators, 4 units

    assertEquals("a", "a$family".cutToLength(5))
    assertEquals("a", "a$thumbsUp".cutToLength(3))
    assertEquals("a", "a$flag".cutToLength(3))
  }

  @Test
  fun aLetterWithACombiningAccentIsNeverSplit() {
    // "e" followed by a combining acute accent is shown as one letter, é.
    assertEquals("ab", "abé".cutToLength(3))
  }
}
