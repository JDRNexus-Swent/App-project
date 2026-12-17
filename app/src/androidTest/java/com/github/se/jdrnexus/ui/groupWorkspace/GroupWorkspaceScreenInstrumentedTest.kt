// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.groupWorkspace

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelStore
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.authentication.AuthError
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthResult
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.connectivity.ConnectivityRepository
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.group.GroupRepository
import com.github.se.jdrnexus.model.image.ImageRepositoryProvider
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.FileEdit
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.Placement
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.LoadState
import com.github.se.jdrnexus.ui.components.LocalIsOnline
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.FolderCardAction
import com.github.se.jdrnexus.utils.assertSharedFolderCard
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GroupWorkspaceScreenInstrumentedTest {
  @get:Rule val composeTestRule = createComposeRule()

  private var viewModelStore: ViewModelStore? = null

  @After
  fun releaseViewModel() {
    viewModelStore?.clear()
  }

  // Verifies the initial screen, default tab, role label, and empty workspace presentation.
  @Test
  fun initialScreenShowsDefaultCampaignsTabAndEmptyState() {
    showScreen(WorkspaceFakeRepository(), Role.PLAYER)

    // Verify the default Campaigns tab is displayed and selected.
    composeTestRule.onNodeWithText("Campaigns").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.bottomTab("campaigns"))
        .assertIsDisplayed()
        .assertIsSelected()

    // Verify the player role and empty workspace state.
    composeTestRule.onNodeWithText("PLAYER").assertIsDisplayed()
    composeTestRule.onNodeWithText("No files yet").assertIsDisplayed()

    // Verify the shared top bar shows the group name.
    composeTestRule
        .onNode(
            hasText("Ashen Realms") and hasAnyAncestor(hasTestTag(C.Tag.shared_top_bar)),
            useUnmergedTree = true,
        )
        .assertIsDisplayed()
  }

  @Test
  fun signingOutClearsWorkspaceAndHidesWorkspaceActions() {
    val authRepository = FakeAuthRepository()
    val viewModel =
        showScreen(
            WorkspaceFakeRepository(listOf(file("notes", "Notes", DocumentType.TEXT))),
            Role.GAME_MASTER,
            authRepository = authRepository,
        )

    composeTestRule.waitUntil(5_000) { viewModel.uiState.value.loadState == LoadState.Success }
    composeTestRule.onNodeWithTag(C.Tag.workspaceItem("notes"), true).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.workspace_actions_fab, true).assertIsDisplayed()

    authRepository.setUser(null)

    composeTestRule.waitUntil(5_000) { viewModel.uiState.value.loadState == LoadState.SignedOut }
    composeTestRule.onNodeWithText("Sign in to view this workspace.").assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.workspaceItem("notes"), true).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.workspace_actions_fab, true).assertCountEquals(0)
  }

  @Test
  fun offlineBannerShowsUnderTheTopBarOnlyWhileOffline() {
    val isOnline = mutableStateOf(false)
    showScreen(WorkspaceFakeRepository(), Role.PLAYER, isOnline = isOnline)

    val banner =
        composeTestRule
            .onNodeWithTag(C.Tag.offline_banner, useUnmergedTree = true)
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
    val topBar = composeTestRule.onNodeWithTag(C.Tag.shared_top_bar).getUnclippedBoundsInRoot()
    val content =
        composeTestRule
            .onNodeWithTag(C.Tag.workspace_empty)
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
    assertTrue("the banner overlaps the top bar", banner.top >= topBar.bottom)
    assertTrue("the banner overlaps the content", banner.bottom <= content.top)

    composeTestRule.runOnIdle { isOnline.value = true }

    composeTestRule.onNodeWithTag(C.Tag.offline_banner, useUnmergedTree = true).assertDoesNotExist()
  }

  // Verifies the shared bottom navigation destinations and selection behavior.
  @Test
  fun bottomNavigationShowsSharedTabsAndUpdatesSelection() {
    val selectedTabs = mutableListOf<String>()
    showScreen(
        WorkspaceFakeRepository(),
        Role.PLAYER,
        onTabSelected = { selectedTabs += it },
    )

    composeTestRule.onNodeWithTag(C.Tag.shared_bottom_bar).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).assertIsSelected()
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("home")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("map")).assertIsDisplayed()

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()
    assertEquals(listOf("Files"), selectedTabs)
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).assertIsSelected()
  }

  // Verifies root back navigation invokes the parent navigation callback.
  @Test
  fun backAtRootNavigatesToParent() {
    var navigatedBack = false
    showScreen(WorkspaceFakeRepository(), Role.PLAYER, onBack = { navigatedBack = true })

    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()

    assertTrue(navigatedBack)
  }

  // Verifies folders, nested files, and navigation back to the root.
  @Test
  fun folderNavigationShowsChildrenAndReturnsToRoot() {
    val folder = file("folder", "World", DocumentType.FOLDER)
    val nested = file("nested", "Map", DocumentType.TEXT, folder.id)
    val repository = WorkspaceFakeRepository(listOf(folder, nested))
    val viewModel = showScreen(repository, Role.GAME_MASTER)

    composeTestRule.onNodeWithTag(C.Tag.workspaceItem("folder"), true).performClick()
    composeTestRule.waitUntil(5_000) { viewModel.uiState.value.currentFolderId == folder.id }
    composeTestRule.onNodeWithTag(C.Tag.workspaceItem("nested"), true).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()
    composeTestRule.waitUntil(5_000) { viewModel.uiState.value.currentFolderId.isEmpty() }
    composeTestRule.onNodeWithTag(C.Tag.workspaceItem("folder"), true).assertIsDisplayed()
  }

  // Verifies Android system back navigates from a subfolder instead of exiting the workspace.
  @Test
  fun systemBackFromSubfolderNavigatesToParent() {
    val folder = file("folder", "World", DocumentType.FOLDER)
    val nested = file("nested", "Map", DocumentType.TEXT, folder.id)
    val viewModel =
        showScreen(
            WorkspaceFakeRepository(listOf(folder, nested)),
            Role.GAME_MASTER,
        )

    composeTestRule.onNodeWithTag(C.Tag.workspaceItem("folder"), true).performClick()

    composeTestRule.waitUntil(5_000) { viewModel.uiState.value.currentFolderId == folder.id }

    Espresso.pressBack()

    composeTestRule.waitUntil(5_000) { viewModel.uiState.value.currentFolderId.isEmpty() }

    composeTestRule.onNodeWithTag(C.Tag.workspaceItem("folder"), true).assertIsDisplayed()
  }

  // Verifies folder history survives saved-state restoration and still supports back navigation.
  @Test
  fun backNavigationWorksAfterStateRestoration() {
    val folder = file("folder", "World", DocumentType.FOLDER)
    val nested = file("nested", "Map", DocumentType.TEXT, folder.id)
    val viewModel =
        showScreen(
            WorkspaceFakeRepository(listOf(folder, nested)),
            Role.GAME_MASTER,
            setContent = false,
        )
    val restorationTester = StateRestorationTester(composeTestRule)

    restorationTester.setContent {
      SampleAppTheme {
        GroupWorkspaceScreen(
            gwViewModel = viewModel,
            groupId = GROUP,
            groupName = "Ashen Realms",
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.workspaceItem("folder"), true).performClick()
    composeTestRule.waitUntil(5_000) { viewModel.uiState.value.currentFolderId == folder.id }
    restorationTester.emulateSavedInstanceStateRestore()
    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()

    composeTestRule.waitUntil(5_000) { viewModel.uiState.value.currentFolderId.isEmpty() }
    composeTestRule.onNodeWithTag(C.Tag.workspaceItem("folder"), true).assertIsDisplayed()
  }

  // Verifies opening a file without a navigation callback shows the placeholder dialog.
  @Test
  fun clickingFileShowsViewingPlaceholder() {
    val notes = file("notes", "Notes", DocumentType.TEXT)
    showScreen(WorkspaceFakeRepository(listOf(notes)), Role.PLAYER)

    composeTestRule.onNodeWithTag(C.Tag.workspaceItem("notes"), true).performClick()

    composeTestRule.onNodeWithText("File viewing unavailable").assertIsDisplayed()
    composeTestRule
        .onNodeWithText("Viewing files from the group workspace is not available yet.")
        .assertIsDisplayed()
  }

  // Verifies a loading workspace is shown instead of an empty state.
  @Test
  fun loadingStateIsRendered() {
    val gate = CompletableDeferred<Unit>()
    val loading = showScreen(WorkspaceFakeRepository(rootGate = gate), Role.PLAYER)
    composeTestRule.onNodeWithText("No files yet").assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.workspace_loading).assertIsDisplayed()
    gate.complete(Unit)
    composeTestRule.waitUntil(5_000) { loading.uiState.value.loadState == LoadState.Success }
    composeTestRule.onAllNodesWithTag(C.Tag.workspace_loading).assertCountEquals(0)
  }

  @Test
  fun gameMasterSeesHiddenItemAndCanShowIt() {
    val hidden =
        file("hidden", "Hidden", DocumentType.TEXT)
            .copy(placements = mapOf(GROUP to Placement(GROUP, true)))
    showScreen(WorkspaceFakeRepository(listOf(hidden)), Role.GAME_MASTER)

    composeTestRule.onNodeWithTag(C.Tag.workspaceItem("hidden"), true).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.workspaceVisibility("hidden"), true).assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription("Show Hidden").assertIsDisplayed()
  }

  @Test
  fun playerDoesNotSeeAnotherMembersHiddenItem() {
    val hidden =
        file("hidden", "Hidden", DocumentType.TEXT)
            .copy(placements = mapOf(GROUP to Placement(GROUP, true)))
    val visible = file("visible", "Visible", DocumentType.TEXT)
    showScreen(WorkspaceFakeRepository(listOf(hidden, visible)), Role.PLAYER)

    // Wait for the list to load, so the count below cannot pass while still loading.
    composeTestRule.onNodeWithTag(C.Tag.workspaceItem("visible"), true).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.workspaceItem("hidden"), true).assertCountEquals(0)
  }

  // Verifies a repository failure is shown instead of an empty state.
  @Test
  fun errorStateIsRendered() {
    val error = showScreen(WorkspaceFakeRepository(rootFailure = "Read denied"), Role.PLAYER)
    composeTestRule.waitUntil(5_000) { error.uiState.value.loadState is LoadState.Error }
    composeTestRule
        .onAllNodesWithText("Unable to load the group workspace.")
        .onFirst()
        .assertIsDisplayed()
    composeTestRule.onAllNodesWithText("Read denied").assertCountEquals(0)
  }

  // Verifies Game Masters can create folders through the visible dialog workflow.
  @Test
  fun gameMasterCreatesFolder() {
    val repository = WorkspaceFakeRepository()
    showScreen(repository, Role.GAME_MASTER)

    openNewFolderDialog()
    composeTestRule.onNodeWithTag(C.Tag.workspace_create_folder_dialog, true).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.workspace_create_item_dialog, true).assertCountEquals(0)
    typeFolderName("Treasure")
    composeTestRule.onNodeWithTag(C.Tag.workspace_create_folder_confirm, true).performClick()

    composeTestRule.waitUntil(5_000) { repository.files.values.any { it.name == "Treasure" } }
    composeTestRule.onNodeWithTag(C.Tag.workspaceItem("created-1"), true).assertIsDisplayed()
  }

  // Verifies a player gets the same menu actions and creation options as a Game Master.
  @Test
  fun playerSeesEveryCreationOption() {
    showScreen(WorkspaceFakeRepository(), Role.PLAYER)

    openActions()
    composeTestRule.onNodeWithTag(C.Tag.workspace_add_file, true).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.workspace_create_item, true).performClick()

    assertCreationOptionsAvailable()
  }

  // Verifies a Game Master sees every creation option with the expected enabled state.
  @Test
  fun gameMasterSeesEveryCreationOption() {
    showScreen(WorkspaceFakeRepository(), Role.GAME_MASTER)

    openCreateItemDialog()

    assertCreationOptionsAvailable()
  }

  // Verifies a player can create a folder through the dialogs and then sees it.
  @Test
  fun playerCreatesFolderThroughDialogs() {
    val repository = WorkspaceFakeRepository()
    showScreen(repository, Role.PLAYER)
    openNewFolderDialog()
    typeFolderName("Maps")
    composeTestRule.onNodeWithTag(C.Tag.workspace_create_folder_confirm, true).performClick()

    composeTestRule.waitUntil(5_000) { "created-1" in repository.files }
    assertEquals(USER, repository.files.getValue("created-1").ownerId)
    composeTestRule.onNodeWithTag(C.Tag.workspaceItem("created-1"), true).assertIsDisplayed()
  }

  // The new folder dialog cuts a typed name to the file name limit.
  @Test
  fun newFolderNameIsCutToTheMaximumLength() {
    val repository = WorkspaceFakeRepository()
    showScreen(repository, Role.PLAYER)
    openNewFolderDialog()
    typeFolderName("a".repeat(JDRFile.MAX_NAME_LENGTH + 10))
    composeTestRule.onNodeWithTag(C.Tag.file_name_counter, true).assertTextEquals("50/50")
    composeTestRule.onNodeWithTag(C.Tag.workspace_create_folder_confirm, true).performClick()

    composeTestRule.waitUntil(5_000) { "created-1" in repository.files }
    assertEquals("a".repeat(JDRFile.MAX_NAME_LENGTH), repository.files.getValue("created-1").name)
  }

  // An emoji across the limit of a new folder's name is dropped whole, not split in two.
  @Test
  fun newFolderNameDropsAnEmojiAcrossTheLimitWhole() {
    val repository = WorkspaceFakeRepository()
    val start = "a".repeat(JDRFile.MAX_NAME_LENGTH - 1)
    showScreen(repository, Role.PLAYER)
    openNewFolderDialog()
    typeFolderName(start + "😀")
    composeTestRule.onNodeWithTag(C.Tag.file_name_counter, true).assertTextEquals("49/50")
    composeTestRule.onNodeWithTag(C.Tag.workspace_create_folder_confirm, true).performClick()

    composeTestRule.waitUntil(5_000) { "created-1" in repository.files }
    assertEquals(start, repository.files.getValue("created-1").name)
  }

  // Verifies a failed folder creation keeps the dialog open and shows the error.
  @Test
  fun failedFolderCreationKeepsDialogOpenWithError() {
    val repository = WorkspaceFakeRepository(operationFailure = "Create denied")
    showScreen(repository, Role.PLAYER)
    openNewFolderDialog()
    typeFolderName("Maps")

    confirmNewFolderAndWaitForError("Unable to create the folder.")
    composeTestRule.onAllNodesWithText("Create denied").assertCountEquals(0)

    composeTestRule.onNodeWithTag(C.Tag.workspace_create_folder_dialog, true).assertIsDisplayed()
    assertEquals(emptyMap<String, JDRFile>(), repository.files)
  }

  // Verifies a cancelled folder leaves neither its error nor its name in the next one.
  @Test
  fun cancellingAFailedFolderCreationForgetsItsNameAndError() {
    showScreen(WorkspaceFakeRepository(operationFailure = "Create denied"), Role.PLAYER)
    openNewFolderDialog()
    typeFolderName("Maps")
    confirmNewFolderAndWaitForError("Unable to create the folder.")

    composeTestRule.onNodeWithTag(C.Tag.workspace_create_folder_cancel, true).performClick()

    assertNewFolderDialogClosedWithoutError("Unable to create the folder.")
    openNewFolderDialog()
    composeTestRule.onNodeWithText("Maps").assertDoesNotExist()
  }

  // Verifies system back closes the dialog like Cancel. Nothing is typed, so no keyboard is open to
  // take the back press.
  @Test
  fun systemBackOnTheNewFolderDialogDropsItsError() {
    showScreen(WorkspaceFakeRepository(), Role.PLAYER)
    openNewFolderDialog()
    confirmNewFolderAndWaitForError("Folder name cannot be empty.")

    Espresso.pressBack()

    assertNewFolderDialogClosedWithoutError("Folder name cannot be empty.")
  }

  // Verifies losing the connection with the dialog open blocks the creation and says why.
  @Test
  fun newFolderCannotBeCreatedWhileTheConnectionIsLost() {
    val isOnline = mutableStateOf(true)
    showScreen(WorkspaceFakeRepository(), Role.PLAYER, isOnline = isOnline)
    openNewFolderDialog()
    val create = composeTestRule.onNodeWithTag(C.Tag.workspace_create_folder_confirm, true)
    val hint = composeTestRule.onNodeWithTag(C.Tag.workspace_dialog_needs_connection, true)
    create.assertIsEnabled()
    hint.assertDoesNotExist()

    composeTestRule.runOnIdle { isOnline.value = false }

    create.assertIsNotEnabled()
    hint.assertIsDisplayed()

    composeTestRule.runOnIdle { isOnline.value = true }

    create.assertIsEnabled()
    hint.assertDoesNotExist()
  }

  // Verifies the + button shows and hides the Create and File actions.
  @Test
  fun actionMenuTogglesCreateAndFileActions() {
    showScreen(WorkspaceFakeRepository(), Role.GAME_MASTER)
    composeTestRule.onAllNodesWithTag(C.Tag.workspace_create_item, true).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.workspace_add_file, true).assertCountEquals(0)

    openActions()
    composeTestRule.onNodeWithTag(C.Tag.workspace_create_item, true).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.workspace_add_file, true).assertIsDisplayed()

    openActions()
    composeTestRule.onAllNodesWithTag(C.Tag.workspace_create_item, true).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.workspace_add_file, true).assertCountEquals(0)
  }

  // Verifies Create closes the menu and opens a dialog listing every item type.
  @Test
  fun createActionOpensDialogListingItemTypesAndClosesMenu() {
    showScreen(WorkspaceFakeRepository(), Role.GAME_MASTER)

    openCreateItemDialog()

    composeTestRule.onNodeWithTag(C.Tag.workspace_create_item_dialog, true).assertIsDisplayed()
    composeTestRule.onNodeWithText("Create an item in the current workspace").assertIsDisplayed()
    composeTestRule.onNodeWithText("Choose what you want to create.").assertIsDisplayed()
    composeTestRule.onNodeWithText("Folder").assertIsDisplayed()
    composeTestRule.onNodeWithText("Character").assertIsDisplayed()
    composeTestRule.onNodeWithText("Lore").assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.workspace_create_item, true).assertCountEquals(0)
  }

  // Verifies Lore creates a lore sheet in the group root and reports it.
  @Test
  fun loreOptionCreatesLoreAndReportsItsId() {
    val repository = WorkspaceFakeRepository()
    val createdIds = mutableListOf<String>()
    showScreen(repository, Role.PLAYER, onFileCreated = { createdIds += it.id })
    openCreateItemDialog()

    composeTestRule.onNodeWithTag(C.Tag.workspace_create_item_text, true).performClick()

    composeTestRule.waitUntil(5_000) { createdIds.isNotEmpty() }
    assertEquals(listOf("created-1"), createdIds)
    val created = repository.files.getValue("created-1")
    assertEquals(DocumentType.TEXT, created.type)
    assertEquals("New lore", created.name)
    composeTestRule.onAllNodesWithTag(C.Tag.workspace_create_item_dialog, true).assertCountEquals(0)
  }

  // Verifies Character creates the file in the open folder and reports its ID.
  @Test
  fun characterOptionCreatesCharacterInCurrentFolderAndReportsItsId() {
    val folder = file("folder", "Maps", DocumentType.FOLDER)
    val repository = WorkspaceFakeRepository(listOf(folder))
    val createdIds = mutableListOf<String>()
    showScreen(repository, Role.PLAYER, onFileCreated = { createdIds += it.id })
    composeTestRule.onNodeWithTag(C.Tag.workspaceItem(folder.id), true).performClick()
    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithText("No files yet").fetchSemanticsNodes().isNotEmpty()
    }
    openCreateItemDialog()

    composeTestRule.onNodeWithTag(C.Tag.workspace_create_item_character, true).performClick()

    composeTestRule.waitUntil(5_000) { createdIds.isNotEmpty() }
    assertEquals(listOf("created-1"), createdIds)
    val created = repository.files.getValue("created-1")
    assertEquals(DocumentType.CHARACTER, created.type)
    assertEquals(Placement(folder.id, false), created.placements[GROUP])
    composeTestRule.onAllNodesWithTag(C.Tag.workspace_create_item_dialog, true).assertCountEquals(0)
  }

  // Verifies a failed character creation shows the error and reports no ID.
  @Test
  fun failedCharacterCreationShowsErrorAndDoesNotReportAnId() {
    val createdIds = mutableListOf<String>()
    showScreen(
        WorkspaceFakeRepository(operationFailure = "Create denied"),
        Role.GAME_MASTER,
        onFileCreated = { createdIds += it.id },
    )
    openCreateItemDialog()

    composeTestRule.onNodeWithTag(C.Tag.workspace_create_item_character, true).performClick()

    composeTestRule.waitUntil(5_000) {
      composeTestRule
          .onAllNodesWithText("Unable to create the file.")
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.onNodeWithText("Unable to create the file.").assertIsDisplayed()
    composeTestRule.onAllNodesWithText("Create denied").assertCountEquals(0)
    assertEquals(emptyList<String>(), createdIds)
  }

  // Verifies Folder, Character and Lore are disabled while an operation is running.
  @Test
  fun createOptionsAreDisabledWhileAnOperationIsInProgress() {
    val gate = CompletableDeferred<Unit>()
    val repository = WorkspaceFakeRepository(operationGate = gate)
    showScreen(repository, Role.GAME_MASTER)
    openCreateItemDialog()
    composeTestRule.onNodeWithTag(C.Tag.workspace_create_item_character, true).performClick()
    composeTestRule.waitUntil(5_000) { repository.operationStarted.get() }

    openCreateItemDialog()

    composeTestRule.onNodeWithTag(C.Tag.workspace_create_item_folder, true).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.workspace_create_item_character, true).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.workspace_create_item_text, true).assertIsNotEnabled()
    gate.complete(Unit)
    composeTestRule.waitUntil(5_000) { "created-1" in repository.files }
  }

  // Verifies the Cancel button closes the dialog without creating anything.
  @Test
  fun cancellingCreateItemDialogCreatesNothing() {
    val repository = WorkspaceFakeRepository()
    val createdIds = mutableListOf<String>()
    showScreen(repository, Role.GAME_MASTER, onFileCreated = { createdIds += it.id })
    openCreateItemDialog()

    composeTestRule.onNodeWithTag(C.Tag.workspace_create_item_cancel, true).performClick()

    assertCreateItemDialogClosedWithoutEffect(repository, createdIds)
  }

  // Verifies system back closes the dialog without creating anything.
  @Test
  fun systemBackOnCreateItemDialogCreatesNothing() {
    val repository = WorkspaceFakeRepository()
    val createdIds = mutableListOf<String>()
    showScreen(repository, Role.GAME_MASTER, onFileCreated = { createdIds += it.id })
    openCreateItemDialog()
    composeTestRule.waitForIdle()

    Espresso.pressBack()

    assertCreateItemDialogClosedWithoutEffect(repository, createdIds)
  }

  // Verifies the share dialog lists the player's own files and folders, and hides items of others,
  // items already in the group and the group root.
  @Test
  fun shareItemDialogShowsEligiblePersonalFilesAndFolders() {
    val eligibleFile = JDRFile("eligible", "Notes", ownerId = USER)
    val eligibleFolder =
        eligibleFile.copy(
            id = "folder",
            name = "Folder",
            type = DocumentType.FOLDER,
        )
    val shared =
        eligibleFile.copy(
            id = "shared",
            name = "Shared",
            sharedGroupsIds = listOf(GROUP),
        )
    val foreign =
        eligibleFile.copy(
            id = "foreign",
            name = "Foreign",
            ownerId = OTHER,
        )
    val groupRoot =
        eligibleFile.copy(
            id = GROUP,
            name = "Group root",
            type = DocumentType.GROUP_ROOT,
        )

    showScreen(
        WorkspaceFakeRepository(listOf(eligibleFile, eligibleFolder, shared, foreign, groupRoot)),
        Role.PLAYER,
    )

    openActions()
    composeTestRule.onNodeWithTag(C.Tag.workspace_add_file, true).performClick()

    composeTestRule.onNodeWithTag(C.Tag.workspace_add_files_dialog, true).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.workspace_add_file, true).assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.workspace_add_files_list, true).assertIsDisplayed()

    composeTestRule.onNodeWithText("Notes").assertIsDisplayed()
    composeTestRule.onNodeWithText("Folder").assertIsDisplayed()

    // An item already in the group is listed in the workspace behind the dialog, not in it.
    listOf("Shared", "Foreign", "Group root").forEach { name ->
      composeTestRule
          .onAllNodes(
              hasText(name) and hasAnyAncestor(hasTestTag(C.Tag.workspace_add_files_dialog)),
              useUnmergedTree = true,
          )
          .assertCountEquals(0)
    }

    composeTestRule.onNodeWithTag(C.Tag.workspace_add_files_done, true).performClick()
    composeTestRule.onAllNodesWithTag(C.Tag.workspace_add_files_dialog, true).assertCountEquals(0)
  }

  // Verifies selecting a personal folder asks the repository to share it with its content.
  @Test
  fun selectingPersonalFolderSharesItWithItsContent() {
    val folder = JDRFile("personal-folder", "World", ownerId = USER, type = DocumentType.FOLDER)
    val child = JDRFile("map", "Map", ownerId = USER, personalParentId = folder.id)
    val repository = WorkspaceFakeRepository(initialFiles = listOf(folder, child))
    showScreen(repository, Role.PLAYER)

    openActions()
    composeTestRule.onNodeWithTag(C.Tag.workspace_add_file, true).performClick()
    composeTestRule.onNodeWithText("World").performClick()

    composeTestRule.waitUntil(5_000) { repository.lastAddRequest != null }
    assertEquals(
        AddRequest(folder.id, GROUP, GROUP, isHidden = false, includeContent = true),
        repository.lastAddRequest,
    )
    composeTestRule.waitUntil(5_000) {
      composeTestRule
          .onAllNodesWithTag(C.Tag.workspace_add_files_dialog, true)
          .fetchSemanticsNodes()
          .isEmpty()
    }
    composeTestRule.onNodeWithTag(C.Tag.workspaceItem(folder.id), true).assertIsDisplayed()
  }

  // Verifies selecting a personal file shares it and updates the visible workspace.
  @Test
  fun selectingPersonalFileAddsItToWorkspace() {
    val personal = JDRFile("personal", "Notes", ownerId = USER)
    val repository = WorkspaceFakeRepository(listOf(personal))
    showScreen(repository, Role.PLAYER)

    openActions()
    composeTestRule.onNodeWithTag(C.Tag.workspace_add_file, true).performClick()
    composeTestRule.onNodeWithTag(C.Tag.workspace_add_files_dialog, true).assertIsDisplayed()
    composeTestRule.onNodeWithText("Notes").performClick()

    composeTestRule.waitUntil(5_000) {
      GROUP in repository.files.getValue("personal").sharedGroupsIds
    }
    assertEquals(
        AddRequest("personal", GROUP, GROUP, isHidden = false, includeContent = false),
        repository.lastAddRequest,
    )
    composeTestRule.onNodeWithTag(C.Tag.workspaceItem("personal"), true).assertIsDisplayed()
  }

  // Verifies an add-file error does not hide the available file list.
  @Test
  fun addFilesDialogShowsErrorAndAvailableFilesTogether() {
    val personal = JDRFile("personal", "Notes", ownerId = USER)
    val repository =
        WorkspaceFakeRepository(
            initialFiles = listOf(personal),
            operationFailure = "Write denied",
        )
    showScreen(repository, Role.PLAYER)

    openActions()
    composeTestRule.onNodeWithTag(C.Tag.workspace_add_file, true).performClick()
    composeTestRule.onNodeWithTag(C.Tag.workspace_add_files_list, true).assertIsDisplayed()
    composeTestRule.onNodeWithText("Notes").performClick()

    composeTestRule.waitUntil(5_000) { repository.lastError == "Write denied" }
    composeTestRule.onNodeWithText("Unable to add this item to the group.").assertIsDisplayed()
    composeTestRule.onAllNodesWithText("Write denied").assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.workspace_add_files_list, true).assertIsDisplayed()
    composeTestRule.onNodeWithText("Notes").assertIsDisplayed()
  }

  // Verifies players see controls for their own files but not another player's files.
  @Test
  fun playerControlsRespectOwnership() {
    val own = file("own", "Own", DocumentType.TEXT, ownerId = USER)
    val foreign = file("foreign", "Foreign", DocumentType.TEXT, ownerId = OTHER)
    showScreen(WorkspaceFakeRepository(listOf(own, foreign)), Role.PLAYER)

    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit("own"), true).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.workspaceRemove("own"), true).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.workspaceVisibility("own"), true).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.workspaceEdit("foreign"), true).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.workspaceRemove("foreign"), true).assertCountEquals(0)
    composeTestRule
        .onAllNodesWithTag(C.Tag.workspaceVisibility("foreign"), true)
        .assertCountEquals(0)
  }

  // Folders use the shared folder card; the role and ownership only decide its actions.
  @Test
  fun playerSeesEveryActionOnlyOnTheirOwnFolderCard() {
    val own = file("own-folder", "Own", DocumentType.FOLDER, ownerId = USER)
    val foreign = file("foreign-folder", "Foreign", DocumentType.FOLDER, ownerId = OTHER)
    showScreen(WorkspaceFakeRepository(listOf(own, foreign)), Role.PLAYER)

    composeTestRule.assertSharedFolderCard(
        id = "own-folder",
        name = "Own",
        actions = FolderCardAction.entries.toSet(),
    )
    composeTestRule.assertSharedFolderCard(id = "foreign-folder", name = "Foreign")
  }

  @Test
  fun gameMasterCanRemoveAndHideButNotRenameAnotherMembersFolderCard() {
    val foreign = file("foreign-folder", "Foreign", DocumentType.FOLDER, ownerId = OTHER)
    showScreen(WorkspaceFakeRepository(listOf(foreign)), Role.GAME_MASTER)

    composeTestRule.assertSharedFolderCard(
        id = "foreign-folder",
        name = "Foreign",
        actions = setOf(FolderCardAction.REMOVE, FolderCardAction.VISIBILITY),
    )
  }

  // A folder is renamed through the same edit dialog as files, and its card shows the new name.
  @Test
  fun ownerRenamesFolderThroughTheSharedEditDialog() {
    val folder = file("maps", "Maps", DocumentType.FOLDER, ownerId = USER)
    val child = file("atlas", "Atlas", DocumentType.TEXT, parent = folder.id)
    val repository = WorkspaceFakeRepository(listOf(folder, child))
    showScreen(repository, Role.PLAYER)

    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit("maps"), true).performClick()
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_dialog, true).assertIsDisplayed()
    composeTestRule.onNodeWithText("Edit folder").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.workspace_edit_item_name_input, true)
        .assertTextContains("Maps")
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_name_input, true).performTextClearance()
    composeTestRule
        .onNodeWithTag(C.Tag.workspace_edit_item_name_input, true)
        .performTextInput("World maps")
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_save, true).performClick()

    composeTestRule.waitUntil(5_000) {
      composeTestRule
          .onAllNodesWithTag(C.Tag.workspace_edit_item_dialog, true)
          .fetchSemanticsNodes()
          .isEmpty()
    }
    composeTestRule
        .onNodeWithTag(C.Tag.workspaceItemTitle("maps"), true)
        .assertTextEquals("World maps")
    assertEquals(folder.copy(name = "World maps"), repository.files.getValue(folder.id))
    assertEquals(child, repository.files.getValue(child.id))
  }

  // The edit dialog cuts a typed name to the file name limit and counts its characters.
  @Test
  fun editDialogCutsALongNameToTheMaximumLength() {
    val folder = file("maps", "Maps", DocumentType.FOLDER, ownerId = USER)
    val repository = WorkspaceFakeRepository(listOf(folder))
    showScreen(repository, Role.PLAYER)

    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit("maps"), true).performClick()
    composeTestRule.onNodeWithTag(C.Tag.file_name_counter, true).assertTextEquals("4/50")
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_name_input, true).performTextClearance()
    composeTestRule
        .onNodeWithTag(C.Tag.workspace_edit_item_name_input, true)
        .performTextInput("a".repeat(JDRFile.MAX_NAME_LENGTH + 10))
    composeTestRule.onNodeWithTag(C.Tag.file_name_counter, true).assertTextEquals("50/50")
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_save, true).performClick()

    composeTestRule.waitUntil(5_000) {
      repository.files.getValue(folder.id).name == "a".repeat(JDRFile.MAX_NAME_LENGTH)
    }
  }

  // An emoji across the limit of a renamed item is dropped whole, not split in two.
  @Test
  fun editDialogDropsAnEmojiAcrossTheLimitWhole() {
    val folder = file("maps", "Maps", DocumentType.FOLDER, ownerId = USER)
    val repository = WorkspaceFakeRepository(listOf(folder))
    val start = "a".repeat(JDRFile.MAX_NAME_LENGTH - 1)
    showScreen(repository, Role.PLAYER)

    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit("maps"), true).performClick()
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_name_input, true).performTextClearance()
    composeTestRule
        .onNodeWithTag(C.Tag.workspace_edit_item_name_input, true)
        .performTextInput(start + "😀")
    composeTestRule.onNodeWithTag(C.Tag.file_name_counter, true).assertTextEquals("49/50")
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_save, true).performClick()

    composeTestRule.waitUntil(5_000) { repository.files.getValue(folder.id).name == start }
  }

  // Cancelling the edit dialog leaves the folder's name as it was.
  @Test
  fun cancellingFolderRenameKeepsItsName() {
    val folder = file("maps", "Maps", DocumentType.FOLDER, ownerId = USER)
    val repository = WorkspaceFakeRepository(listOf(folder))
    showScreen(repository, Role.PLAYER)

    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit("maps"), true).performClick()
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_name_input, true).performTextClearance()
    composeTestRule
        .onNodeWithTag(C.Tag.workspace_edit_item_name_input, true)
        .performTextInput("World maps")
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_cancel, true).performClick()

    composeTestRule.onAllNodesWithTag(C.Tag.workspace_edit_item_dialog, true).assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.workspaceItemTitle("maps"), true).assertTextEquals("Maps")
    assertEquals(folder, repository.files.getValue(folder.id))
  }

  // Even the Game Master only gets the rename action on the folders they own.
  @Test
  fun gameMasterSeesRenameActionOnlyOnOwnFolders() {
    val own = file("own-folder", "Own", DocumentType.FOLDER, ownerId = USER)
    val foreign = file("foreign-folder", "Foreign", DocumentType.FOLDER, ownerId = OTHER)
    showScreen(WorkspaceFakeRepository(listOf(own, foreign)), Role.GAME_MASTER)

    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit("own-folder"), true).assertIsDisplayed()
    composeTestRule
        .onAllNodesWithTag(C.Tag.workspaceEdit("foreign-folder"), true)
        .assertCountEquals(0)
  }

  // Verifies a player can rename, hide, and remove their own file using tagged controls.
  @Test
  fun playerCanManageOwnFileUsingTaggedActions() {
    val editable = file("own-edit", "Own", DocumentType.TEXT, ownerId = USER)
    val removable = file("own-remove", "Remove me", DocumentType.TEXT, ownerId = USER)
    val repository = WorkspaceFakeRepository(listOf(editable, removable))
    showScreen(repository, Role.PLAYER)

    // Rename own file.
    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit("own-edit"), true).performClick()

    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_dialog, true).assertIsDisplayed()

    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_name_input, true).performTextClearance()

    composeTestRule
        .onNodeWithTag(C.Tag.workspace_edit_item_name_input, true)
        .performTextInput("Updated own")

    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_save, true).performClick()

    composeTestRule.waitUntil(5_000) { repository.files.getValue("own-edit").name == "Updated own" }

    // Hide own file.
    composeTestRule.onNodeWithTag(C.Tag.workspaceVisibility("own-edit"), true).performClick()

    composeTestRule.waitUntil(5_000) {
      repository.files.getValue("own-edit").placements.getValue(GROUP).isHidden
    }

    // Remove own file from the group.
    composeTestRule.onNodeWithTag(C.Tag.workspaceRemove("own-remove"), true).performClick()

    composeTestRule.onNodeWithTag(C.Tag.workspace_remove_item_dialog, true).assertIsDisplayed()

    composeTestRule.onNodeWithTag(C.Tag.workspace_remove_item_confirm, true).performClick()

    composeTestRule.waitUntil(5_000) {
      GROUP !in repository.files.getValue("own-remove").sharedGroupsIds
    }

    composeTestRule.onAllNodesWithTag(C.Tag.workspaceItem("own-remove"), true).assertCountEquals(0)
  }

  // Verifies Game Masters can hide and remove another player's file.
  @Test
  fun gameMasterCanHideAndRemoveForeignFile() {
    val hidden = file("foreign-hidden", "Foreign", DocumentType.TEXT, ownerId = OTHER)
    val removable = file("foreign-remove", "Remove me", DocumentType.TEXT, ownerId = OTHER)
    val repository = WorkspaceFakeRepository(listOf(hidden, removable))
    showScreen(repository, Role.GAME_MASTER)

    composeTestRule.onNodeWithTag(C.Tag.workspaceVisibility("foreign-hidden"), true).performClick()
    composeTestRule
        .onAllNodesWithTag(C.Tag.workspaceEdit("foreign-hidden"), true)
        .assertCountEquals(0)
    composeTestRule.waitUntil(5_000) {
      repository.files.getValue("foreign-hidden").placements.getValue(GROUP).isHidden
    }

    composeTestRule.onNodeWithTag(C.Tag.workspaceRemove("foreign-remove"), true).performClick()
    composeTestRule.onNodeWithTag(C.Tag.workspace_remove_item_dialog, true).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.workspace_remove_item_confirm, true).performClick()
    composeTestRule.waitUntil(5_000) {
      GROUP !in repository.files.getValue("foreign-remove").sharedGroupsIds
    }
  }

  // Verifies that clicking another member's file as a player reports read-only permission.
  @Test
  fun playerClickingAnotherMembersFileReceivesReadOnlyPermission() {
    val foreignFile =
        file(
            "foreign",
            "Another player's notes",
            DocumentType.TEXT,
            ownerId = OTHER,
        )

    var clickedFile: JDRFile? = null
    var clickedCanEdit: Boolean? = null

    showScreen(
        repository = WorkspaceFakeRepository(listOf(foreignFile)),
        role = Role.PLAYER,
        onItemClicked = { file, canEdit ->
          clickedFile = file
          clickedCanEdit = canEdit
        },
    )

    composeTestRule
        .onNodeWithTag(C.Tag.workspaceItem("foreign"), true)
        .assertIsDisplayed()
        .performClick()

    assertEquals(foreignFile.id, clickedFile?.id)
    assertEquals(false, clickedCanEdit)
  }

  // Verifies edit validation, cancellation, and successful visible updates.
  @Test
  fun editDialogValidatesAndUpdatesFile() {
    val original = file("notes", "Notes", DocumentType.TEXT, ownerId = USER)
    val repository = WorkspaceFakeRepository(listOf(original))
    showScreen(repository, Role.PLAYER)

    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit("notes"), true).performClick()
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_name_input, true).performTextClearance()
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_save, true).performClick()
    composeTestRule.onNodeWithText("The item name cannot be blank.").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.workspace_edit_item_name_input, true)
        .performTextInput("Updated")
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_save, true).performClick()
    composeTestRule.waitUntil(5_000) { repository.files.getValue("notes").name == "Updated" }
    composeTestRule.onNodeWithText("Updated").assertIsDisplayed()
  }

  // Verifies a character is renamed from the name its card shows (the sheet's), not the file's.
  @Test
  fun editDialogOfCharacterIsPrefilledWithTheSheetName() {
    val character =
        file("hero", "New character", DocumentType.CHARACTER, ownerId = USER)
            .copy(content = """{"version":1,"type":"character","character":{"name":"Aria"}}""")
    showScreen(WorkspaceFakeRepository(listOf(character)), Role.PLAYER)
    composeTestRule.onNodeWithTag(C.Tag.workspaceItemTitle("hero"), true).assertTextEquals("Aria")

    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit("hero"), true).performClick()

    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_dialog, true).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.workspace_edit_item_name_input, true)
        .assertTextEquals("Aria")
  }

  // Verifies a character whose sheet cannot be read is edited from its file name.
  @Test
  fun editDialogOfAnUnreadableCharacterIsPrefilledWithTheFileName() {
    val character =
        file("hero", "Grog", DocumentType.CHARACTER, ownerId = USER).copy(content = "{broken")
    showScreen(WorkspaceFakeRepository(listOf(character)), Role.PLAYER)

    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit("hero"), true).performClick()

    composeTestRule
        .onNodeWithTag(C.Tag.workspace_edit_item_name_input, true)
        .assertTextEquals("Grog")
  }

  // Verifies the edit dialog and entered text survive saved-state restoration.
  @Test
  fun editDialogRestoresVisibilityAndText() {
    val original = file("notes", "Notes", DocumentType.TEXT, ownerId = USER)
    val viewModel =
        showScreen(
            WorkspaceFakeRepository(listOf(original)),
            Role.PLAYER,
            setContent = false,
        )
    val restorationTester = StateRestorationTester(composeTestRule)

    restorationTester.setContent {
      SampleAppTheme {
        GroupWorkspaceScreen(
            gwViewModel = viewModel,
            groupId = GROUP,
            groupName = "Ashen Realms",
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit("notes"), true).performClick()
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_name_input, true).performTextClearance()
    composeTestRule
        .onNodeWithTag(C.Tag.workspace_edit_item_name_input, true)
        .performTextInput("Restored name")

    restorationTester.emulateSavedInstanceStateRestore()

    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_dialog, true).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.workspace_edit_item_name_input, true)
        .assertTextEquals("Restored name")
  }

  // Verifies failed operations keep dialogs open and expose the repository error.
  @Test
  fun failedEditDisplaysErrorAndKeepsDialogOpen() {
    val original = file("notes", "Notes", DocumentType.TEXT, ownerId = USER)
    val repository = WorkspaceFakeRepository(listOf(original), operationFailure = "Write denied")
    showScreen(repository, Role.PLAYER)

    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit("notes"), true).performClick()
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_save, true).performClick()
    composeTestRule.waitUntil(5_000) { repository.lastError == "Write denied" }
    composeTestRule.onNodeWithText("Unable to save this item.").assertIsDisplayed()
    composeTestRule.onAllNodesWithText("Write denied").assertCountEquals(0)
    composeTestRule.onNodeWithText("Edit file").assertIsDisplayed()
  }

  // Verifies failed removals keep the dialog open, show the error, and retain the item.
  @Test
  fun failedRemoveDisplaysErrorAndKeepsItemInWorkspace() {
    val original = file("notes", "Notes", DocumentType.TEXT, ownerId = USER)
    val repository = WorkspaceFakeRepository(listOf(original), operationFailure = "Remove denied")
    showScreen(repository, Role.PLAYER)

    composeTestRule.onNodeWithTag(C.Tag.workspaceRemove("notes"), true).performClick()
    composeTestRule.onNodeWithTag(C.Tag.workspace_remove_item_confirm, true).performClick()
    composeTestRule.waitUntil(5_000) { repository.lastError == "Remove denied" }

    composeTestRule.onNodeWithText("Unable to remove this item from the group.").assertIsDisplayed()
    composeTestRule.onAllNodesWithText("Remove denied").assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.workspace_remove_item_dialog, true).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.workspaceItem("notes"), true).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(
            "Notes will be removed from this group. The underlying personal file remains owned by its owner."
        )
        .assertIsDisplayed()
  }

  // Verifies operation progress disables dialog controls until the repository completes.
  @Test
  fun operationProgressDisablesEditControls() {
    val original = file("notes", "Notes", DocumentType.TEXT, ownerId = USER)
    val gate = CompletableDeferred<Unit>()
    val repository = WorkspaceFakeRepository(listOf(original), operationGate = gate)
    val viewModel = showScreen(repository, Role.PLAYER)

    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit("notes"), true).performClick()
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_save, true).performClick()
    composeTestRule.waitUntil(5_000) { repository.operationStarted.get() }
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_save, true).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_cancel, true).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_progress, true).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.workspace_operation_progress, true).assertIsDisplayed()
    gate.complete(Unit)
    composeTestRule.waitUntil(5_000) {
      !repository.operationStarted.get() &&
          viewModel.uiState.value.loadState == LoadState.Success &&
          viewModel.uiState.value.items.any { it.id == original.id && it.name == original.name }
    }
    composeTestRule.onNodeWithText("Edit file").assertDoesNotExist()
    composeTestRule.onNodeWithText("Notes").assertIsDisplayed()
  }

  // Verifies visibility operations show progress feedback and disable the source action.
  @Test
  fun visibilityOperationShowsProgressAndDisablesVisibilityAction() {
    val original = file("notes", "Notes", DocumentType.TEXT, ownerId = USER)
    val gate = CompletableDeferred<Unit>()
    val repository = WorkspaceFakeRepository(listOf(original), operationGate = gate)
    showScreen(repository, Role.PLAYER)

    composeTestRule.onNodeWithTag(C.Tag.workspaceVisibility("notes"), true).performClick()
    composeTestRule.waitUntil(5_000) { repository.operationStarted.get() }

    composeTestRule.onNodeWithTag(C.Tag.workspaceVisibility("notes"), true).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.workspace_operation_progress, true).assertIsDisplayed()

    gate.complete(Unit)
    composeTestRule.waitUntil(5_000) {
      repository.files.getValue("notes").placements.getValue(GROUP).isHidden
    }
    composeTestRule.onAllNodesWithTag(C.Tag.workspace_operation_progress, true).assertCountEquals(0)
  }

  // Verifies visibility failures are shown outside dialogs without changing the item.
  @Test
  fun visibilityFailureShowsErrorToUser() {
    val original = file("notes", "Notes", DocumentType.TEXT, ownerId = USER)
    val repository =
        WorkspaceFakeRepository(listOf(original), operationFailure = "Visibility denied")
    showScreen(repository, Role.PLAYER)

    composeTestRule.onNodeWithTag(C.Tag.workspaceVisibility("notes"), true).performClick()
    composeTestRule.waitUntil(5_000) { repository.lastError == "Visibility denied" }

    composeTestRule.onNodeWithText("Unable to change this item's visibility.").assertIsDisplayed()
    composeTestRule.onAllNodesWithText("Visibility denied").assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.workspaceItem("notes"), true).assertIsDisplayed()
  }

  // Verifies closing a failed dialog clears its error state.
  @Test
  fun closingFailedRemoveDialogClearsError() {
    val original = file("notes", "Notes", DocumentType.TEXT, ownerId = USER)
    val repository = WorkspaceFakeRepository(listOf(original), operationFailure = "Remove denied")
    val viewModel = showScreen(repository, Role.PLAYER)

    composeTestRule.onNodeWithTag(C.Tag.workspaceRemove("notes"), true).performClick()
    composeTestRule.onNodeWithTag(C.Tag.workspace_remove_item_confirm, true).performClick()
    composeTestRule.waitUntil(5_000) { repository.lastError == "Remove denied" }
    composeTestRule.onNodeWithText("Unable to remove this item from the group.").assertIsDisplayed()
    composeTestRule.onAllNodesWithText("Remove denied").assertCountEquals(0)

    composeTestRule.onNodeWithTag(C.Tag.workspace_remove_item_cancel, true).performClick()
    composeTestRule.waitUntil(5_000) { viewModel.uiState.value.errorMessage == null }
  }

  @Test
  fun characterCardNeverShowsItsRawJson() {
    val json = """{"version":1,"type":"character","character":{"name":"Hero"}}"""
    composeTestRule.setContent {
      WorkspaceCard(
          file = JDRFile(id = "hero", name = "Hero", type = DocumentType.CHARACTER, content = json),
          canEdit = false,
          canRemove = false,
          isHidden = false,
          operationInProgress = false,
          onOpen = {},
          onEdit = {},
          onRemove = {},
          onToggleVisibility = {},
      )
    }

    composeTestRule.onNodeWithText("Hero").assertIsDisplayed()
    composeTestRule.onNodeWithText("\"version\"", substring = true).assertDoesNotExist()
    composeTestRule.onNodeWithText("{", substring = true).assertDoesNotExist()
  }

  private fun openActions() {
    composeTestRule.onNodeWithTag(C.Tag.workspace_actions_fab, true).performClick()
  }

  private fun openCreateItemDialog() {
    openActions()
    composeTestRule.onNodeWithTag(C.Tag.workspace_create_item, true).performClick()
  }

  private fun openNewFolderDialog() {
    openCreateItemDialog()
    composeTestRule.onNodeWithTag(C.Tag.workspace_create_item_folder, true).performClick()
  }

  private fun typeFolderName(name: String) {
    composeTestRule
        .onNodeWithTag(C.Tag.workspace_create_folder_name_input, true)
        .performTextInput(name)
  }

  private fun confirmNewFolderAndWaitForError(error: String) {
    composeTestRule.onNodeWithTag(C.Tag.workspace_create_folder_confirm, true).performClick()
    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithText(error).fetchSemanticsNodes().isNotEmpty()
    }
  }

  /** The dialog is closed and its [error] is not shown again in the screen's snackbar. */
  private fun assertNewFolderDialogClosedWithoutError(error: String) {
    composeTestRule.onNodeWithTag(C.Tag.workspace_create_folder_dialog, true).assertDoesNotExist()
    composeTestRule.onNodeWithText(error).assertDoesNotExist()
  }

  private fun assertCreationOptionsAvailable() {
    composeTestRule
        .onNodeWithTag(C.Tag.workspace_create_item_folder, true)
        .assertIsDisplayed()
        .assertIsEnabled()
    composeTestRule
        .onNodeWithTag(C.Tag.workspace_create_item_character, true)
        .assertIsDisplayed()
        .assertIsEnabled()
    composeTestRule
        .onNodeWithTag(C.Tag.workspace_create_item_text, true)
        .assertIsDisplayed()
        .assertIsEnabled()
  }

  private fun assertCreateItemDialogClosedWithoutEffect(
      repository: WorkspaceFakeRepository,
      createdIds: List<String>,
  ) {
    composeTestRule.onAllNodesWithTag(C.Tag.workspace_create_item_dialog, true).assertCountEquals(0)
    composeTestRule
        .onAllNodesWithTag(C.Tag.workspace_create_folder_dialog, true)
        .assertCountEquals(0)
    assertEquals(emptyList<String>(), createdIds)
    assertEquals(emptyMap<String, JDRFile>(), repository.files)
    // The create/add option is still available after returning to the screen
    composeTestRule
        .onNodeWithTag(C.Tag.workspace_actions_fab, true)
        .assertIsDisplayed()
        .assertIsEnabled()
  }

  private fun showScreen(
      repository: WorkspaceFakeRepository,
      role: Role,
      onBack: () -> Unit = {},
      onTabSelected: (String) -> Unit = {},
      onItemClicked: ((JDRFile, Boolean) -> Unit)? = null,
      onFileCreated: (JDRFile) -> Unit = {},
      setContent: Boolean = true,
      authRepository: FakeAuthRepository = FakeAuthRepository(),
      isOnline: MutableState<Boolean> = mutableStateOf(true),
  ): GroupWorkspaceViewModel {
    viewModelStore?.clear()
    val onlineState = isOnline
    val group =
        CampaignGroup(
            id = GROUP,
            name = "Ashen Realms",
            gameMasterId = if (role == Role.GAME_MASTER) USER else OTHER,
            participantIds = if (role == Role.PLAYER) listOf(USER) else listOf(OTHER),
        )
    val viewModel =
        GroupWorkspaceViewModel(
            GROUP,
            FakeGroupRepository(group),
            repository,
            authRepository,
            // The ViewModel follows the same connection as the banner.
            object : ConnectivityRepository {
              override val isOnline = snapshotFlow { onlineState.value }
            },
            ImageRepositoryProvider.repository,
        )
    viewModelStore = ViewModelStore().also { it.put("workspace", viewModel) }
    if (setContent) {
      composeTestRule.setContent {
        SampleAppTheme {
          CompositionLocalProvider(LocalIsOnline provides isOnline.value) {
            GroupWorkspaceScreen(
                gwViewModel = viewModel,
                groupId = GROUP,
                groupName = "Ashen Realms",
                onBack = onBack,
                onTabSelected = onTabSelected,
                onItemClicked = onItemClicked,
                onFileCreated = onFileCreated,
            )
          }
        }
      }
    }
    return viewModel
  }

  private fun file(
      id: String,
      name: String,
      type: DocumentType,
      parent: String = GROUP,
      ownerId: String = OTHER,
  ) =
      JDRFile(
          id = id,
          name = name,
          ownerId = ownerId,
          type = type,
          // A TEXT file is a lore sheet: it holds a readable one, so it can be renamed.
          content = if (type == DocumentType.TEXT) """{"version":1,"type":"lore"}""" else "",
          sharedGroupsIds = listOf(GROUP),
          placements = mapOf(GROUP to Placement(parent, false)),
      )

  private enum class Role {
    GAME_MASTER,
    PLAYER,
  }

  private data class AddRequest(
      val itemId: String,
      val groupId: String,
      val folderId: String,
      val isHidden: Boolean,
      val includeContent: Boolean,
  )

  private class WorkspaceFakeRepository(
      initialFiles: List<JDRFile> = emptyList(),
      private val rootGate: CompletableDeferred<Unit>? = null,
      private val rootFailure: String? = null,
      private val operationFailure: String? = null,
      private val operationGate: CompletableDeferred<Unit>? = null,
  ) : WorkspaceRepository {
    private val state =
        MutableStateFlow(
            initialFiles
                .map {
                  if (GROUP in it.sharedGroupsIds && GROUP !in it.placements) {
                    it.copy(placements = mapOf(GROUP to Placement(GROUP, false)))
                  } else it
                }
                .associateBy(JDRFile::id),
        )
    val files: Map<String, JDRFile>
      get() = state.value

    val operationStarted = AtomicBoolean(false)
    var lastError: String? = null
      private set

    @Volatile
    var lastAddRequest: AddRequest? = null
      private set

    private var nextId = 0

    private suspend fun operation() {
      operationStarted.set(true)
      operationGate?.await()
      operationFailure?.let {
        lastError = it
        operationStarted.set(false)
        throw IllegalStateException(it)
      }
    }

    override fun getNewUid() = "created-${++nextId}"

    override suspend fun createFile(file: JDRFile, waitForServer: Boolean): Result<Unit> =
        runOperation {
          state.value += file.id to file
        }

    override suspend fun updateFile(edit: FileEdit, waitForServer: Boolean): Result<Unit> =
        runOperation {
          val file = state.value.getValue(edit.id)
          state.value += edit.id to file.copy(name = edit.name, content = edit.content)
        }

    override suspend fun deleteFile(fileId: String): Result<List<JDRFile>> = runOperation {
      state.value -= fileId
    }
        .map { emptyList() }

    override suspend fun getFile(fileId: String) = Result.success(state.value[fileId])

    override suspend fun removeItemFromGroup(
        itemId: String,
        groupId: String,
    ) = runOperation {
      val item = state.value.getValue(itemId)
      state.value +=
          itemId to
              item.copy(
                  sharedGroupsIds = item.sharedGroupsIds - groupId,
                  placements = item.placements - groupId,
              )
    }

    override suspend fun addItemToGroup(
        itemId: String,
        groupId: String,
        folderId: String,
        isHidden: Boolean,
        includeContent: Boolean,
    ) = runOperation {
      // Records the request: the recursive sharing itself is the repository's job and is tested
      // against the Firestore emulator in WorkspaceRepositoryFirestoreTest.
      lastAddRequest = AddRequest(itemId, groupId, folderId, isHidden, includeContent)
      val item = state.value.getValue(itemId)
      state.value +=
          itemId to
              item.copy(
                  sharedGroupsIds = item.sharedGroupsIds + groupId,
                  placements = item.placements + (groupId to Placement(folderId, isHidden)),
              )
    }

    override suspend fun hasPendingWrites(): Boolean = false

    override suspend fun setItemHidden(itemId: String, groupId: String, isHidden: Boolean) =
        runOperation {
          val item = state.value.getValue(itemId)
          val placement = item.placements.getValue(groupId)
          state.value +=
              itemId to
                  item.copy(
                      placements =
                          item.placements + (groupId to placement.copy(isHidden = isHidden))
                  )
        }

    override fun getFileFlow(fileId: String): Flow<JDRFile?> = state.map { it[fileId] }

    override fun getPersonalFolderFiles(folderId: String, ownerId: String): Flow<List<JDRFile>> =
        state.map { files ->
          files.values.filter { it.ownerId == ownerId && it.personalParentId == folderId }
        }

    override fun getGroupFolderFiles(folderId: String, groupId: String): Flow<List<JDRFile>> =
        state
            .map { files ->
              files.values.filter {
                groupId in it.sharedGroupsIds && it.placements[groupId]?.folderId == folderId
              }
            }
            .onStart {
              if (folderId == GROUP) {
                rootGate?.await()
                rootFailure?.let { throw IllegalStateException(it) }
              }
            }

    private suspend fun runOperation(block: () -> Unit): Result<Unit> =
        try {
          operation()
          block()
          operationStarted.set(false)
          Result.success(Unit)
        } catch (error: Exception) {
          operationStarted.set(false)
          Result.failure(error)
        }
  }

  private class FakeAuthRepository(
      initialUser: AuthUser? = AuthUser(USER, "user@example.com", "User"),
  ) : AuthRepository {
    private val mutableAuthState = MutableStateFlow(initialUser)
    override val authState = mutableAuthState.asStateFlow()

    fun setUser(user: AuthUser?) {
      mutableAuthState.value = user
    }

    override suspend fun signUpWithEmail(email: String, password: String, username: String) =
        AuthResult.Failure(AuthError.UNKNOWN)

    override suspend fun signInWithEmail(email: String, password: String) =
        AuthResult.Failure(AuthError.UNKNOWN)

    override suspend fun signInWithGoogle(idToken: String) = AuthResult.Failure(AuthError.UNKNOWN)

    override suspend fun signOut() = AuthResult.Failure(AuthError.UNKNOWN)
  }

  private class FakeGroupRepository(private val group: CampaignGroup) : GroupRepository {
    override fun getNewGroupId() = "new-group"

    override suspend fun createGroup(group: CampaignGroup) = Result.success(Unit)

    override suspend fun updateGroup(group: CampaignGroup) = Result.success(Unit)

    override suspend fun deleteGroup(groupId: String) = Result.success(Unit)

    override suspend fun getGroup(groupId: String) = Result.success(group)

    override suspend fun addUserToGroup(groupId: String, userId: String) = Result.success(Unit)

    override suspend fun removeUserFromGroup(groupId: String, userId: String) = Result.success(Unit)

    override fun getGroupFlow(groupId: String): Flow<CampaignGroup?> = MutableStateFlow(group)

    override fun getUserGroups(userId: String): Flow<List<CampaignGroup>> =
        MutableStateFlow(listOf(group))

    override suspend fun createInvitation(groupId: String, gameMasterId: String): Result<String> =
        Result.success("INVITE")

    override suspend fun regenerateInvitation(
        groupId: String,
        gameMasterId: String,
    ): Result<String> = Result.success("NEWINV")

    override suspend fun setCoverImage(groupId: String, fileId: String): Result<Unit> =
        error("Not used")

    override suspend fun joinGroupFromMap(groupId: String, userId: String): Result<Unit> =
        error("Not used")

    override suspend fun joinGroupWithCode(code: String, userId: String): Result<CampaignGroup> =
        Result.success(group)
  }

  private companion object {
    const val GROUP = "instrumented-group"
    const val USER = "current-user"
    const val OTHER = "other-user"
  }
}
