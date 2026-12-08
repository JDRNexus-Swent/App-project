// Co-authored-by: Codex <codex@openai.com>
package com.github.se.jdrnexus.utils

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult

/** Returns the text layout so tests can check what was drawn within the available space. */
fun SemanticsNodeInteraction.textLayout(): TextLayoutResult {
  val layouts = mutableListOf<TextLayoutResult>()
  performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
  return layouts.single()
}
