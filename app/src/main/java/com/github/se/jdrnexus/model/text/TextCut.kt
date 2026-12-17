// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.text

import java.text.BreakIterator

/**
 * Returns this text cut to at most [maxLength] UTF-16 units (the unit of [String.length]), ending
 * after a whole character as the user sees it: an emoji with its modifiers, a flag, or a letter
 * with its accents is kept whole or dropped whole, never split into a broken glyph. The result is
 * shorter than [maxLength] when the character at the limit does not fit.
 */
fun String.cutToLength(maxLength: Int): String {
  if (length <= maxLength) return this
  // On Android this is ICU's grapheme iterator. On the JVM (unit tests), emoji sequences (ZWJ,
  // skin tones, flags) are only kept whole from JDK 20 on: run the tests with JDK 21, as CI does.
  val characters = BreakIterator.getCharacterInstance()
  characters.setText(this)
  // The last character boundary at or before maxLength.
  return substring(0, characters.preceding(maxLength + 1))
}
