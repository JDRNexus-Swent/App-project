// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import android.text.InputType
import android.view.inputmethod.EditorInfo
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.requestFocus

/**
 * Whether the text field matching [field] asks the keyboard to capitalize the start of each
 * sentence.
 *
 * Focuses the field, then reads the [EditorInfo] that Android would hand to the keyboard. The flag
 * only allows automatic capitals: the keyboard's own setting decides whether they are used.
 */
fun ComposeContentTestRule.keyboardCapitalizesSentences(field: SemanticsMatcher): Boolean {
  val node = onNode(field).requestFocus().fetchSemanticsNode()
  // The view hosting the field: the screen's own view, or the dialog's when it is in a dialog.
  val view = (node.root as ViewRootForTest).view
  val editorInfo = EditorInfo()
  runOnIdle {
    checkNotNull(view.onCreateInputConnection(editorInfo)) { "The field has no keyboard session." }
  }
  return editorInfo.inputType and InputType.TYPE_TEXT_FLAG_CAP_SENTENCES != 0
}

/** The [tags] whose text field does not ask the keyboard to capitalize sentences. */
fun ComposeContentTestRule.fieldsWithoutSentenceCapitals(vararg tags: String): List<String> =
    tags.filterNot {
      keyboardCapitalizesSentences(hasTestTag(it))
    }
