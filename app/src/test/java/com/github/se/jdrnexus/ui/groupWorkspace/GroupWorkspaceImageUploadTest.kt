// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.groupWorkspace

import android.content.Context
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.image.ImageError
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.Placement
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.FakeConnectivityRepository
import com.github.se.jdrnexus.utils.FakeImageRepository
import com.github.se.jdrnexus.utils.NavigationGroupRepository
import com.github.se.jdrnexus.utils.NavigationWorkspaceRepository
import com.github.se.jdrnexus.utils.RecordingPickerOwner
import com.github.se.jdrnexus.utils.answerLastPick
import com.github.se.jdrnexus.utils.pickImageAndUpload
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Tests of adding an image from the item-creation dialog of [GroupWorkspaceScreen]. */
@RunWith(AndroidJUnit4::class)
class GroupWorkspaceImageUploadTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val picture = Uri.parse("content://media/picker/0/42")
  private val picker = RecordingPickerOwner()
  private val networkMessage = context.getString(R.string.image_error_network)
  private var backs = 0
  private val tabs = mutableListOf<String>()

  @Test
  fun imageOptionOpensThePickerAndUploadsThePickedPictureAsAnImage() {
    val images = FakeImageRepository()
    showScreen(images)

    chooseImageOption()

    assertEquals(1, picker.requestCodes.size)
    val (file, image) = images.uploads.single()
    assertEquals(picture, image)
    assertEquals(context.getString(R.string.image_default_name), file.name)
    assertEquals(DocumentType.IMAGE, file.type)
    assertEquals(GROUP_ID, file.placements.getValue(GROUP_ID).folderId)
  }

  @Test
  fun closingThePickerUploadsNothing() {
    val images = FakeImageRepository()
    showScreen(images)

    chooseImageOption(picked = null)

    assertEquals(1, picker.requestCodes.size)
    assertEquals(0, images.uploads.size)
  }

  @Test
  fun runningUploadShowsItsProgressAndDisablesTheImageOption() {
    showScreen(runningUpload())

    chooseImageOption()

    composeTestRule.onNodeWithText(halfUploaded()).assertIsDisplayed()
    openCreateItemDialog()
    composeTestRule.onNodeWithTag(C.Tag.workspace_create_item_image).assertIsNotEnabled()
  }

  @Test
  fun uploadFailureIsShownInASnackbar() {
    showScreen(FakeImageRepository(failure = ImageError.TOO_LARGE))

    chooseImageOption()

    composeTestRule
        .onNodeWithText(context.getString(R.string.image_error_too_large))
        .assertIsDisplayed()
  }

  @Test
  fun failureWhileADialogIsOpenIsShownOnceItCloses() {
    val gate = CompletableDeferred<Unit>()
    val images = FakeImageRepository(failure = ImageError.NETWORK, gate = gate)
    showScreen(images)
    chooseImageOption()
    openCreateItemDialog()

    gate.complete(Unit)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText(networkMessage).assertDoesNotExist()

    composeTestRule.onNodeWithTag(C.Tag.workspace_create_item_cancel).performClick()
    composeTestRule.onNodeWithText(networkMessage).assertIsDisplayed()
  }

  @Test
  fun backWithoutUploadLeavesAtOnce() {
    showScreen(FakeImageRepository())

    pressTopBarBack()

    assertEquals(1, backs)
    composeTestRule.onNodeWithTag(C.Tag.image_leave_dialog).assertDoesNotExist()
  }

  @Test
  fun backWhileUploadingAsksAndStayKeepsTheUpload() {
    showScreen(runningUpload())
    chooseImageOption()

    pressTopBarBack()
    composeTestRule.onNodeWithTag(C.Tag.image_leave_dialog).assertIsDisplayed()
    assertEquals(0, backs)

    composeTestRule.onNodeWithTag(C.Tag.image_leave_stay).performClick()

    composeTestRule.onNodeWithTag(C.Tag.image_leave_dialog).assertDoesNotExist()
    composeTestRule.onNodeWithText(halfUploaded()).assertIsDisplayed()
    assertEquals(0, backs)
  }

  @Test
  fun systemBackAtTheRootWhileUploadingAsksThenLeaves() {
    showScreen(runningUpload())
    chooseImageOption()

    Espresso.pressBack()
    composeTestRule.onNodeWithTag(C.Tag.image_leave_dialog).assertIsDisplayed()
    assertEquals(0, backs)

    composeTestRule.onNodeWithTag(C.Tag.image_leave_confirm).performClick()
    assertEquals(1, backs)
  }

  @Test
  fun backInAFolderWhileUploadingGoesUpWithoutAsking() {
    val folder =
        JDRFile(id = "folder-1", name = "Maps", ownerId = USER_ID, type = DocumentType.FOLDER)
            .withPlacement(GROUP_ID, Placement(GROUP_ID, isHidden = false))
    showScreen(runningUpload(), listOf(folder))
    composeTestRule.onNodeWithText("Maps").performClick()
    composeTestRule.waitForIdle()
    chooseImageOption()

    pressTopBarBack()

    composeTestRule.onNodeWithTag(C.Tag.image_leave_dialog).assertDoesNotExist()
    composeTestRule.onNodeWithText(GROUP_NAME).assertIsDisplayed()
    composeTestRule.onNodeWithText(halfUploaded()).assertIsDisplayed()
    assertEquals(0, backs)
  }

  @Test
  fun everyTabAsksWhileUploadingAndNavigatesAtOnceOtherwise() {
    showScreen(runningUpload())
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("map")).performClick()
    assertEquals(listOf("Map"), tabs)
    chooseImageOption()

    for (tab in listOf("home", "campaigns", "files", "map")) {
      composeTestRule.onNodeWithTag(C.Tag.bottomTab(tab)).performClick()
      composeTestRule.onNodeWithTag(C.Tag.image_leave_dialog).assertIsDisplayed()
      composeTestRule.onNodeWithTag(C.Tag.image_leave_stay).performClick()
    }
    assertEquals(listOf("Map"), tabs)

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("home")).performClick()
    composeTestRule.onNodeWithTag(C.Tag.image_leave_confirm).performClick()
    assertEquals(listOf("Map", "Home"), tabs)
  }

  @Test
  fun leaveDialogClosesWhenTheUploadEnds() {
    val gate = CompletableDeferred<Unit>()
    showScreen(FakeImageRepository(progressSteps = listOf(0.5f), gate = gate))
    chooseImageOption()
    pressTopBarBack()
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
    chooseImageOption()
    pressTopBarBack()

    restoration.emulateSavedInstanceStateRestore()

    composeTestRule.onNodeWithTag(C.Tag.image_leave_dialog).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.image_leave_confirm).performClick()
    assertEquals(1, backs)
  }

  @Test
  fun connectionLostWhileNamingDisablesUploadAndSaysWhy() {
    val images = FakeImageRepository()
    val connectivity = FakeConnectivityRepository()
    showScreen(images, connectivity = connectivity)
    openCreateItemDialog()
    composeTestRule.onNodeWithTag(C.Tag.workspace_create_item_image).performClick()
    composeTestRule.runOnIdle { picker.answerLastPick(picture) }
    composeTestRule.onNodeWithTag(C.Tag.image_name_upload).assertIsEnabled()

    connectivity.online.value = false
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.image_name_upload).assertIsNotEnabled()
    composeTestRule
        .onNode(
            hasText(context.getString(R.string.needs_connection)) and
                hasAnyAncestor(hasTestTag(C.Tag.image_name_dialog))
        )
        .assertIsDisplayed()
    assertEquals(0, images.uploads.size)
  }

  /** An upload that reports half its progress, then waits until the test ends. */
  private fun runningUpload() =
      FakeImageRepository(progressSteps = listOf(0.5f), gate = CompletableDeferred())

  private fun halfUploaded() = context.getString(R.string.image_uploading, 50)

  private fun showScreen(
      images: FakeImageRepository,
      files: List<JDRFile> = emptyList(),
      connectivity: FakeConnectivityRepository = FakeConnectivityRepository(),
      setContent: (@Composable () -> Unit) -> Unit = composeTestRule::setContent,
  ) {
    val auth = mockk<AuthRepository>()
    every { auth.authState } returns flowOf(AuthUser(USER_ID, "player@example.com", "Player"))
    val viewModel =
        GroupWorkspaceViewModel(
            groupId = GROUP_ID,
            groupRepository =
                NavigationGroupRepository(
                    CampaignGroup(
                        id = GROUP_ID,
                        gameMasterId = "game-master",
                        participantIds = listOf(USER_ID),
                    )
                ),
            repository = NavigationWorkspaceRepository(files),
            authRepository = auth,
            connectivityRepository = connectivity,
            imageRepository = images,
        )
    setContent {
      SampleAppTheme {
        CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
          GroupWorkspaceScreen(
              gwViewModel = viewModel,
              groupId = GROUP_ID,
              groupName = GROUP_NAME,
              onBack = { backs++ },
              onTabSelected = { tabs += it },
              renderDialogsAsWindow = false,
          )
        }
      }
    }
    composeTestRule.waitForIdle()
  }

  private fun pressTopBarBack() {
    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()
    composeTestRule.waitForIdle()
  }

  private fun openCreateItemDialog() {
    composeTestRule.onNodeWithTag(C.Tag.workspace_actions_fab).performClick()
    composeTestRule.onNodeWithTag(C.Tag.workspace_create_item).performClick()
    composeTestRule.waitForIdle()
  }

  /**
   * Chooses "Image" in the item-creation dialog; the photo picker answers with [picked], which is
   * uploaded under the proposed name.
   */
  private fun chooseImageOption(picked: Uri? = picture) {
    openCreateItemDialog()
    composeTestRule.onNodeWithTag(C.Tag.workspace_create_item_image).performClick()
    composeTestRule.pickImageAndUpload(picker, picked)
  }

  private companion object {
    const val GROUP_ID = "group-1"
    const val GROUP_NAME = "Crown"
    const val USER_ID = "user-1"
  }
}
