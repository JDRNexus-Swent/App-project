// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.personalSpace

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthResult
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.group.GroupRepositoryProvider
import com.github.se.jdrnexus.model.image.ImageRepositoryProvider
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.FileEdit
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.PERSONAL_ROOT_ID
import com.github.se.jdrnexus.model.workspace.WorkspaceError
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.FolderItem
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.AlwaysOnline
import com.github.se.jdrnexus.utils.FolderCardAction
import com.github.se.jdrnexus.utils.assertSharedFolderCard
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(InternalComposeTracingApi::class)
@RunWith(AndroidJUnit4::class)
class PersonalSpaceScreenTests {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  /**
   * The Compose compiler wraps every composable in `if (isTraceInProgress()) trace...` checks. This
   * no-op tracer answers alternately true and false, so both sides of those checks run during the
   * tests below; nothing is recorded.
   */
  private object AlternatingNoOpTracer : CompositionTracer {
    private var calls = 0

    override fun isTraceInProgress(): Boolean = calls++ % 2 == 0

    override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {}

    override fun traceEventEnd() {}
  }

  private object DisabledTracer : CompositionTracer {
    override fun isTraceInProgress(): Boolean = false

    override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {}

    override fun traceEventEnd() {}
  }

  @Before
  fun enableCompositionTracing() {
    Composer.setTracer(AlternatingNoOpTracer)
  }

  @After
  fun disableCompositionTracing() {
    Composer.setTracer(DisabledTracer)
  }

  private val files =
      listOf(
          JDRFile(
              id = "ashen-realms",
              name = "The Ashen Realms",
              type = DocumentType.FOLDER,
              content = "8 files · World lore & maps",
          ),
          JDRFile(
              id = "elara-moonwhisper",
              name = "Elara Moonwhisper",
              type = DocumentType.CHARACTER,
              content =
                  """{"version":1,"type":"character","character":{"name":"Elara Moonwhisper"}}""",
          ),
          JDRFile(
              id = "sunken-citadel",
              name = "The Sunken Citadel",
              type = DocumentType.TEXT,
              content = "Lore of a forgotten kingdom",
          ),
          JDRFile(
              id = "silver-covenant",
              name = "The Silver Covenant",
              type = DocumentType.FOLDER,
              content = "4 files · Allies & adversaries",
          ),
      )

  private fun viewModel(items: List<JDRFile> = files) =
      PersonalSpaceViewModel(
          FakeWorkspaceRepository(flowOf(items)),
          FakeAuthRepository(),
          AlwaysOnline,
          GroupRepositoryProvider.repository,
          ImageRepositoryProvider.repository,
      )

  private fun setScreen(
      viewModel: PersonalSpaceViewModel = viewModel(),
      onBackButton: () -> Unit = {},
      onDocumentClicked: (JDRFile) -> Unit = {},
      onCreateFile: (JDRFile) -> Unit = {},
      onTabSelected: (String) -> Unit = {},
  ) {
    composeTestRule.setContent {
      SampleAppTheme {
        PersonalSpaceScreen(
            onBackButton = onBackButton,
            personalSpaceViewModel = viewModel,
            onDocumentClicked = onDocumentClicked,
            onCreateFile = onCreateFile,
            onTabSelected = onTabSelected,
        )
      }
    }
  }

  /**
   * Scrolls the item list until the item matching [matcher] is on screen. The list is lazy: on a
   * short screen (the CI emulator is 320x640 dp) the last items are not composed until scrolled to,
   * so a test must not assume every item fits.
   */
  private fun scrollToItem(matcher: SemanticsMatcher) {
    composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(matcher)
  }

  /** Sends the system back button [times] times in a row, with no recomposition in between. */
  private fun pressSystemBack(times: Int = 1) {
    composeTestRule.runOnIdle {
      repeat(times) { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
    }
  }

  /** Forces the system theme seen by [content], whatever mode the device is in. */
  @Composable
  private fun WithNightMode(night: Boolean, content: @Composable () -> Unit) {
    val configuration =
        Configuration(LocalConfiguration.current).apply {
          uiMode =
              (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                  if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        }
    CompositionLocalProvider(LocalConfiguration provides configuration, content = content)
  }

  @Test
  fun addButtonOpensViewModelAddMenu() {
    val viewModel = viewModel()
    assertFalse(viewModel.uiState.value.isAddMenuExpanded)
    setScreen(viewModel)

    composeTestRule.onNodeWithContentDescription("Add item").assertHasClickAction().performClick()

    composeTestRule.onNodeWithText("New folder").assertIsDisplayed()
    composeTestRule.onNodeWithText("New character sheet").assertIsDisplayed()
    composeTestRule.onNodeWithText("New lore sheet").assertIsDisplayed()
    assertTrue(viewModel.uiState.value.isAddMenuExpanded)
  }

  @Test
  fun newFileClosesMenuAndNavigatesToCreatedFile() {
    val viewModel = viewModel()
    var createdFile: JDRFile? = null
    setScreen(viewModel, onCreateFile = { createdFile = it })

    composeTestRule.onNodeWithContentDescription("Add item").performClick()
    composeTestRule.onNodeWithText("New character sheet").performClick()
    composeTestRule.waitForIdle()

    assertEquals("new-folder-id", createdFile?.id)
    // The name comes from strings.xml.
    assertEquals("New character", createdFile?.name)
    assertFalse(viewModel.uiState.value.isAddMenuExpanded)
  }

  @Test
  fun newFolderDialogShowsValidationAndCreatesFolder() {
    val viewModel = viewModel()
    setScreen(viewModel)

    composeTestRule.onNodeWithContentDescription("Add item").performClick()
    composeTestRule.onNodeWithText("New folder").performClick()
    composeTestRule.waitForIdle()

    assertTrue(viewModel.uiState.value.isNewFolderDialogOpen)
    composeTestRule.onNodeWithText("Folder name").assertIsDisplayed()
    composeTestRule.onNodeWithText("Create").assertIsDisplayed()
    composeTestRule.onNodeWithText("Cancel").assertIsDisplayed()

    composeTestRule.onNodeWithText("Create").performClick()
    composeTestRule.waitForIdle()

    assertEquals(WorkspaceError.FOLDER_NAME_REQUIRED, viewModel.uiState.value.newFolderError)
    composeTestRule.onNodeWithText("Folder name cannot be empty.").assertIsDisplayed()

    composeTestRule.onNode(hasSetTextAction()).performTextInput("New campaign")
    composeTestRule.waitForIdle()

    assertEquals("New campaign", viewModel.uiState.value.newFolderName)
    // The error Text is removed from the composition once cleared, so it no longer exists.
    composeTestRule.onNodeWithText("Folder name cannot be empty.").assertDoesNotExist()

    composeTestRule.onNodeWithText("Create").performClick()
    composeTestRule.waitForIdle()

    assertFalse(viewModel.uiState.value.isNewFolderDialogOpen)
    composeTestRule.onNodeWithText("Folder name").assertDoesNotExist()
  }

  @Test
  fun newFolderFieldCountsTheCharactersOfTheName() {
    setScreen(viewModel())

    composeTestRule.onNodeWithContentDescription("Add item").performClick()
    composeTestRule.onNodeWithText("New folder").performClick()
    composeTestRule.onNode(hasSetTextAction()).performTextInput("Maps")

    composeTestRule
        .onNodeWithTag(C.Tag.file_name_counter, useUnmergedTree = true)
        .assertTextEquals("4/50")
  }

  @Test
  fun cancelingNewFolderDialogClosesAndClearsIt() {
    val viewModel = viewModel()
    setScreen(viewModel)

    composeTestRule.onNodeWithContentDescription("Add item").performClick()
    composeTestRule.onNodeWithText("New folder").performClick()

    composeTestRule.onNode(hasSetTextAction()).performTextInput("Draft")
    composeTestRule.waitForIdle()
    assertEquals("Draft", viewModel.uiState.value.newFolderName)

    composeTestRule.onNodeWithText("Cancel").performClick()
    composeTestRule.waitForIdle()

    assertFalse(viewModel.uiState.value.isNewFolderDialogOpen)
    assertEquals("", viewModel.uiState.value.newFolderName)
    // The dialog leaves the composition when closed, so its field no longer exists.
    composeTestRule.onNodeWithText("Folder name").assertDoesNotExist()
  }

  @Test
  fun backButtonInvokesCallbackAtRoot() {
    var backButtonClicked = false
    setScreen(onBackButton = { backButtonClicked = true })

    composeTestRule.onNodeWithContentDescription("Back").performClick()

    assertTrue(backButtonClicked)
  }

  @Test
  fun backButtonInsideFolderGoesUpInsteadOfLeaving() {
    val viewModel = viewModel()
    var backButtonClicked = false
    setScreen(viewModel, onBackButton = { backButtonClicked = true })

    composeTestRule.onNodeWithText("The Ashen Realms").performClick()
    composeTestRule.onNodeWithText("This folder is empty.").assertIsDisplayed()

    composeTestRule.onNodeWithContentDescription("Back").performClick()
    composeTestRule.waitForIdle()

    assertFalse(backButtonClicked)
    assertEquals("", viewModel.uiState.value.currentFolderId)
    composeTestRule.onNodeWithText("The Ashen Realms").assertIsDisplayed()
  }

  @Test
  fun systemBackAtRootInvokesCallback() {
    var backButtonClicked = false
    setScreen(onBackButton = { backButtonClicked = true })

    pressSystemBack()

    assertTrue(backButtonClicked)
  }

  @Test
  fun systemBackInsideFolderGoesUpInsteadOfLeaving() {
    val viewModel = viewModel()
    var backButtonClicked = false
    setScreen(viewModel, onBackButton = { backButtonClicked = true })

    composeTestRule.onNodeWithText("The Ashen Realms").performClick()
    composeTestRule.onNodeWithText("This folder is empty.").assertIsDisplayed()

    pressSystemBack()
    composeTestRule.waitForIdle()

    assertFalse(backButtonClicked)
    assertEquals("", viewModel.uiState.value.currentFolderId)
    composeTestRule.onNodeWithText("The Ashen Realms").assertIsDisplayed()
  }

  @Test
  fun systemBackInNestedFolderGoesUpOneLevelAtATime() {
    val viewModel = viewModel()
    var backButtonClicked = false
    setScreen(viewModel, onBackButton = { backButtonClicked = true })

    composeTestRule.runOnIdle {
      viewModel.onItemClicked(files[0]) {}
      viewModel.onItemClicked(files[3]) {}
    }
    composeTestRule.waitForIdle()
    assertEquals("silver-covenant", viewModel.uiState.value.currentFolderId)

    pressSystemBack()
    assertEquals("ashen-realms", viewModel.uiState.value.currentFolderId)
    assertFalse(backButtonClicked)

    pressSystemBack()
    assertEquals("", viewModel.uiState.value.currentFolderId)
    assertFalse(backButtonClicked)

    pressSystemBack()
    assertTrue(backButtonClicked)
  }

  @Test
  fun fastRepeatedSystemBackNeverSkipsALevel() {
    val viewModel = viewModel()
    var backCount = 0
    setScreen(viewModel, onBackButton = { backCount++ })

    composeTestRule.runOnIdle {
      viewModel.onItemClicked(files[0]) {}
      viewModel.onItemClicked(files[3]) {}
    }
    composeTestRule.waitForIdle()

    // Three backs in the same frame, with no recomposition in between:
    // two levels up, then leave the screen exactly once.
    pressSystemBack(times = 3)

    assertEquals("", viewModel.uiState.value.currentFolderId)
    assertEquals(1, backCount)
  }

  @Test
  fun insideFolderHeaderAndHeadingShowFolderNameAndPath() {
    setScreen()

    composeTestRule.onNodeWithText("The Ashen Realms").performClick()
    composeTestRule.waitForIdle()

    // Top bar title + heading both show the folder name.
    composeTestRule.onAllNodesWithText("The Ashen Realms").assertCountEquals(2)
    // The path above the heading is only "My Space" for a folder at the root.
    composeTestRule.onNodeWithText("My Space").assertIsDisplayed()
    composeTestRule.onNodeWithText("Personal Space").assertDoesNotExist()

    composeTestRule.onNodeWithContentDescription("Back").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Personal Space").assertIsDisplayed()
    composeTestRule.onNodeWithText("My Space").assertIsDisplayed()
  }

  @Test
  fun viewModelFilesShowTheirVisibleLabelsAndIcons() {
    setScreen()

    composeTestRule.onNodeWithText("4 items").assertIsDisplayed()

    // Both folders show the folder card, with its FOLDER label.
    scrollToItem(hasTestTag(C.Tag.workspaceItem("ashen-realms")))
    composeTestRule.onNodeWithText("The Ashen Realms").assertIsDisplayed()
    composeTestRule.assertSharedFolderCard(
        id = "ashen-realms",
        name = "The Ashen Realms",
        description = "8 files · World lore & maps",
        actions = setOf(FolderCardAction.EDIT, FolderCardAction.REMOVE),
    )
    scrollToItem(hasTestTag(C.Tag.workspaceItem("silver-covenant")))
    composeTestRule.assertSharedFolderCard(
        id = "silver-covenant",
        name = "The Silver Covenant",
        description = "4 files · Allies & adversaries",
        actions = setOf(FolderCardAction.EDIT, FolderCardAction.REMOVE),
    )

    scrollToItem(hasText("Elara Moonwhisper"))
    composeTestRule.onNodeWithText("Elara Moonwhisper").assertIsDisplayed()
    composeTestRule.onNodeWithText("CHARACTER").assertIsDisplayed()

    scrollToItem(hasText("The Sunken Citadel"))
    composeTestRule.onNodeWithText("The Sunken Citadel").assertIsDisplayed()
    composeTestRule.onNodeWithText("TEXT").assertIsDisplayed()
  }

  @Test
  fun characterRowShowsItsTypeAndNeverItsRawJson() {
    val json = """{"version":1,"type":"character","character":{"name":"Hero"}}"""
    val character =
        JDRFile(id = "hero", name = "Hero", type = DocumentType.CHARACTER, content = json)
    setScreen(viewModel(listOf(character)))

    composeTestRule.onNodeWithText("Hero").assertIsDisplayed()
    composeTestRule.onNodeWithText("CHARACTER").assertIsDisplayed()
    composeTestRule.onNodeWithText("\"version\"", substring = true).assertDoesNotExist()
    composeTestRule.onNodeWithText("{", substring = true).assertDoesNotExist()
  }

  @Test
  fun bothThemesShowTheFiles() {
    val viewModel = viewModel()
    var night by mutableStateOf(true)
    composeTestRule.setContent {
      WithNightMode(night) {
        SampleAppTheme {
          PersonalSpaceScreen(
              onBackButton = {},
              personalSpaceViewModel = viewModel,
              onDocumentClicked = {},
              onCreateFile = {},
              onTabSelected = {},
          )
        }
      }
    }

    composeTestRule.onNodeWithText("The Ashen Realms").assertIsDisplayed()

    night = false
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Personal Space").assertIsDisplayed()
    composeTestRule.onNodeWithText("The Ashen Realms").assertIsDisplayed()
  }

  @Test
  fun headerAndHeadingDoNotChangeWhileTypingFolderName() {
    val viewModel = viewModel()
    setScreen(viewModel)

    composeTestRule.onNodeWithContentDescription("Add item").performClick()
    composeTestRule.onNodeWithText("New folder").performClick()
    composeTestRule.onNode(hasSetTextAction()).performTextInput("Campaign")
    composeTestRule.waitForIdle()

    assertEquals("Campaign", viewModel.uiState.value.newFolderName)
    composeTestRule.onNodeWithText("Personal Space").assertIsDisplayed()
    composeTestRule.onNodeWithText("My Space").assertIsDisplayed()
    // The typed text only lives in the dialog field.
    composeTestRule.onAllNodesWithText("Campaign").assertCountEquals(1)
  }

  @Test
  fun emptyPersonalSpaceShowsEmptyStateWithoutItems() {
    setScreen(viewModel(emptyList()))

    composeTestRule.onNodeWithText("Your personal space is empty.").assertIsDisplayed()
    composeTestRule.onNodeWithText("The Ashen Realms").assertIsNotDisplayed()
    composeTestRule.onNodeWithText("Elara Moonwhisper").assertIsNotDisplayed()
    composeTestRule.onNodeWithText("The Sunken Citadel").assertIsNotDisplayed()
    composeTestRule.onNodeWithText("The Silver Covenant").assertIsNotDisplayed()
  }

  @Test
  fun signedOutStateShowsSignInMessageAndHidesAddAction() {
    val viewModel =
        PersonalSpaceViewModel(
            FakeWorkspaceRepository(flowOf(files)),
            FakeAuthRepository(initialUser = null),
            AlwaysOnline,
            GroupRepositoryProvider.repository,
            ImageRepositoryProvider.repository,
        )
    setScreen(viewModel)

    composeTestRule.onNodeWithText("Sign in to view your files.").assertIsDisplayed()
    composeTestRule.onNodeWithText("0 items").assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription("Add item").assertDoesNotExist()
    composeTestRule.onNodeWithText("The Ashen Realms").assertDoesNotExist()
  }

  @Test
  fun loadingStateShowsProgressIndicator() {
    val repository = FakeWorkspaceRepository(flow { awaitCancellation() })
    setScreen(
        PersonalSpaceViewModel(
            repository,
            FakeAuthRepository(),
            AlwaysOnline,
            GroupRepositoryProvider.repository,
            ImageRepositoryProvider.repository,
        )
    )

    composeTestRule
        .onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))
        .assertExists()
    composeTestRule.onNodeWithText("Your personal space is empty.").assertDoesNotExist()
  }

  @Test
  fun errorStateShowsMessageAndRetryFetchesAgain() {
    val repository = FakeWorkspaceRepository(flow { throw IllegalStateException("Network down") })
    setScreen(
        PersonalSpaceViewModel(
            repository,
            FakeAuthRepository(),
            AlwaysOnline,
            GroupRepositoryProvider.repository,
            ImageRepositoryProvider.repository,
        )
    )

    composeTestRule.onNodeWithText("Unable to load items.").assertIsDisplayed()
    composeTestRule.onAllNodesWithText("Network down").assertCountEquals(0)
    assertEquals(1, repository.rootFetchCount)

    composeTestRule.onNodeWithText("Retry").performClick()
    composeTestRule.waitForIdle()

    assertEquals(2, repository.rootFetchCount)
    composeTestRule.onNodeWithText("Unable to load items.").assertIsDisplayed()
    composeTestRule.onAllNodesWithText("Network down").assertCountEquals(0)
  }

  @Test
  fun screenKeepsContentWhenParentRecomposes() {
    val viewModel = viewModel()
    var parentTick by mutableIntStateOf(0)
    var onBack by mutableStateOf({})
    composeTestRule.setContent {
      parentTick.let {
        PersonalSpaceScreen(
            onBackButton = onBack,
            personalSpaceViewModel = viewModel,
            onDocumentClicked = {},
            onCreateFile = {},
            onTabSelected = {},
        )
      }
    }

    // Recompose the parent with unchanged arguments, then with a changed one.
    parentTick++
    composeTestRule.waitForIdle()
    var backButtonClicked = false
    onBack = { backButtonClicked = true }
    composeTestRule.waitForIdle()
    // Toggle the screen's own state so its children recompose too.
    composeTestRule.runOnIdle { viewModel.onAddClicked() }
    composeTestRule.runOnIdle { viewModel.onAddMenuDismissed() }
    composeTestRule.runOnIdle { viewModel.onNewFolderNameChanged("Campaign") }

    composeTestRule.onNodeWithText("Campaign").assertDoesNotExist()
    composeTestRule.onNodeWithText("Personal Space").assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription("Back").performClick()
    assertTrue(backButtonClicked)
  }

  @Test
  fun clickingFolderNavigatesThroughViewModel() {
    val viewModel = viewModel()
    setScreen(viewModel)

    composeTestRule.onNodeWithText("The Ashen Realms").performClick()

    assertEquals("ashen-realms", viewModel.uiState.value.currentFolderId)
  }

  @Test
  fun clickingDocumentInvokesDocumentNavigationCallback() {
    var openedDocument: JDRFile? = null
    setScreen(onDocumentClicked = { openedDocument = it })

    scrollToItem(hasText("Elara Moonwhisper"))
    // Tap the name itself, as a user does: the card's centre may be on its edit and delete
    // buttons.
    composeTestRule.onNodeWithText("Elara Moonwhisper", useUnmergedTree = true).performClick()

    assertEquals("elara-moonwhisper", openedDocument?.id)
    assertEquals(DocumentType.CHARACTER, openedDocument?.type)
  }

  @Test
  fun folderItemWithDefaultColorsShowsFileAndHandlesClick() {
    var clicked = false
    composeTestRule.setContent {
      FolderItem(folder = files[2], onFolderClicked = { clicked = true })
    }

    composeTestRule.onNodeWithText("TEXT DOCUMENT").assertIsDisplayed()
    // A lore card never shows its content (its saved JSON).
    composeTestRule.onAllNodesWithText("Lore of a forgotten kingdom").assertCountEquals(0)
    composeTestRule.onNodeWithText("The Sunken Citadel").performClick()

    assertTrue(clicked)
  }

  @Test
  fun folderItemUpdatesWhenItsArgumentsChange() {
    var folder by mutableStateOf(files[0])
    var accentColor by mutableStateOf(Color.Red)
    var parentTick by mutableIntStateOf(0)
    composeTestRule.setContent {
      parentTick.let {
        Column {
          FolderItem(folder = folder, onFolderClicked = {}, accentColor = accentColor)
          FolderItem(
              folder = folder,
              onFolderClicked = {},
              modifier = Modifier,
              cardColor = Color.Black,
              iconBackground = Color.Gray,
              primaryText = Color.White,
              secondaryText = Color.LightGray,
              borderColor = Color.DarkGray,
              accentColor = accentColor,
          )
        }
      }
    }

    // Unchanged arguments: both items may skip recomposition.
    parentTick++
    composeTestRule.waitForIdle()
    // Changed arguments: both items must update.
    accentColor = Color.Blue
    folder = files[1]
    composeTestRule.waitForIdle()

    composeTestRule.onAllNodesWithText("Elara Moonwhisper").assertCountEquals(2)
    composeTestRule.onAllNodesWithText("CHARACTER SHEET").assertCountEquals(2)
  }

  /**
   * When [stored] is given, [getFile] reads it and [updateFile] applies edits to it, so a screen
   * observing it as [rootFiles] sees renames.
   */
  private class FakeWorkspaceRepository(
      private val rootFiles: Flow<List<JDRFile>>,
      private val stored: MutableStateFlow<List<JDRFile>>? = null,
  ) : WorkspaceRepository {
    var rootFetchCount = 0
    val updates = mutableListOf<FileEdit>()

    override fun getNewUid(): String = "new-folder-id"

    override suspend fun createFile(file: JDRFile, waitForServer: Boolean): Result<Unit> =
        Result.success(Unit)

    override suspend fun updateFile(edit: FileEdit, waitForServer: Boolean): Result<Unit> {
      updates.add(edit)
      stored?.let { files ->
        files.value =
            files.value.map {
              if (it.id == edit.id) it.copy(name = edit.name, content = edit.content) else it
            }
      }
      return Result.success(Unit)
    }

    override suspend fun deleteFile(fileId: String): Result<List<JDRFile>> =
        Result.success(emptyList())

    override suspend fun getFile(fileId: String): Result<JDRFile?> =
        Result.success(stored?.value?.firstOrNull { it.id == fileId })

    override suspend fun removeItemFromGroup(
        itemId: String,
        groupId: String,
    ): Result<Unit> {
      TODO("Not yet implemented")
    }

    override fun getFileFlow(fileId: String): Flow<JDRFile?> = flowOf(null)

    override fun getPersonalFolderFiles(folderId: String, ownerId: String): Flow<List<JDRFile>> {
      if (folderId == PERSONAL_ROOT_ID) {
        rootFetchCount++
        return rootFiles
      }
      return flowOf(emptyList())
    }

    override fun getGroupFolderFiles(folderId: String, groupId: String): Flow<List<JDRFile>> =
        flowOf(emptyList())

    override suspend fun addItemToGroup(
        itemId: String,
        groupId: String,
        folderId: String,
        isHidden: Boolean,
        includeContent: Boolean,
    ): Result<Unit> = error("Not used")

    override suspend fun hasPendingWrites(): Boolean = false

    override suspend fun setItemHidden(
        itemId: String,
        groupId: String,
        isHidden: Boolean,
    ): Result<Unit> = error("Not used")
  }

  // ============ Folder and image rename ============

  /** [items] owned by the signed-in test user, stored so renames reach the displayed list. */
  private fun renamableScreen(
      items: List<JDRFile> = files
  ): Pair<FakeWorkspaceRepository, MutableStateFlow<List<JDRFile>>> {
    val stored = MutableStateFlow(items.map { it.copy(ownerId = "test-user") })
    val repository = FakeWorkspaceRepository(stored, stored)
    setScreen(
        PersonalSpaceViewModel(
            repository,
            FakeAuthRepository(),
            AlwaysOnline,
            GroupRepositoryProvider.repository,
            ImageRepositoryProvider.repository,
        )
    )
    return repository to stored
  }

  @Test
  fun foldersAndDocumentsShowTheEditAndDeleteActions() {
    renamableScreen()

    scrollToItem(hasTestTag(C.Tag.workspaceItem("ashen-realms")))
    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit("ashen-realms")).assertIsDisplayed()
    scrollToItem(hasTestTag(C.Tag.workspaceItem("silver-covenant")))
    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit("silver-covenant")).assertIsDisplayed()
    // A sheet and a text open in their editor from the edit button, under their name.
    scrollToItem(hasText("Elara Moonwhisper"))
    composeTestRule
        .onNodeWithTag(C.Tag.workspaceEdit("elara-moonwhisper"), useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.workspaceRemove("elara-moonwhisper"), useUnmergedTree = true)
        .assertIsDisplayed()
    scrollToItem(hasText("The Sunken Citadel"))
    composeTestRule
        .onNodeWithTag(C.Tag.workspaceEdit("sunken-citadel"), useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.workspaceRemove("sunken-citadel"), useUnmergedTree = true)
        .assertIsDisplayed()
  }

  // Same folder card as the Group Workspace, with the actions the Personal Space offers: rename and
  // delete.
  @Test
  fun foldersUseTheSharedFolderCardWithRenameAndDelete() {
    setScreen(viewModel(listOf(JDRFile(id = "maps", name = "Maps", type = DocumentType.FOLDER))))

    composeTestRule.assertSharedFolderCard(
        id = "maps",
        name = "Maps",
        actions = setOf(FolderCardAction.EDIT, FolderCardAction.REMOVE),
    )
  }

  @Test
  fun groupFolderUsesTheSharedFolderCardWithoutAnyAction() {
    setScreen(
        viewModel(listOf(JDRFile(id = "party", name = "Party", type = DocumentType.GROUP_ROOT)))
    )

    composeTestRule.assertSharedFolderCard(id = "party", name = "Party")
  }

  // Documents use the Group Workspace's file card, so they look like the folders.
  @Test
  fun documentsUseTheSharedFileCard() {
    setScreen()

    scrollToItem(hasText("Elara Moonwhisper"))
    assertFileCardType("elara-moonwhisper", "CHARACTER")
    composeTestRule
        .onNodeWithTag(C.Tag.workspaceItemTitle("elara-moonwhisper"), useUnmergedTree = true)
        .assertTextEquals("Elara Moonwhisper")
    scrollToItem(hasText("The Sunken Citadel"))
    assertFileCardType("sunken-citadel", "TEXT")
    composeTestRule
        .onNodeWithTag(C.Tag.workspaceItemTitle("sunken-citadel"), useUnmergedTree = true)
        .assertTextEquals("The Sunken Citadel")
    composeTestRule
        .onNodeWithTag(C.Tag.workspaceItemDescription("sunken-citadel"), useUnmergedTree = true)
        .assertTextEquals("No description available")
  }

  /** Asserts that the card of [id] shows its type icon and the type [label]. */
  private fun assertFileCardType(id: String, label: String) {
    composeTestRule
        .onNodeWithTag(C.Tag.workspaceItemIcon(id), useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNode(
            hasAnyAncestor(hasTestTag(C.Tag.workspaceItem(id))) and hasText(label),
            useUnmergedTree = true,
        )
        .assertIsDisplayed()
  }

  @Test
  fun clickingTheFolderCardOpensTheFolder() {
    val viewModel = viewModel()
    setScreen(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.workspaceItem("ashen-realms")).performClick()

    composeTestRule.onNodeWithText("This folder is empty.").assertIsDisplayed()
    assertEquals("ashen-realms", viewModel.uiState.value.currentFolderId)
  }

  @Test
  fun renamingAFolderDoesNotOpenIt() {
    val viewModel = viewModel()
    setScreen(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit("ashen-realms")).performClick()

    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_dialog).assertIsDisplayed()
    assertEquals("", viewModel.uiState.value.currentFolderId)
  }

  @Test
  fun folderIsRenamedThroughTheGroupWorkspaceEditDialog() {
    val (repository, stored) = renamableScreen()

    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit("ashen-realms")).performClick()
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_dialog).assertIsDisplayed()
    composeTestRule.onNodeWithText("Edit folder").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.workspace_edit_item_name_input)
        .assertTextContains("The Ashen Realms")
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_name_input).performTextClearance()
    composeTestRule
        .onNodeWithTag(C.Tag.workspace_edit_item_name_input)
        .performTextInput("The Burning Realms")
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_save).performClick()

    composeTestRule.waitUntil(5_000) {
      composeTestRule
          .onAllNodesWithTag(C.Tag.workspace_edit_item_dialog)
          .fetchSemanticsNodes()
          .isEmpty()
    }
    composeTestRule.onNodeWithText("The Burning Realms").assertIsDisplayed()
    composeTestRule.onAllNodesWithText("The Ashen Realms").assertCountEquals(0)
    assertEquals(
        listOf(FileEdit("ashen-realms", "The Burning Realms", "8 files · World lore & maps")),
        repository.updates,
    )
    assertEquals(
        listOf(
            "The Burning Realms",
            "Elara Moonwhisper",
            "The Sunken Citadel",
            "The Silver Covenant",
        ),
        stored.value.map { it.name },
    )
  }

  @Test
  fun imageIsRenamedThroughTheSameDialogAndKeepsItsPicture() {
    val picture = "images/test-user/dungeon"
    val (repository, _) =
        renamableScreen(
            listOf(
                JDRFile(
                    id = "dungeon",
                    name = "Dungeon map",
                    type = DocumentType.IMAGE,
                    content = picture,
                )
            )
        )

    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit("dungeon")).performClick()
    composeTestRule.onNodeWithText("Edit file").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.workspace_edit_item_name_input)
        .assertTextContains("Dungeon map")
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_name_input).performTextClearance()
    composeTestRule
        .onNodeWithTag(C.Tag.workspace_edit_item_name_input)
        .performTextInput("Sunken crypt")
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_save).performClick()

    composeTestRule.waitUntil(5_000) {
      composeTestRule
          .onAllNodesWithTag(C.Tag.workspace_edit_item_dialog)
          .fetchSemanticsNodes()
          .isEmpty()
    }
    composeTestRule.onNodeWithText("Sunken crypt").assertIsDisplayed()
    assertEquals(listOf(FileEdit("dungeon", "Sunken crypt", picture)), repository.updates)
  }

  @Test
  fun cancellingTheRenameDialogKeepsTheFolderName() {
    val (repository, _) = renamableScreen()

    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit("ashen-realms")).performClick()
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_name_input).performTextClearance()
    composeTestRule
        .onNodeWithTag(C.Tag.workspace_edit_item_name_input)
        .performTextInput("The Burning Realms")
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_cancel).performClick()

    composeTestRule.onAllNodesWithTag(C.Tag.workspace_edit_item_dialog).assertCountEquals(0)
    composeTestRule.onNodeWithText("The Ashen Realms").assertIsDisplayed()
    assertEquals(emptyList<FileEdit>(), repository.updates)
  }

  @Test
  fun blankRenameKeepsTheDialogOpenWithAnError() {
    val (repository, _) = renamableScreen()

    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit("ashen-realms")).performClick()
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_name_input).performTextClearance()
    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_save).performClick()

    composeTestRule.onNodeWithTag(C.Tag.workspace_edit_item_dialog).assertIsDisplayed()
    composeTestRule.onNodeWithText("The item name cannot be blank.").assertIsDisplayed()
    assertEquals(emptyList<FileEdit>(), repository.updates)
  }

  private class FakeAuthRepository(
      initialUser: AuthUser? = AuthUser("test-user", "player@example.com", "Player")
  ) : AuthRepository {
    private val user = AuthUser("test-user", "player@example.com", "Player")
    override val authState: StateFlow<AuthUser?> = MutableStateFlow(initialUser)

    override suspend fun signUpWithEmail(
        email: String,
        password: String,
        username: String,
    ): AuthResult<AuthUser> = AuthResult.Success(user)

    override suspend fun signInWithEmail(
        email: String,
        password: String,
    ): AuthResult<AuthUser> = AuthResult.Success(user)

    override suspend fun signInWithGoogle(idToken: String): AuthResult<AuthUser> =
        AuthResult.Success(user)

    override suspend fun signOut(): AuthResult<Unit> = AuthResult.Success(Unit)
  }
}
