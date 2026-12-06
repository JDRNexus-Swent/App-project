// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import android.app.Activity
import android.content.Intent
import android.net.Uri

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
