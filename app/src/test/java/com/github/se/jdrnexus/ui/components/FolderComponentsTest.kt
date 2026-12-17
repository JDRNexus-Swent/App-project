// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.People
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.textLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * Tests of the [FolderCard], [FileCard], [ItemActions] and [ConfirmItemDialog] shared by the Group
 * Workspace and the Personal Space.
 */
@RunWith(AndroidJUnit4::class)
class FolderComponentsTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val folder = JDRFile(id = "maps", name = "Maps", type = DocumentType.FOLDER)

  @Test
  fun folderCardShowsLabelNameDescriptionAndOpenArrow() {
    setCard { FolderCard(folder = folder, onOpen = {}) }

    composeTestRule.onNodeWithText("FOLDER", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.workspaceItemIcon("maps"), useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.workspaceItemTitle("maps"), useUnmergedTree = true)
        .assertTextEquals("Maps")
    composeTestRule
        .onNodeWithTag(C.Tag.workspaceItemDescription("maps"), useUnmergedTree = true)
        .assertTextEquals("Open folder to view its contents")
    composeTestRule
        .onNodeWithContentDescription("Open Maps", useUnmergedTree = true)
        .assertIsDisplayed()
  }

  @Test
  fun folderContentIsShownAsItsDescription() {
    setCard { FolderCard(folder = folder.copy(content = "World\nmaps"), onOpen = {}) }

    composeTestRule
        .onNodeWithTag(C.Tag.workspaceItemDescription("maps"), useUnmergedTree = true)
        .assertTextEquals("World maps")
  }

  @Test
  fun clickingTheCardOpensTheFolder() {
    var opened = 0
    setCard { FolderCard(folder = folder, onOpen = { opened++ }) }

    composeTestRule.onNodeWithTag(C.Tag.workspaceItem("maps")).performClick()

    assertEquals(1, opened)
  }

  @Test
  fun withoutCallbacksNoActionIsShown() {
    setCard { FolderCard(folder = folder, onOpen = {}) }

    assertActions(edit = 0, remove = 0, visibility = 0)
  }

  @Test
  fun onlyTheGivenActionsAreShown() {
    setCard { FolderCard(folder = folder, onOpen = {}, onEdit = {}) }

    assertActions(edit = 1, remove = 0, visibility = 0)
  }

  @Test
  fun eachActionCallsItsOwnCallbackWithoutOpeningTheFolder() {
    val calls = mutableListOf<String>()
    setCard {
      FolderCard(
          folder = folder,
          onOpen = { calls += "open" },
          onEdit = { calls += "edit" },
          onRemove = { calls += "remove" },
          onToggleVisibility = { calls += "visibility" },
      )
    }

    composeTestRule
        .onNodeWithTag(C.Tag.workspaceEdit("maps"), useUnmergedTree = true)
        .performClick()
    composeTestRule
        .onNodeWithTag(C.Tag.workspaceRemove("maps"), useUnmergedTree = true)
        .performClick()
    composeTestRule
        .onNodeWithTag(C.Tag.workspaceVisibility("maps"), useUnmergedTree = true)
        .performClick()

    assertEquals(listOf("edit", "remove", "visibility"), calls)
  }

  @Test
  fun actionsAreDisabledWhileAnOperationRuns() {
    setCard {
      FolderCard(
          folder = folder,
          onOpen = {},
          onEdit = {},
          onRemove = {},
          onToggleVisibility = {},
          actionsEnabled = false,
      )
    }

    listOf(
            C.Tag.workspaceEdit("maps"),
            C.Tag.workspaceRemove("maps"),
            C.Tag.workspaceVisibility("maps"),
        )
        .forEach { tag ->
          composeTestRule.onNodeWithTag(tag, useUnmergedTree = true).assertIsNotEnabled()
        }
  }

  @Test
  fun visibilityActionOffersToHideAVisibleFolderAndShowAHiddenOne() {
    setCard {
      Column {
        FolderCard(folder = folder, onOpen = {}, onToggleVisibility = {})
        FolderCard(
            folder = folder.copy(id = "secret", name = "Secret"),
            onOpen = {},
            onToggleVisibility = {},
            isHidden = true,
        )
      }
    }

    composeTestRule
        .onNodeWithContentDescription("Hide Maps", useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithContentDescription("Show Secret", useUnmergedTree = true)
        .assertIsDisplayed()
  }

  // ---- The type of an item: its icon and label, the same on every card

  @Test
  fun everyTypeHasItsOwnIconAndLabel() {
    val expected =
        mapOf(
            DocumentType.FOLDER to (Icons.Filled.Folder to R.string.workspace_folder_type),
            DocumentType.GROUP_ROOT to (Icons.Filled.Folder to R.string.workspace_folder_type),
            DocumentType.TEXT to (Icons.Filled.Description to R.string.workspace_text_type),
            DocumentType.CHARACTER to (Icons.Filled.People to R.string.workspace_character_type),
            DocumentType.IMAGE to (Icons.Filled.Image to R.string.image_type),
        )

    assertEquals(DocumentType.entries.toSet(), expected.keys)
    expected.forEach { (type, iconAndLabel) ->
      assertEquals(type.name, iconAndLabel, workspaceItemIcon(type) to workspaceItemTypeLabel(type))
    }
  }

  // A file card can be given any type: each one shows its own label, never another type's.
  @Test
  fun fileCardShowsTheIconAndLabelOfEveryType() {
    val labels =
        mapOf(
            DocumentType.FOLDER to "FOLDER",
            DocumentType.GROUP_ROOT to "FOLDER",
            DocumentType.TEXT to "TEXT",
            DocumentType.CHARACTER to "CHARACTER",
            DocumentType.IMAGE to "IMAGE",
        )
    val shown = mutableStateOf(DocumentType.FOLDER)
    setCard {
      FileCard(
          file = JDRFile(id = "item", name = "Item", type = shown.value),
          onOpen = {},
          onEdit = null,
          onRemove = null,
          removeDescription = R.string.workspace_remove_description,
          onToggleVisibility = null,
          isHidden = false,
          actionsEnabled = true,
      )
    }

    assertEquals(DocumentType.entries.toSet(), labels.keys)
    labels.forEach { (type, label) ->
      shown.value = type
      composeTestRule.waitForIdle()

      val insideCard = hasAnyAncestor(hasTestTag(C.Tag.workspaceItem("item")))
      composeTestRule
          .onNodeWithTag(C.Tag.workspaceItemIcon("item"), useUnmergedTree = true)
          .assertIsDisplayed()
      composeTestRule
          .onAllNodes(insideCard and hasText(label), useUnmergedTree = true)
          .assertCountEquals(1)
      labels.values
          .filter { it != label }
          .forEach { other ->
            composeTestRule
                .onAllNodes(insideCard and hasText(other), useUnmergedTree = true)
                .assertCountEquals(0)
          }
    }
  }

  // ---- ItemActions, the buttons of every workspace card

  @Test
  fun itemActionsShowOnlyTheGivenButtonsAndCallThem() {
    val calls = mutableListOf<String>()
    setCard {
      ItemActions(
          file = folder,
          onEdit = { calls += "edit" },
          onRemove = null,
          removeDescription = R.string.workspace_remove_description,
      )
    }

    composeTestRule.onNodeWithTag(C.Tag.workspaceEdit("maps")).performClick()

    assertActions(edit = 1, remove = 0, visibility = 0)
    assertEquals(listOf("edit"), calls)
  }

  @Test
  fun itemActionsLabelTheRemoveButtonWithTheGivenText() {
    setCard {
      Column {
        ItemActions(
            file = folder,
            onEdit = null,
            onRemove = {},
            removeDescription = R.string.workspace_remove_description,
        )
        ItemActions(
            file = folder.copy(id = "notes", name = "Notes"),
            onEdit = null,
            onRemove = {},
            removeDescription = R.string.workspace_edit_description,
        )
      }
    }

    composeTestRule.onNodeWithContentDescription("Remove Maps").assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription("Edit Notes").assertIsDisplayed()
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun aLongCardTitleStaysOnOneLineAndIsCut() {
    setCard {
      FolderCard(
          folder = folder.copy(name = "Maps of the northern kingdoms ".repeat(5)),
          onOpen = {},
      )
    }

    val layout =
        composeTestRule
            .onNodeWithTag(C.Tag.workspaceItemTitle("maps"), useUnmergedTree = true)
            .textLayout()
    assertEquals(1, layout.lineCount)
    assertTrue(layout.isLineEllipsized(0))
  }

  // ---- ConfirmItemDialog, the confirmation shared by both workspaces

  private val dialogTags =
      ConfirmItemDialogTags(
          dialog = C.Tag.workspace_remove_item_dialog,
          message = C.Tag.workspace_remove_item_message,
          confirm = C.Tag.workspace_remove_item_confirm,
          progress = C.Tag.workspace_remove_item_progress,
          cancel = C.Tag.workspace_remove_item_cancel,
          needsConnection = "remove_item_needs_connection",
      )

  private fun setDialog(
      errorMessage: String = "",
      isInProgress: Boolean = false,
      confirmEnabled: Boolean = !isInProgress,
      isOnline: Boolean = true,
      onConfirm: () -> Unit = {},
      onCancel: () -> Unit = {},
  ) = setCard {
    ConfirmItemDialog(
        title = "Remove Maps?",
        message = "Maps will be removed.",
        confirmLabel = "Remove",
        errorMessage = errorMessage,
        isInProgress = isInProgress,
        confirmEnabled = confirmEnabled,
        isOnline = isOnline,
        onConfirm = onConfirm,
        onCancel = onCancel,
        tags = dialogTags,
    )
  }

  @Test
  fun confirmDialogShowsItsTitleMessageAndError() {
    setDialog(errorMessage = "Refused.")

    composeTestRule.onNodeWithText("Remove Maps?").assertIsDisplayed()
    composeTestRule.onNodeWithTag(dialogTags.message).assertTextEquals("Maps will be removed.")
    composeTestRule.onNodeWithText("Refused.").assertIsDisplayed()
    composeTestRule.onNodeWithTag(dialogTags.needsConnection).assertDoesNotExist()
  }

  @Test
  fun confirmAndCancelCallTheirOwnCallback() {
    val calls = mutableListOf<String>()
    setDialog(onConfirm = { calls += "confirm" }, onCancel = { calls += "cancel" })

    composeTestRule.onNodeWithTag(dialogTags.confirm).performClick()
    composeTestRule.onNodeWithTag(dialogTags.cancel).performClick()

    assertEquals(listOf("confirm", "cancel"), calls)
  }

  @Test
  fun whileInProgressBothButtonsAreDisabledAndAProgressIsShown() {
    setDialog(isInProgress = true, confirmEnabled = true)

    composeTestRule.onNodeWithTag(dialogTags.progress, useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag(dialogTags.confirm).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(dialogTags.cancel).assertIsNotEnabled()
  }

  @Test
  fun dismissingTheIdleDialogCancels() {
    var cancels = 0
    setDialog(onCancel = { cancels++ })

    Espresso.pressBack()
    composeTestRule.waitForIdle()

    assertEquals(1, cancels)
  }

  @Test
  fun theDialogCannotBeDismissedWhileInProgress() {
    var cancels = 0
    setDialog(isInProgress = true, onCancel = { cancels++ })

    Espresso.pressBack()
    composeTestRule.waitForIdle()

    assertEquals(0, cancels)
    composeTestRule.onNodeWithTag(dialogTags.dialog).assertIsDisplayed()
  }

  @Test
  fun offlineTheDialogSaysAConnectionIsNeeded() {
    setDialog(isOnline = false, confirmEnabled = false)

    composeTestRule.onNodeWithTag(dialogTags.needsConnection).assertIsDisplayed()
    composeTestRule.onNodeWithTag(dialogTags.confirm).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(dialogTags.cancel).assertIsEnabled()
  }

  private fun assertActions(edit: Int, remove: Int, visibility: Int) {
    composeTestRule
        .onAllNodesWithTag(C.Tag.workspaceEdit("maps"), useUnmergedTree = true)
        .assertCountEquals(edit)
    composeTestRule
        .onAllNodesWithTag(C.Tag.workspaceRemove("maps"), useUnmergedTree = true)
        .assertCountEquals(remove)
    composeTestRule
        .onAllNodesWithTag(C.Tag.workspaceVisibility("maps"), useUnmergedTree = true)
        .assertCountEquals(visibility)
  }

  private fun setCard(content: @Composable () -> Unit) {
    composeTestRule.setContent { SampleAppTheme { content() } }
  }
}
