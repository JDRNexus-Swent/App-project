// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Tests of the [DiscardChangesDialog] shared by the soundboard and character sheet editors. */
@RunWith(AndroidJUnit4::class)
class DiscardChangesDialogTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val tags =
      DiscardDialogTags(
          dialog = C.Tag.edit_file_discard_dialog,
          confirm = C.Tag.edit_file_discard_confirm,
          cancel = C.Tag.edit_file_discard_cancel,
      )

  @Test
  fun showsTheSharedTitleAndButtonsAroundTheEditorsOwnBody() {
    setDialog()

    composeTestRule
        .onNodeWithText(context.getString(R.string.discard_changes_title))
        .assertIsDisplayed()
    composeTestRule.onNodeWithText(BODY).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(tags.confirm)
        .assertTextEquals(context.getString(R.string.discard_changes_confirm))
    composeTestRule
        .onNodeWithTag(tags.cancel)
        .assertTextEquals(context.getString(R.string.discard_changes_cancel))
  }

  @Test
  fun discardAndKeepEditingCallTheirOwnCallback() {
    val calls = mutableListOf<String>()
    setDialog(onConfirm = { calls += "discard" }, onDismiss = { calls += "keep editing" })

    composeTestRule.onNodeWithTag(tags.confirm).performClick()
    composeTestRule.onNodeWithTag(tags.cancel).performClick()

    assertEquals(listOf("discard", "keep editing"), calls)
  }

  private fun setDialog(onConfirm: () -> Unit = {}, onDismiss: () -> Unit = {}) {
    composeTestRule.setContent {
      SampleAppTheme {
        DiscardChangesDialog(
            body = BODY,
            tags = tags,
            onConfirm = onConfirm,
            onDismiss = onDismiss,
        )
      }
    }
  }

  private companion object {
    /** An editor's own body: the dialog shows whatever text it is given. */
    const val BODY = "The changes to this test editor will be lost."
  }
}
