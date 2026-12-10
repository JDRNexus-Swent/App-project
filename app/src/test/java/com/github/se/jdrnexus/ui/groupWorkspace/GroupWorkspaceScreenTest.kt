// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.groupWorkspace

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthResult
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.sheet.codec.JDRFileJsonCodec
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.FileSortOrder
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.FolderCard
import com.github.se.jdrnexus.ui.components.LocalIsOnline
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.FakeConnectivityRepository
import com.github.se.jdrnexus.utils.NavigationGroupRepository
import com.github.se.jdrnexus.utils.NavigationWorkspaceRepository
import com.github.se.jdrnexus.utils.groupFile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * Tests of the item-sharing picker filter, of the [WorkspaceFab] actions menu, of the
 * [WorkspaceCard] and of the top bar, summary row, dialogs and error snackbar of
 * [GroupWorkspaceScreen].
 */
@RunWith(AndroidJUnit4::class)
class GroupWorkspaceScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private companion object {
    const val GROUP_ID = "group-1"
    const val USER_ID = "user-1"
    const val OTHER_USER_ID = "user-2"
    const val CARD_ID = "card"
    const val GROUP_NAME = "Crown"

    /** Longer than a short snackbar (4 s) and its exit animation. */
    const val SNACKBAR_GONE_MS = 6_000L
  }

  /** Always signed in as [USER_ID]; the workspace never signs anyone in or out. */
  private object SignedInAuthRepository : AuthRepository {
    override val authState: Flow<AuthUser?> = flowOf(AuthUser(USER_ID, null, null))

    override suspend fun signUpWithEmail(
        email: String,
        password: String,
        username: String,
    ): AuthResult<AuthUser> = error("Not used")

    override suspend fun signInWithEmail(email: String, password: String): AuthResult<AuthUser> =
        error("Not used")

    override suspend fun signInWithGoogle(idToken: String): AuthResult<AuthUser> = error("Not used")

    override suspend fun signOut(): AuthResult<Unit> = error("Not used")
  }

  @Test
  fun availableItemsToShareKeepsOwnedFilesAndFoldersInOrder() {
    val file = JDRFile(id = "file", ownerId = USER_ID)
    val folder = JDRFile(id = "folder", ownerId = USER_ID, type = DocumentType.FOLDER)
    val emptyFolder = JDRFile(id = "empty", ownerId = USER_ID, type = DocumentType.FOLDER)
    val character = JDRFile(id = "hero", ownerId = USER_ID, type = DocumentType.CHARACTER)

    val available =
        availableItemsToShare(listOf(file, folder, emptyFolder, character), GROUP_ID, USER_ID)

    assertEquals(listOf(file, folder, emptyFolder, character), available)
  }

  @Test
  fun availableItemsToShareExcludesForeignAlreadySharedAndGroupRootItems() {
    val eligible = JDRFile(id = "eligible", ownerId = USER_ID)
    val foreign = JDRFile(id = "foreign", ownerId = OTHER_USER_ID, type = DocumentType.FOLDER)
    val sharedFolder =
        JDRFile(
            id = "shared",
            ownerId = USER_ID,
            type = DocumentType.FOLDER,
            sharedGroupsIds = listOf(GROUP_ID),
        )
    val groupRoot = JDRFile(id = "root", ownerId = USER_ID, type = DocumentType.GROUP_ROOT)

    val available =
        availableItemsToShare(listOf(eligible, foreign, sharedFolder, groupRoot), GROUP_ID, USER_ID)

    assertEquals(listOf(eligible), available)
  }

  @Test
  fun availableItemsToShareKeepsItemsSharedOnlyWithAnotherGroup() {
    val elsewhere = JDRFile(id = "elsewhere", ownerId = USER_ID, sharedGroupsIds = listOf("other"))

    val available = availableItemsToShare(listOf(elsewhere), GROUP_ID, USER_ID)

    assertEquals(listOf(elsewhere), available)
  }

  @Test
  fun characterCardShowsTheSheetNameRatherThanTheFileName() {
    setCard(character(fileName = "New character", sheetName = "Aria"))

    assertTagText(C.Tag.workspaceItemTitle(CARD_ID), "Aria")
  }

  @Test
  fun characterCardWithEmptySheetNameShowsNewCharacter() {
    setCard(character(fileName = "Aria", sheetName = ""))

    assertTagText(C.Tag.workspaceItemTitle(CARD_ID), "New character")
  }

  @Test
  fun characterCardWithWhitespaceOnlySheetNameShowsNewCharacter() {
    setCard(character(fileName = "Aria", sheetName = "   "))

    assertTagText(C.Tag.workspaceItemTitle(CARD_ID), "New character")
  }

  @Test
  fun characterCardShowsCurrentAndMaxHp() {
    setCard(character(sheetName = "Aria", hp = """{"current":25,"max":40}"""))

    assertTagText(C.Tag.workspaceItemDescription(CARD_ID), "HP: 25 / 40")
  }

  @Test
  fun characterCardWithoutHpShowsTheFallbackInsteadOfTheJson() {
    setCard(character(sheetName = "Aria"))

    assertTagText(
        C.Tag.workspaceItemDescription(CARD_ID),
        "No description available",
    )
  }

  @Test
  fun characterCardWithUnsetMaxHpShowsTheFallback() {
    setCard(character(sheetName = "Aria", hp = """{"current":0,"max":0}"""))

    assertTagText(
        C.Tag.workspaceItemDescription(CARD_ID),
        "No description available",
    )
  }

  @Test
  fun newlyCreatedCharacterCardShowsNewCharacterAndTheFallback() {
    setCard(
        JDRFile(
            id = CARD_ID,
            name = "New character",
            type = DocumentType.CHARACTER,
            content = JDRFileJsonCodec.serializeCharacter(null),
        )
    )

    assertTagText(C.Tag.workspaceItemTitle(CARD_ID), "New character")
    assertTagText(
        C.Tag.workspaceItemDescription(CARD_ID),
        "No description available",
    )
  }

  @Test
  fun characterCardWithUnreadableSheetShowsNeitherTheJsonNorTheFileName() {
    setCard(
        JDRFile(id = CARD_ID, name = "Aria", type = DocumentType.CHARACTER, content = "{broken")
    )

    assertTagText(C.Tag.workspaceItemTitle(CARD_ID), "New character")
    assertTagText(
        C.Tag.workspaceItemDescription(CARD_ID),
        "No description available",
    )
  }

  @Test
  fun loreCardShowsItsNameAndNeverItsJson() {
    setCard(
        JDRFile(
            id = CARD_ID,
            name = "Kingdom",
            type = DocumentType.TEXT,
            content =
                """{"version":1,"type":"lore","title":"Kingdom","sections":[{"sectionID":"castle","title":"Castle","content":"Stone walls"}]}""",
        )
    )

    assertTagText(C.Tag.workspaceItemTitle(CARD_ID), "Kingdom")
    assertTagText(C.Tag.workspaceItemDescription(CARD_ID), "No description available")
  }

  @Test
  fun createDialogLoreOptionCreatesALoreAndPassesItOn() {
    val created = mutableListOf<JDRFile>()
    val repository = NavigationWorkspaceRepository()
    showWorkspace(repository = repository, onFileCreated = { created += it })

    chooseAction(C.Tag.workspace_create_item)
    composeTestRule.onNodeWithTag(C.Tag.workspace_create_item_text).assertIsEnabled().performClick()
    composeTestRule.waitUntil(5_000) { created.isNotEmpty() }

    assertEquals(repository.createdFiles, created)
    assertEquals(DocumentType.TEXT, created.single().type)
    composeTestRule.onAllNodesWithTag(C.Tag.workspace_create_item_dialog).assertCountEquals(0)
  }

  // Whatever the user creates here also lands at the root of their personal Files: the dialog says
  // so, then gives the tip on its own line.
  @Test
  fun createDialogSaysTheItemIsAlsoAddedToThePersonalRootAndGivesTheTip() {
    showWorkspace()

    chooseAction(C.Tag.workspace_create_item)

    composeTestRule
        .onNodeWithTag(C.Tag.workspace_create_item_personal_root_hint, useUnmergedTree = true)
        .assertIsDisplayed()
        .assertTextEquals("Also added to the root of your Files.")
    composeTestRule
        .onNodeWithTag(C.Tag.workspace_create_item_share_tip, useUnmergedTree = true)
        .assertIsDisplayed()
        .assertTextEquals("Tip: create it in a Files folder, then add it here with Share.")
  }

  @Test
  fun folderCardKeepsItsFileNameAndOpenFolderDescription() {
    setCard(JDRFile(id = CARD_ID, name = "Maps", type = DocumentType.FOLDER))

    assertTagText(C.Tag.workspaceItemTitle(CARD_ID), value = "Maps")
    assertTagText(
        C.Tag.workspaceItemDescription(CARD_ID),
        "Open folder to view its contents",
    )
  }

  @Test
  fun cardActionsAreDisabledOfflineButTheCardStillOpens() {
    var opened = 0
    composeTestRule.setContent {
      SampleAppTheme {
        WorkspaceCard(
            file = JDRFile(id = CARD_ID, name = "Notes", ownerId = USER_ID),
            canEdit = true,
            canRemove = true,
            isHidden = false,
            canChangeVisibility = true,
            operationInProgress = false,
            onOpen = { opened++ },
            onEdit = {},
            onRemove = {},
            onToggleVisibility = {},
            isOnline = false,
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit(CARD_ID)).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.workspaceRemove(CARD_ID)).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.workspaceVisibility(CARD_ID)).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.workspaceItem(CARD_ID)).performClick()
    assertEquals(1, opened)
  }

  @Test
  fun disabledFabIsHiddenWithItsMenu() {
    composeTestRule.setContent {
      SampleAppTheme { WorkspaceFab(onCreateItem = {}, onAddFile = {}, enabled = false) }
    }

    composeTestRule.onAllNodesWithTag(C.Tag.workspace_actions_fab).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.workspace_create_item).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.workspace_add_file).assertCountEquals(0)
  }

  @Test
  fun offlineWorkspaceDisablesItsActionsUntilReconnect() {
    val connectivity = FakeConnectivityRepository(isOnline = false)
    showWorkspace(
        groupFile(CARD_ID, GROUP_ID, USER_ID, name = "Notes"),
        connectivity = connectivity,
    )
    waitForCard(CARD_ID)

    composeTestRule.onNodeWithTag(C.Tag.needs_connection).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.workspace_actions_fab).assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.workspaceRemove(CARD_ID)).assertIsNotEnabled()

    connectivity.online.value = true

    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithTag(C.Tag.needs_connection).fetchSemanticsNodes().isEmpty()
    }
    composeTestRule.onNodeWithTag(C.Tag.workspace_actions_fab).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.workspaceRemove(CARD_ID)).assertIsEnabled()
  }

  // The type order puts the folder "Zones" above the lore "Atlas"; the name order puts Atlas first.
  @Test
  fun topBarSortButtonChangesTheOrderOfTheWorkspace() {
    val zones = groupFile("zones", GROUP_ID, USER_ID, type = DocumentType.FOLDER, name = "Zones")
    val atlas = groupFile("atlas", GROUP_ID, USER_ID, name = "Atlas")
    showWorkspace(atlas, zones)
    waitForCard(atlas.id)
    assertTrue(cardTop(zones.id) < cardTop(atlas.id))

    composeTestRule.onNodeWithTag(C.Tag.sort_order_button).performClick()
    composeTestRule.onNodeWithTag(C.Tag.sortOrderOption(FileSortOrder.NAME.name)).performClick()

    composeTestRule.waitForIdle()
    assertTrue(cardTop(atlas.id) < cardTop(zones.id))
  }

  private fun cardTop(id: String) =
      composeTestRule.onNodeWithTag(C.Tag.workspaceItem(id)).getUnclippedBoundsInRoot().top

  // Same name, so the two cards can differ only by their icon, type label and description.
  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun imageCardHasItsOwnIconAndLabelAndHidesItsStoragePath() {
    val text = JDRFile(id = "text", name = "Map", type = DocumentType.TEXT)
    val image =
        JDRFile(id = "image", name = "Map", type = DocumentType.IMAGE, content = "images/u/image")
    setCards(text, image)

    composeTestRule.onNodeWithText("IMAGE", useUnmergedTree = true).assertIsDisplayed()
    assertTagText(C.Tag.workspaceItemDescription(image.id), "No description available")
    assertFalse(cardPixels(text.id).contentEquals(cardPixels(image.id)))
  }

  private fun cardPixels(id: String): IntArray =
      composeTestRule.onNodeWithTag(C.Tag.workspaceItem(id)).captureToImage().toPixelMap().buffer

  @Test
  fun topBarShowsTheGroupThenTheOpenFolderWithSortAndSearch() {
    val maps = groupFile("maps", GROUP_ID, USER_ID, type = DocumentType.FOLDER, name = "Maps")
    showWorkspace(maps)
    waitForCard(maps.id)

    topBarTitle(GROUP_NAME).assertIsDisplayed()
    listOf(C.Tag.sort_order_button, C.Tag.search_open).forEach { tag ->
      composeTestRule.onNode(inside(C.Tag.shared_top_bar, hasTestTag(tag))).assertIsDisplayed()
    }

    composeTestRule.onNodeWithTag(C.Tag.workspaceItem(maps.id)).performClick()

    waitForTopBarTitle("Maps")
    topBarTitle(GROUP_NAME).assertDoesNotExist()
  }

  @Test
  fun topBarBackGoesUpOneFolderThenLeavesTheWorkspace() {
    var backs = 0
    val maps = groupFile("maps", GROUP_ID, USER_ID, type = DocumentType.FOLDER, name = "Maps")
    val scroll = groupFile("scroll", GROUP_ID, USER_ID, folderId = maps.id, name = "Scroll")
    showWorkspace(maps, scroll, onBack = { backs++ })
    waitForCard(maps.id)
    composeTestRule.onNodeWithTag(C.Tag.workspaceItem(maps.id)).performClick()
    waitForCard(scroll.id)

    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()

    waitForCard(maps.id)
    waitForTopBarTitle(GROUP_NAME)
    assertEquals(0, backs)

    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()

    composeTestRule.runOnIdle { assertEquals(1, backs) }
  }

  // Offline, the top bar shows the banner: the screen must not draw a second one.
  @Test
  fun workspaceShowsNoLogoAndOneOfflineBanner() {
    showWorkspace(
        groupFile(CARD_ID, GROUP_ID, USER_ID, name = "Notes"),
        connectivity = FakeConnectivityRepository(false),
    )
    waitForCard(CARD_ID)

    composeTestRule.onAllNodesWithContentDescription("JDRNexus logo").assertCountEquals(0)
    composeTestRule
        .onAllNodesWithTag(C.Tag.offline_banner, useUnmergedTree = true)
        .assertCountEquals(1)
  }

  // The root holds one folder and the folder two files: one count is singular, the other plural.
  @Test
  fun summaryShowsTheRoleAndCountsItemsInTheSingularAndPlural() {
    val maps = groupFile("maps", GROUP_ID, USER_ID, type = DocumentType.FOLDER, name = "Maps")
    showWorkspace(
        maps,
        groupFile("north", GROUP_ID, USER_ID, folderId = maps.id, name = "North"),
        groupFile("south", GROUP_ID, USER_ID, folderId = maps.id, name = "South"),
    )
    waitForCard(maps.id)

    summaryText("GAME MASTER").assertIsDisplayed()
    summaryText("1 item · Shared group workspace").assertIsDisplayed()

    composeTestRule.onNodeWithTag(C.Tag.workspaceItem(maps.id)).performClick()

    waitForCard("north")
    summaryText("2 items · Shared group workspace").assertIsDisplayed()
  }

  /** Nodes matching [matcher] inside the node tagged [tag]. */
  private fun inside(tag: String, matcher: SemanticsMatcher) =
      matcher and hasAnyAncestor(hasTestTag(tag))

  /** The text [text] in the top bar's title. */
  private fun topBarTitle(text: String) =
      composeTestRule.onNode(inside(C.Tag.shared_top_bar, hasText(text)), useUnmergedTree = true)

  private fun waitForTopBarTitle(text: String) =
      composeTestRule.waitUntil(5_000) {
        composeTestRule
            .onAllNodes(inside(C.Tag.shared_top_bar, hasText(text)), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .isNotEmpty()
      }

  /** The text [text] in the role and item-count row under the top bar. */
  private fun summaryText(text: String) =
      composeTestRule.onNode(inside(C.Tag.workspace_summary, hasText(text)), useUnmergedTree = true)

  @Test
  fun actionsMenuLabelsTheSharingActionShareAndOpensTheSharingDialog() {
    var shareRequests = 0
    composeTestRule.setContent {
      SampleAppTheme { WorkspaceFab(onCreateItem = {}, onAddFile = { shareRequests++ }) }
    }
    composeTestRule.onNodeWithTag(C.Tag.workspace_actions_fab).performClick()
    composeTestRule.waitForIdle()

    // The extended FAB clears its label's semantics, so the text sits in the unmerged tree.
    composeTestRule
        .onNode(
            hasAnyAncestor(hasTestTag(C.Tag.workspace_add_file)) and hasText("Share"),
            useUnmergedTree = true,
        )
        .assertExists()
    composeTestRule.onAllNodesWithText("Item", useUnmergedTree = true).assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.workspace_add_file).performClick()

    assertEquals(1, shareRequests)
  }

  // The Group Workspace card of a folder is the shared FolderCard, node for node.
  @Test
  fun workspaceCardShowsAFolderExactlyAsTheSharedFolderCard() {
    val folder = JDRFile(id = "maps", name = "Maps", type = DocumentType.FOLDER)
    composeTestRule.setContent {
      SampleAppTheme {
        Column {
          FolderCard(
              folder = folder,
              onOpen = {},
              onEdit = {},
              onRemove = {},
              onToggleVisibility = {},
          )
          WorkspaceCard(
              file = folder.copy(id = "workspace-folder"),
              canEdit = true,
              canRemove = true,
              isHidden = false,
              canChangeVisibility = true,
              operationInProgress = false,
              onOpen = {},
              onEdit = {},
              onRemove = {},
              onToggleVisibility = {},
          )
        }
      }
    }

    assertEquals(cardStructure("maps"), cardStructure("workspace-folder"))
  }

  // Permissions decide the actions; the card stays the same.
  @Test
  fun workspaceCardHidesTheFolderActionsTheUserMayNotTake() {
    val folder = JDRFile(id = "maps", name = "Maps", type = DocumentType.FOLDER)
    composeTestRule.setContent {
      SampleAppTheme {
        WorkspaceCard(
            file = folder,
            canEdit = false,
            canRemove = true,
            isHidden = false,
            canChangeVisibility = false,
            operationInProgress = false,
            onOpen = {},
            onEdit = {},
            onRemove = {},
            onToggleVisibility = {},
        )
      }
    }

    composeTestRule
        .onAllNodesWithTag(C.Tag.workspaceEdit("maps"), useUnmergedTree = true)
        .assertCountEquals(0)
    composeTestRule
        .onAllNodesWithTag(C.Tag.workspaceRemove("maps"), useUnmergedTree = true)
        .assertCountEquals(1)
    composeTestRule
        .onAllNodesWithTag(C.Tag.workspaceVisibility("maps"), useUnmergedTree = true)
        .assertCountEquals(0)
    composeTestRule
        .onNodeWithContentDescription("Open Maps", useUnmergedTree = true)
        .assertIsDisplayed()
  }

  // The item was deleted from Files after the list was loaded, so sharing it fails.
  @Test
  fun systemBackClosesTheShareDialogAndDropsItsError() {
    showWorkspace(personalItems = listOf(JDRFile(id = "gone", name = "Gone", ownerId = USER_ID)))
    chooseAction(C.Tag.workspace_add_file)
    composeTestRule.onNodeWithText("Gone").performClick()
    composeTestRule.onNodeWithText("Item not found").assertIsDisplayed()

    Espresso.pressBack()

    composeTestRule.onNodeWithTag(C.Tag.workspace_add_files_dialog).assertDoesNotExist()
    // Nor does the error follow the user to the screen's snackbar.
    composeTestRule.onNodeWithText("Item not found").assertDoesNotExist()
  }

  @Test
  fun shareDialogCannotShareWhileTheConnectionIsLost() {
    val connectivity = FakeConnectivityRepository()
    showWorkspace(
        connectivity = connectivity,
        personalItems = listOf(JDRFile(id = "notes", name = "Notes", ownerId = USER_ID)),
    )
    chooseAction(C.Tag.workspace_add_file)

    val hint = composeTestRule.onNodeWithTag(C.Tag.workspace_dialog_needs_connection)
    composeTestRule.onNodeWithText("Notes").assertIsEnabled()
    hint.assertDoesNotExist()

    connectivity.online.value = false
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Notes").assertIsNotEnabled()
    hint.assertIsDisplayed()
  }

  @Test
  fun shareDialogSaysWhenNoPersonalItemIsLeftToShare() {
    showWorkspace(personalItems = listOf(groupFile("shared", GROUP_ID, USER_ID, name = "Shared")))

    chooseAction(C.Tag.workspace_add_file)

    composeTestRule.onNodeWithText("No personal items available to share.").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.workspace_add_files_list).assertDoesNotExist()
  }

  @Test
  fun shareDialogListsPersonalItemsOfEveryTypeButGroupRoots() {
    showWorkspace(
        personalItems =
            DocumentType.entries.map { type ->
              JDRFile(id = type.name, name = "My ${type.name}", ownerId = USER_ID, type = type)
            }
    )

    chooseAction(C.Tag.workspace_add_file)

    listOf("My FOLDER", "My TEXT", "My CHARACTER", "My IMAGE").forEach { name ->
      composeTestRule.onNodeWithText(name).assertIsDisplayed()
    }
    composeTestRule.onNodeWithText("My GROUP_ROOT").assertDoesNotExist()
  }

  // An error kept after its snackbar would hide the next identical one.
  @Test
  fun sameErrorIsShownAgainOnceItsSnackbarIsGone() {
    val errorMessage = "The workspace operation failed"
    val repository =
        object :
            WorkspaceRepository by NavigationWorkspaceRepository(
                listOf(groupFile(CARD_ID, GROUP_ID, USER_ID))
            ) {
          override suspend fun setItemHidden(itemId: String, groupId: String, isHidden: Boolean) =
              Result.failure<Unit>(IllegalStateException("Visibility denied"))
        }
    showWorkspace(repository = repository)
    waitForCard(CARD_ID)

    repeat(2) {
      click(C.Tag.workspaceVisibility(CARD_ID))
      composeTestRule.onNodeWithText(errorMessage).assertIsDisplayed()

      composeTestRule.mainClock.advanceTimeBy(SNACKBAR_GONE_MS)
      composeTestRule.onNodeWithText(errorMessage).assertDoesNotExist()
    }
  }

  private fun click(tag: String) {
    composeTestRule.onNodeWithTag(tag).performClick()
  }

  /** Opens the actions menu once the workspace is loaded, and picks the action tagged [tag]. */
  private fun chooseAction(tag: String) {
    waitForTag(C.Tag.workspace_actions_fab)
    click(C.Tag.workspace_actions_fab)
    click(tag)
  }

  /** Tag, text and content description of every node inside card [id], with the id masked. */
  private fun cardStructure(id: String): List<String> =
      composeTestRule
          .onAllNodes(hasAnyAncestor(hasTestTag(C.Tag.workspaceItem(id))), useUnmergedTree = true)
          .fetchSemanticsNodes()
          .map { node ->
            listOf(
                    node.config.getOrNull(SemanticsProperties.TestTag)?.replace(id, "<id>"),
                    node.config.getOrNull(SemanticsProperties.Text)?.joinToString(),
                    node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(),
                )
                .joinToString(" | ")
          }
          .also { assertTrue("Card $id not found", it.size > 5) }

  private fun assertTagText(tag: String, value: String, useUnmergedTree: Boolean = true) {
    composeTestRule.onNodeWithTag(tag, useUnmergedTree).assertTextEquals(value)
  }

  private fun character(fileName: String = "Aria", sheetName: String, hp: String? = null) =
      JDRFile(
          id = CARD_ID,
          name = fileName,
          type = DocumentType.CHARACTER,
          content =
              """{"version":1,"type":"character","character":{"name":"$sheetName"""" +
                  (hp?.let { ""","hp":$it""" } ?: "") +
                  "}}",
      )

  /**
   * Shows the whole [GroupWorkspaceScreen] of the group [GROUP_NAME], whose Game Master is the
   * signed-in [USER_ID], holding [items]. When a [repository] is passed, its content is shown
   * instead and [items] are ignored. [connectivity] drives both the ViewModel and [LocalIsOnline],
   * as `JDRNexusApp` does. [personalItems] are the user's Files.
   */
  private fun showWorkspace(
      vararg items: JDRFile,
      repository: WorkspaceRepository = NavigationWorkspaceRepository(items.toList()),
      connectivity: FakeConnectivityRepository = FakeConnectivityRepository(),
      personalItems: List<JDRFile> = emptyList(),
      onBack: () -> Unit = {},
      onFileCreated: (JDRFile) -> Unit = {},
  ) {
    val group =
        CampaignGroup(id = GROUP_ID, gameMasterId = USER_ID, participantIds = listOf(USER_ID))
    val viewModel =
        GroupWorkspaceViewModel(
            GROUP_ID,
            NavigationGroupRepository(group),
            repository,
            SignedInAuthRepository,
            connectivity,
        )
    composeTestRule.setContent {
      val isOnline by connectivity.online.collectAsState()
      SampleAppTheme {
        CompositionLocalProvider(LocalIsOnline provides isOnline) {
          GroupWorkspaceScreen(
              gwViewModel = viewModel,
              groupId = GROUP_ID,
              groupName = GROUP_NAME,
              onBack = onBack,
              personalItems = personalItems,
              onFileCreated = onFileCreated,
          )
        }
      }
    }
  }

  private fun waitForCard(id: String) = waitForTag(C.Tag.workspaceItem(id))

  private fun waitForTag(tag: String) =
      composeTestRule.waitUntil(5_000) {
        composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().size == 1
      }

  private fun setCard(file: JDRFile) = setCards(file)

  private fun setCards(vararg files: JDRFile) {
    composeTestRule.setContent {
      SampleAppTheme {
        Column {
          files.forEach { file ->
            WorkspaceCard(
                file = file,
                canEdit = false,
                canRemove = false,
                isHidden = false,
                canChangeVisibility = false,
                operationInProgress = false,
                onOpen = {},
                onEdit = {},
                onRemove = {},
                onToggleVisibility = {},
            )
          }
        }
      }
    }
  }
}
