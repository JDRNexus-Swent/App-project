// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.image

import android.content.Context
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.material3.Button
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.image.ImageError
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.utils.RecordingPickerOwner
import com.github.se.jdrnexus.utils.answerLastPick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Tests of the shared image-upload pieces in `ImageUpload.kt`. */
@RunWith(AndroidJUnit4::class)
class ImageUploadTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val networkMessage = context.getString(R.string.image_error_network)
  private val formatMessage = context.getString(R.string.image_error_format)

  @Test
  fun eachErrorHasItsMessage() {
    val expected =
        mapOf(
            ImageError.TOO_LARGE to R.string.image_error_too_large,
            ImageError.UNSUPPORTED_FORMAT to R.string.image_error_format,
            ImageError.NETWORK to R.string.image_error_network,
            ImageError.NOT_SIGNED_IN to R.string.image_error_not_signed_in,
            ImageError.PERMISSION_DENIED to R.string.image_error_permission,
            ImageError.NOT_AN_IMAGE to R.string.image_error_unknown,
            ImageError.NOT_FOUND to R.string.image_error_unknown,
            ImageError.UNKNOWN to R.string.image_error_unknown,
        )

    assertEquals(expected, ImageError.entries.associateWith { it.messageRes })
  }

  @Test
  fun progressShowsItsPercentage() {
    composeTestRule.setContent { ImageUploadProgress(progress = 0.426f) }

    composeTestRule.onNodeWithTag(C.Tag.image_upload_progress).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.image_uploading, 43))
        .assertIsDisplayed()
  }

  @Test
  fun errorIsShownInTheSnackbarThenReportedAsShown() {
    var error by mutableStateOf<ImageError?>(null)
    var shown = 0
    composeTestRule.setContent {
      val snackbarHostState = remember { SnackbarHostState() }
      ImageUploadErrorEffect(error, snackbarHostState) {
        shown++
        error = null
      }
      SnackbarHost(snackbarHostState)
    }
    composeTestRule.waitForIdle()
    assertEquals(0, shown)

    error = ImageError.UNSUPPORTED_FORMAT
    composeTestRule.onNodeWithText(formatMessage).assertIsDisplayed()
    composeTestRule.mainClock.advanceTimeBy(SNACKBAR_SHORT_MS)
    composeTestRule.waitForIdle()

    assertEquals(1, shown)
  }

  @Test
  fun errorWaitsWhileDisabledAndIsShownOnceEnabled() {
    var enabled by mutableStateOf(false)
    var shown = 0
    composeTestRule.setContent {
      val snackbarHostState = remember { SnackbarHostState() }
      ImageUploadErrorEffect(ImageError.NETWORK, snackbarHostState, enabled) { shown++ }
      SnackbarHost(snackbarHostState)
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText(networkMessage).assertDoesNotExist()

    enabled = true

    composeTestRule.onNodeWithText(networkMessage).assertIsDisplayed()
    composeTestRule.mainClock.advanceTimeBy(SNACKBAR_SHORT_MS)
    composeTestRule.waitForIdle()
    assertEquals(1, shown)
  }

  @Test
  fun filePickerNamesAPictureWithoutKnownNameImage() {
    val picture = Uri.parse("content://media/picker/0/42")
    val picker = RecordingPickerOwner()
    val picked = mutableListOf<Pair<Uri, String>>()
    composeTestRule.setContent {
      CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
        val pick = rememberImageFilePicker { image, name -> picked += image to name }
        Button(onClick = pick, modifier = Modifier.testTag(PICK)) { Text("Pick") }
      }
    }

    composeTestRule.onNodeWithTag(PICK).performClick()
    composeTestRule.runOnIdle { picker.answerLastPick(picture) }
    composeTestRule.waitForIdle()

    assertEquals(listOf(picture to context.getString(R.string.image_default_name)), picked)
  }

  @Test
  fun leaveDialogLeavesOrStays() {
    var left = 0
    var stayed = 0
    composeTestRule.setContent {
      LeaveWhileUploadingDialog(onLeave = { left++ }, onStay = { stayed++ })
    }

    composeTestRule.onNodeWithTag(C.Tag.image_leave_dialog).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.image_leave_message))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.image_leave_stay).performClick()
    assertEquals(0 to 1, left to stayed)
    composeTestRule.onNodeWithTag(C.Tag.image_leave_confirm).performClick()
    assertEquals(1 to 1, left to stayed)
  }

  private companion object {
    const val PICK = "pick"
    // SnackbarDuration.Short lasts 4 seconds.
    const val SNACKBAR_SHORT_MS = 4_500L
  }
}
