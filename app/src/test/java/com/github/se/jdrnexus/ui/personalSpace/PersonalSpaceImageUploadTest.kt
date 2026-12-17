// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.personalSpace

import android.content.Context
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.image.ImageError
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.FakeConnectivityRepository
import com.github.se.jdrnexus.utils.FakeImageRepository
import com.github.se.jdrnexus.utils.FakeUserGroupsRepository
import com.github.se.jdrnexus.utils.NavigationWorkspaceRepository
import com.github.se.jdrnexus.utils.RecordingPickerOwner
import com.github.se.jdrnexus.utils.pickImageAndUpload
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Tests of adding an image from the "+" menu of [PersonalSpaceScreen], and of image items. */
@RunWith(AndroidJUnit4::class)
class PersonalSpaceImageUploadTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val picture = Uri.parse("content://media/picker/0/42")
  private val picker = RecordingPickerOwner()
  private var backs = 0
  private val tabs = mutableListOf<String>()

  @Test
  fun newImageOpensThePickerAndUploadsThePickedPictureToTheRoot() {
    val images = FakeImageRepository()
    showScreen(images)

    chooseNewImage()

    assertEquals(1, picker.requestCodes.size)
    val (file, image) = images.uploads.single()
    assertEquals(picture, image)
    assertEquals(context.getString(R.string.image_default_name), file.name)
    assertEquals(USER_ID, file.ownerId)
    assertEquals("", file.personalParentId)
  }

  @Test
  fun runningUploadShowsItsProgressAndDisablesNewImage() {
    showScreen(runningUpload())

    chooseNewImage()

    composeTestRule.onNodeWithText(halfUploaded()).assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription("Add item").performClick()
    composeTestRule.onNodeWithTag(C.Tag.personal_new_image).assertIsNotEnabled()
  }

  @Test
  fun uploadFailureIsShownInASnackbar() {
    showScreen(FakeImageRepository(failure = ImageError.UNSUPPORTED_FORMAT))

    chooseNewImage()

    composeTestRule
        .onNodeWithText(context.getString(R.string.image_error_format))
        .assertIsDisplayed()
  }

  @Test
  fun backWithoutUploadLeavesAtOnce() {
    showScreen(FakeImageRepository())

    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()

    assertEquals(1, backs)
    composeTestRule.onNodeWithTag(C.Tag.image_leave_dialog).assertDoesNotExist()
  }

  @Test
  fun backWhileUploadingAsksAndStayKeepsTheUpload() {
    val images = runningUpload()
    showScreen(images)
    chooseNewImage()

    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()
    composeTestRule.onNodeWithTag(C.Tag.image_leave_dialog).assertIsDisplayed()
    assertEquals(0, backs)

    composeTestRule.onNodeWithTag(C.Tag.image_leave_stay).performClick()

    composeTestRule.onNodeWithTag(C.Tag.image_leave_dialog).assertDoesNotExist()
    composeTestRule.onNodeWithText(halfUploaded()).assertIsDisplayed()
    assertEquals(0, backs)
  }

  @Test
  fun backWhileUploadingLeavesOnceConfirmed() {
    showScreen(runningUpload())
    chooseNewImage()

    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()
    composeTestRule.onNodeWithTag(C.Tag.image_leave_confirm).performClick()

    assertEquals(1, backs)
    composeTestRule.onNodeWithTag(C.Tag.image_leave_dialog).assertDoesNotExist()
  }

  @Test
  fun backInAFolderWhileUploadingGoesUpWithoutAsking() {
    val folder =
        JDRFile(id = "folder-1", name = "Maps", ownerId = USER_ID, type = DocumentType.FOLDER)
    showScreen(runningUpload(), listOf(folder))
    composeTestRule.onNodeWithText("Maps").performClick()
    composeTestRule.waitForIdle()
    chooseNewImage()

    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()

    composeTestRule.onNodeWithTag(C.Tag.image_leave_dialog).assertDoesNotExist()
    composeTestRule.onNodeWithText("Personal Space").assertIsDisplayed()
    composeTestRule.onNodeWithText(halfUploaded()).assertIsDisplayed()
    assertEquals(0, backs)
  }

  @Test
  fun everyTabAsksWhileUploadingAndNavigatesAtOnceOtherwise() {
    showScreen(runningUpload())
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("map")).performClick()
    assertEquals(listOf("Map"), tabs)
    chooseNewImage()

    for (tab in listOf("home", "campaigns", "files", "map")) {
      composeTestRule.onNodeWithTag(C.Tag.bottomTab(tab)).performClick()
      composeTestRule.onNodeWithTag(C.Tag.image_leave_dialog).assertIsDisplayed()
      composeTestRule.onNodeWithTag(C.Tag.image_leave_stay).performClick()
    }
    assertEquals(listOf("Map"), tabs)

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).performClick()
    composeTestRule.onNodeWithTag(C.Tag.image_leave_confirm).performClick()
    assertEquals(listOf("Map", "Campaigns"), tabs)
  }

  @Test
  fun leaveDialogClosesWhenTheUploadEnds() {
    val gate = CompletableDeferred<Unit>()
    showScreen(FakeImageRepository(progressSteps = listOf(0.5f), gate = gate))
    chooseNewImage()
    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()
    composeTestRule.onNodeWithTag(C.Tag.image_leave_dialog).assertIsDisplayed()

    gate.complete(Unit)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.image_leave_dialog).assertDoesNotExist()
    assertEquals(0, backs)
  }

  @Test
  fun leaveDialogSurvivesRecreation() {
    val restoration = StateRestorationTester(composeTestRule)
    showScreen(runningUpload()) { restoration.setContent(it) }
    chooseNewImage()
    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()

    restoration.emulateSavedInstanceStateRestore()

    composeTestRule.onNodeWithTag(C.Tag.image_leave_dialog).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.image_leave_confirm).performClick()
    assertEquals(1, backs)
  }

  @Test
  fun imageItemShowsItsOwnLabelAndNotItsStoragePath() {
    val image =
        JDRFile(
            id = "image-1",
            name = "Kingdom map",
            ownerId = USER_ID,
            type = DocumentType.IMAGE,
            content = "images/$USER_ID/image-1",
        )
    showScreen(FakeImageRepository(), listOf(image))

    composeTestRule.onNodeWithText("Kingdom map").assertIsDisplayed()
    composeTestRule.onNodeWithText(context.getString(R.string.image_type)).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.workspaceItemIcon(image.id), useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule.onNodeWithText(image.content).assertDoesNotExist()
  }

  /** An upload that reports half its progress, then waits until the test ends. */
  private fun runningUpload() =
      FakeImageRepository(progressSteps = listOf(0.5f), gate = CompletableDeferred())

  private fun halfUploaded() = context.getString(R.string.image_uploading, 50)

  private fun showScreen(
      images: FakeImageRepository,
      files: List<JDRFile> = emptyList(),
      setContent: (@Composable () -> Unit) -> Unit = composeTestRule::setContent,
  ) {
    val auth = mockk<AuthRepository>()
    every { auth.authState } returns flowOf(AuthUser(USER_ID, "player@example.com", "Player"))
    val viewModel =
        PersonalSpaceViewModel(
            NavigationWorkspaceRepository(files),
            auth,
            FakeConnectivityRepository(),
            FakeUserGroupsRepository(),
            images,
        )
    setContent {
      SampleAppTheme {
        CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
          PersonalSpaceScreen(
              onBackButton = { backs++ },
              personalSpaceViewModel = viewModel,
              onDocumentClicked = {},
              onCreateFile = {},
              onTabSelected = { tabs += it },
              renderDialogsAsWindow = false,
          )
        }
      }
    }
    composeTestRule.waitForIdle()
  }

  /** Picks [picture] through "+" then "New image" and uploads it under the proposed name. */
  private fun chooseNewImage() {
    composeTestRule.onNodeWithContentDescription("Add item").performClick()
    composeTestRule.onNodeWithTag(C.Tag.personal_new_image).performClick()
    composeTestRule.pickImageAndUpload(picker, picture)
  }

  private companion object {
    const val USER_ID = "user-1"
  }
}
