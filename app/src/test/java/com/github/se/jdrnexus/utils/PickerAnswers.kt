// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import com.github.se.jdrnexus.resources.C

/**
 * Answers the last launch recorded by this [RecordingPickerOwner] as the photo picker does: with
 * [picture], or as closed without a choice when [picture] is null. Call it on the main thread, for
 * example inside `composeTestRule.runOnIdle`.
 */
internal fun RecordingPickerOwner.answerLastPick(picture: Uri?) {
  activityResultRegistry.dispatchResult(
      requestCodes.last(),
      if (picture == null) Activity.RESULT_CANCELED else Activity.RESULT_OK,
      picture?.let { Intent().setData(it) },
  )
}

/**
 * Answers the last photo-picker launch of [picker] with [picture] and, when a picture was chosen,
 * taps Upload in the image name dialog of `rememberImageFilePicker`, keeping the proposed name. The
 * screen must render that dialog inline (`renderDialogsAsWindow = false`).
 */
internal fun ComposeTestRule.pickImageAndUpload(picker: RecordingPickerOwner, picture: Uri?) {
  runOnIdle { picker.answerLastPick(picture) }
  waitForIdle()
  if (picture != null) {
    // Inline, the dialog lies under the screen's Scaffold, which would take a touch: click by
    // semantics.
    onNodeWithTag(C.Tag.image_name_upload).performSemanticsAction(SemanticsActions.OnClick)
    waitForIdle()
  }
}
