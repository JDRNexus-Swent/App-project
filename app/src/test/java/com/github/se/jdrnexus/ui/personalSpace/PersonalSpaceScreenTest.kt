// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.personalSpace

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.WorkspaceError
import com.github.se.jdrnexus.model.workspace.WorkspaceException
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.FakeAuthRepository
import com.github.se.jdrnexus.utils.FakeConnectivityRepository
import com.github.se.jdrnexus.utils.FakeImageRepository
import com.github.se.jdrnexus.utils.FakeUserGroupsRepository
import com.github.se.jdrnexus.utils.NavigationWorkspaceRepository
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The edit and delete buttons of the Personal Space cards, and the delete confirmation dialog. The
 * rename dialog of a folder or an image is tested on a device by `PersonalSpaceScreenTests`: its
 * text field never lets Compose go idle under Robolectric.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h1600dp")
class PersonalSpaceScreenTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val folder =
      JDRFile(id = "maps", name = "Maps", ownerId = OWNER_ID, type = DocumentType.FOLDER)
  private val lore =
      JDRFile(
          id = "notes",
          name = "Notes",
          ownerId = OWNER_ID,
          type = DocumentType.TEXT,
          sharedGroupsIds = listOf(CROWN_ID, ASHES_ID),
      )
  private val character =
      JDRFile(id = "hero", name = "Hero", ownerId = OWNER_ID, type = DocumentType.CHARACTER)
  private val image =
      JDRFile(
          id = "map",
          name = "Dungeon map",
          ownerId = OWNER_ID,
          type = DocumentType.IMAGE,
          content = "images/$OWNER_ID/map",
      )

  private val images = FakeImageRepository()
  private val connectivity = FakeConnectivityRepository()
  private val openedDocuments = mutableListOf<JDRFile>()

  private val groups =
      FakeUserGroupsRepository(
          mapOf(
              OWNER_ID to
                  listOf(
                      CampaignGroup(id = ASHES_ID, name = "Ashes of Ys"),
                      CampaignGroup(id = CROWN_ID, name = "The Sunken Crown"),
                  )
          )
      )

  /** Shows the root holding [shownFolder], [lore], [character] and [image]. */
  private fun setScreen(shownFolder: JDRFile = folder): PersonalSpaceViewModel {
    val viewModel =
        PersonalSpaceViewModel(
            repository = NavigationWorkspaceRepository(listOf(shownFolder, lore, character, image)),
            authRepository = FakeAuthRepository(AuthUser(OWNER_ID, null, null)),
            connectivityRepository = connectivity,
            groupRepository = groups,
            imageRepository = images,
        )
    composeTestRule.setContent {
      SampleAppTheme {
        PersonalSpaceScreen(
            onBackButton = {},
            personalSpaceViewModel = viewModel,
            onDocumentClicked = { openedDocuments += it },
            onCreateFile = {},
            onTabSelected = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    return viewModel
  }

  private fun clickDelete(item: JDRFile) {
    composeTestRule.onNodeWithTag(C.Tag.workspaceRemove(item.id)).performClick()
    composeTestRule.waitForIdle()
  }

  private fun message() = composeTestRule.onNodeWithTag(C.Tag.personal_space_delete_message)

  @Test
  fun everyFileAndFolderHasADeleteButton() {
    setScreen()

    listOf(folder, lore, character, image).forEach {
      composeTestRule.onNodeWithTag(C.Tag.workspaceRemove(it.id)).assertIsDisplayed()
    }
  }

  // Files and folders share the Group Workspace's card layout, so they are the same size.
  @Test
  fun fileCardsAreAsTallAsFolderCards() {
    setScreen()

    val folderCard = composeTestRule.onNodeWithTag(C.Tag.workspaceItem(folder.id))
    val fileCard = composeTestRule.onNodeWithTag(C.Tag.workspaceItem(lore.id))

    assertEquals(
        folderCard.getUnclippedBoundsInRoot().height,
        fileCard.getUnclippedBoundsInRoot().height,
    )
  }

  @Test
  fun aGroupRootHasNoDeleteButton() {
    val groupRoot =
        JDRFile(id = CROWN_ID, name = "The Sunken Crown", type = DocumentType.GROUP_ROOT)
    setScreen(groupRoot.copy(ownerId = OWNER_ID))

    composeTestRule.onNodeWithTag(C.Tag.workspaceItem(groupRoot.id)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.workspaceRemove(groupRoot.id)).assertDoesNotExist()
  }

  @Test
  fun everyFileAndFolderHasAnEditButton() {
    setScreen()

    listOf(folder, lore, character, image).forEach {
      composeTestRule.onNodeWithTag(C.Tag.workspaceEdit(it.id)).assertIsDisplayed()
    }
  }

  @Test
  fun editingAnImageRenamesItInsteadOfOpeningIt() {
    val viewModel = setScreen()

    // The clock is stopped so the dialog is not drawn: its text field would never go idle.
    composeTestRule.mainClock.autoAdvance = false
    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit(image.id)).performClick()

    assertEquals(image.id, viewModel.uiState.value.renamingItemId)
    assertEquals(emptyList<JDRFile>(), openedDocuments)
  }

  @Test
  fun editingASheetOpensItsEditor() {
    setScreen()

    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit(character.id)).performClick()
    composeTestRule.waitForIdle()

    assertEquals(listOf(character), openedDocuments)
  }

  @Test
  fun deleteDialogSaysAnUnsharedFileIsNotShared() {
    setScreen()

    clickDelete(character)

    composeTestRule.onNodeWithText("Delete Hero?").assertIsDisplayed()
    message()
        .assertTextEquals(
            "Are you sure you want to delete this? This file is not shared with any group."
        )
  }

  @Test
  fun deleteDialogOfAFolderSaysItsContentIsDeletedToo() {
    setScreen()

    clickDelete(folder)

    message()
        .assertTextEquals(
            "Are you sure you want to delete this? This folder is not shared with any group. " +
                "Everything it contains will also be deleted and unshared from its groups. " +
                "Items that other members added to it stay in their groups."
        )
  }

  @Test
  fun deleteDialogOfASharedFolderListsItsGroupsAndSaysItsContentIsDeletedToo() {
    setScreen(folder.copy(sharedGroupsIds = listOf(ASHES_ID)))

    clickDelete(folder)

    message()
        .assertTextEquals(
            "Are you sure you want to delete this? This folder is shared with: Ashes of Ys. " +
                "Deleting it will immediately unshare it from these groups. Everything it " +
                "contains will also be deleted and unshared from its groups. Items that other " +
                "members added to it stay in their groups."
        )
  }

  @Test
  fun deleteDialogNamesAGroupItCannotFindUnknownGroup() {
    setScreen(folder.copy(sharedGroupsIds = listOf("lost-group", ASHES_ID)))

    clickDelete(folder)

    message()
        .assertTextEquals(
            "Are you sure you want to delete this? This folder is shared with: Unknown group, " +
                "Ashes of Ys. Deleting it will immediately unshare it from these groups. " +
                "Everything it contains will also be deleted and unshared from its groups. " +
                "Items that other members added to it stay in their groups."
        )
  }

  @Test
  fun whileItsGroupsLoadTheDialogSaysSoAndCannotDelete() {
    groups.gate = CompletableDeferred()
    setScreen(folder.copy(sharedGroupsIds = listOf(ASHES_ID)))

    clickDelete(folder)

    message().assertTextEquals("Checking the groups this is shared with…")
    composeTestRule.onNodeWithTag(C.Tag.personal_space_delete_confirm).assertIsNotEnabled()
  }

  @Test
  fun offlineTheDialogOnlySaysAConnectionIsNeededAndCannotDelete() {
    connectivity.online.value = false
    setScreen()

    clickDelete(lore)

    message().assertTextEquals("You can delete this once you are back online.")
    composeTestRule.onNodeWithTag(C.Tag.personal_space_delete_needs_connection).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.personal_space_delete_confirm).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.personal_space_delete_cancel).assertIsEnabled()
  }

  @Test
  fun theDialogShowsWhatIsDeletedOnceTheConnectionIsBack() {
    connectivity.online.value = false
    setScreen()
    clickDelete(lore)

    connectivity.online.value = true
    composeTestRule.waitForIdle()

    message()
        .assertTextEquals(
            "Are you sure you want to delete this? This file is shared with: The Sunken Crown, " +
                "Ashes of Ys. Deleting it will immediately unshare it from these groups."
        )
    composeTestRule.onNodeWithTag(C.Tag.personal_space_delete_needs_connection).assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.personal_space_delete_confirm).assertIsEnabled()
  }

  @Test
  fun deleteDialogListsTheGroupsASharedItemLeaves() {
    setScreen()

    clickDelete(lore)

    message()
        .assertTextEquals(
            "Are you sure you want to delete this? This file is shared with: The Sunken Crown, " +
                "Ashes of Ys. Deleting it will immediately unshare it from these groups."
        )
  }

  @Test
  fun confirmingDeletesTheItemAndClosesTheDialog() {
    setScreen()
    clickDelete(image)

    composeTestRule.onNodeWithTag(C.Tag.personal_space_delete_confirm).performClick()
    composeTestRule.waitForIdle()

    assertEquals(listOf("map"), images.deletedItems)
    composeTestRule.onNodeWithTag(C.Tag.personal_space_delete_dialog).assertDoesNotExist()
  }

  @Test
  fun cancellingClosesTheDialogWithoutDeleting() {
    setScreen()
    clickDelete(folder)

    composeTestRule.onNodeWithTag(C.Tag.personal_space_delete_cancel).performClick()
    composeTestRule.waitForIdle()

    assertEquals(emptyList<String>(), images.deletedItems)
    composeTestRule.onNodeWithTag(C.Tag.personal_space_delete_dialog).assertDoesNotExist()
  }

  @Test
  fun aFailedDeleteShowsItsErrorAndKeepsTheDialogOpen() {
    images.deleteResult =
        Result.failure(WorkspaceException(WorkspaceError.CANNOT_DELETE_GROUP_ROOT))
    setScreen()
    clickDelete(character)

    composeTestRule.onNodeWithTag(C.Tag.personal_space_delete_confirm).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("A group root cannot be deleted.").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.personal_space_delete_confirm).assertIsEnabled()
  }

  @Test
  fun buttonsAreDisabledWhileADeleteRuns() {
    images.deleteGate = CompletableDeferred()
    setScreen()
    clickDelete(character)

    composeTestRule.onNodeWithTag(C.Tag.personal_space_delete_confirm).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.personal_space_delete_progress).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.personal_space_delete_confirm).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.personal_space_delete_cancel).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.workspaceRemove(folder.id)).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit(folder.id)).assertIsNotEnabled()
  }

  private companion object {
    const val OWNER_ID = "player-a"
    const val CROWN_ID = "crown"
    const val ASHES_ID = "ashes"
  }
}
