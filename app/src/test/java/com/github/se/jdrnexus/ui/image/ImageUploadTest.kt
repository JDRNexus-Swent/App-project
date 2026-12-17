// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.image

import android.content.Context
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.material3.Button
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.image.ImageError
import com.github.se.jdrnexus.model.soundboard.FakeAudioProvider
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.utils.RecordingPickerOwner
import com.github.se.jdrnexus.utils.answerLastPick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric

/** Tests of the shared image-upload pieces in `ImageUpload.kt`. */
@RunWith(AndroidJUnit4::class)
class ImageUploadTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val networkMessage = context.getString(R.string.image_error_network)
  private val formatMessage = context.getString(R.string.image_error_format)
  private val nameLabel = context.getString(R.string.workspace_name)
  private val filePicker = RecordingPickerOwner()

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
  fun aPickedPictureIsUploadedOnlyOnceNamed() {
    val picked = showFilePicker()

    pickPicture()
    // The picker gives no name here, so the field starts empty.
    composeTestRule.onNodeWithTag(C.Tag.image_name_dialog).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.image_name_input).assertTextEquals(nameLabel, "0/50", "")
    assertEquals(emptyList<Pair<Uri, String>>(), picked)

    composeTestRule.onNodeWithTag(C.Tag.image_name_input).performTextInput("  Harbour map ")
    composeTestRule.onNodeWithTag(C.Tag.image_name_upload).performClick()

    assertEquals(listOf(PICTURE to "Harbour map"), picked)
    composeTestRule.onNodeWithTag(C.Tag.image_name_dialog).assertDoesNotExist()
  }

  @Test
  fun theFieldStartsWithThePictureNameWithoutItsExtension() {
    val provider = Robolectric.setupContentProvider(FakeAudioProvider::class.java, NAMED_AUTHORITY)
    provider.files["7"] = FakeAudioProvider.Served("Harbour map.png", "image/png", ByteArray(1))
    val named = Uri.parse("content://$NAMED_AUTHORITY/7")
    val picked = showFilePicker()

    composeTestRule.onNodeWithTag(PICK).performClick()
    composeTestRule.runOnIdle { filePicker.answerLastPick(named) }

    composeTestRule
        .onNodeWithTag(C.Tag.image_name_input)
        .assertTextEquals(nameLabel, "11/50", "Harbour map")
    composeTestRule.onNodeWithTag(C.Tag.image_name_upload).performClick()
    assertEquals(listOf(named to "Harbour map"), picked)
  }

  @Test
  fun aTypedNameIsCutToTheMaximumLength() {
    val picked = showFilePicker()

    pickPicture()
    composeTestRule
        .onNodeWithTag(C.Tag.image_name_input)
        .performTextInput("a".repeat(JDRFile.MAX_NAME_LENGTH + 10))
    composeTestRule.onNodeWithTag(C.Tag.image_name_upload).performClick()

    assertEquals(listOf(PICTURE to "a".repeat(JDRFile.MAX_NAME_LENGTH)), picked)
  }

  @Test
  fun aLongPictureNameIsCutToTheMaximumLength() {
    val provider = Robolectric.setupContentProvider(FakeAudioProvider::class.java, NAMED_AUTHORITY)
    provider.files["8"] =
        FakeAudioProvider.Served(
            "b".repeat(JDRFile.MAX_NAME_LENGTH + 10) + ".png",
            "image/png",
            ByteArray(1),
        )
    val named = Uri.parse("content://$NAMED_AUTHORITY/8")
    val picked = showFilePicker()

    composeTestRule.onNodeWithTag(PICK).performClick()
    composeTestRule.runOnIdle { filePicker.answerLastPick(named) }
    composeTestRule.onNodeWithTag(C.Tag.image_name_upload).performClick()

    assertEquals(listOf(named to "b".repeat(JDRFile.MAX_NAME_LENGTH)), picked)
  }

  @Test
  fun anEmojiAtTheLimitIsNotSplitInATypedName() {
    val picked = showFilePicker()
    val start = "a".repeat(JDRFile.MAX_NAME_LENGTH - 1)

    pickPicture()
    composeTestRule.onNodeWithTag(C.Tag.image_name_input).performTextInput(start + "😀")
    composeTestRule.onNodeWithTag(C.Tag.image_name_upload).performClick()

    assertEquals(listOf(PICTURE to start), picked)
  }

  @Test
  fun anEmojiAtTheLimitIsNotSplitInAPictureName() {
    val provider = Robolectric.setupContentProvider(FakeAudioProvider::class.java, NAMED_AUTHORITY)
    val start = "b".repeat(JDRFile.MAX_NAME_LENGTH - 1)
    provider.files["9"] = FakeAudioProvider.Served("$start😀.png", "image/png", ByteArray(1))
    val named = Uri.parse("content://$NAMED_AUTHORITY/9")
    val picked = showFilePicker()

    composeTestRule.onNodeWithTag(PICK).performClick()
    composeTestRule.runOnIdle { filePicker.answerLastPick(named) }
    composeTestRule.onNodeWithTag(C.Tag.image_name_upload).performClick()

    assertEquals(listOf(named to start), picked)
  }

  @Test
  fun anEmptyNameUploadsThePictureAsImage() {
    val picked = showFilePicker()

    pickPicture()
    composeTestRule.onNodeWithTag(C.Tag.image_name_upload).performClick()

    assertEquals(listOf(PICTURE to context.getString(R.string.image_default_name)), picked)
  }

  @Test
  fun cancelOrCloseUploadsNothing() {
    val picked = showFilePicker()

    for (tag in listOf(C.Tag.image_name_cancel, C.Tag.image_name_close)) {
      pickPicture()
      composeTestRule.onNodeWithTag(tag).performClick()

      composeTestRule.onNodeWithTag(C.Tag.image_name_dialog).assertDoesNotExist()
    }
    assertEquals(emptyList<Pair<Uri, String>>(), picked)
  }

  @Test
  fun theNameDialogAndItsTextSurviveRecreation() {
    val picked = mutableListOf<Pair<Uri, String>>()
    val restoration = StateRestorationTester(composeTestRule)
    restoration.setContent { FilePickerButton(filePicker, picked) }
    pickPicture()
    composeTestRule.onNodeWithTag(C.Tag.image_name_input).performTextInput("Map")

    restoration.emulateSavedInstanceStateRestore()

    composeTestRule.onNodeWithTag(C.Tag.image_name_input).assertTextEquals(nameLabel, "3/50", "Map")
    composeTestRule.onNodeWithTag(C.Tag.image_name_upload).performClick()
    assertEquals(listOf(PICTURE to "Map"), picked)
  }

  /** Shows a button opening [rememberImageFilePicker]; returns what it hands over to upload. */
  private fun showFilePicker(): List<Pair<Uri, String>> {
    val picked = mutableListOf<Pair<Uri, String>>()
    composeTestRule.setContent { FilePickerButton(filePicker, picked) }
    return picked
  }

  /** Taps the button of [FilePickerButton] and answers the picker with [PICTURE]. */
  private fun pickPicture() {
    composeTestRule.onNodeWithTag(PICK).performClick()
    composeTestRule.runOnIdle { filePicker.answerLastPick(PICTURE) }
    composeTestRule.waitForIdle()
  }

  /** [rememberImageFilePicker] behind a button, with its name dialog drawn inline. */
  @Composable
  private fun FilePickerButton(
      picker: RecordingPickerOwner,
      picked: MutableList<Pair<Uri, String>>,
  ) {
    CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
      val pick =
          rememberImageFilePicker(renderDialogsAsWindow = false) { image, name ->
            picked += image to name
          }
      Button(onClick = pick, modifier = Modifier.testTag(PICK)) { Text("Pick") }
    }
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
    val PICTURE: Uri = Uri.parse("content://media/picker/0/42")
    // Authority of a provider that names its pictures, as a file manager does.
    const val NAMED_AUTHORITY = "com.github.se.jdrnexus.test.pictures"
    // SnackbarDuration.Short lasts 4 seconds.
    const val SNACKBAR_SHORT_MS = 4_500L
  }
}
