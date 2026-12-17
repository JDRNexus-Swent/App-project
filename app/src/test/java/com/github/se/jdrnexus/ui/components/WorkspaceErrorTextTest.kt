// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.workspace.WorkspaceError
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkspaceErrorTextTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun everyWorkspaceErrorShowsItsOwnSentence() {
    val shown = mutableMapOf<WorkspaceError, String>()

    composeTestRule.setContent { WorkspaceError.entries.forEach { shown[it] = it.text() } }
    composeTestRule.waitForIdle()

    assertEquals(SENTENCE_OF_EACH_ERROR, shown)
  }

  private companion object {
    /** The exact sentence the workspace screens show for each [WorkspaceError]. */
    val SENTENCE_OF_EACH_ERROR =
        mapOf(
            WorkspaceError.SIGNED_OUT to "You must be signed in.",
            WorkspaceError.NOT_MEMBER to "You are not a member of this group.",
            WorkspaceError.NOT_OWNER to "You cannot edit an item that you do not own.",
            WorkspaceError.FORBIDDEN to "You are not allowed to perform this operation.",
            WorkspaceError.WRONG_GROUP to "This item does not belong to the current group.",
            WorkspaceError.FOLDER_MISSING to "Folder not found.",
            WorkspaceError.NOT_FOLDER to "The requested item is not a folder.",
            WorkspaceError.FOLDER_FORBIDDEN to "You cannot access this folder.",
            WorkspaceError.WRONG_FOLDER to "This item is not in the current workspace folder.",
            WorkspaceError.ITEM_FORBIDDEN to "You cannot access this item.",
            WorkspaceError.MEMBERSHIP_LOST to "You are no longer a member of this group.",
            WorkspaceError.MEMBERSHIP_LOAD_FAILED to "Unable to verify group membership.",
            WorkspaceError.PERSONAL_FILES_LOAD_FAILED to "Unable to load personal files.",
            WorkspaceError.FOLDER_UNAVAILABLE to "This folder is no longer available.",
            WorkspaceError.CONTENTS_LOAD_FAILED to "Unable to load workspace.",
            WorkspaceError.WORKSPACE_LOAD_FAILED to "Unable to load the group workspace.",
            WorkspaceError.FOLDER_NAME_REQUIRED to "Folder name cannot be empty.",
            WorkspaceError.ITEM_ID_REQUIRED to "Item ID cannot be empty.",
            WorkspaceError.CANNOT_SHARE_GROUP_ROOT to "A group root cannot be added here.",
            WorkspaceError.CANNOT_SHARE_OTHER_OWNERS_ITEM to
                "You can only share items that you own.",
            WorkspaceError.ALREADY_SHARED to "This item is already in the group.",
            WorkspaceError.ITEM_MISSING to "Item not found.",
            WorkspaceError.ITEM_NAME_REQUIRED to "The item name cannot be blank.",
            WorkspaceError.ITEMS_LOAD_FAILED to "Unable to load items.",
            WorkspaceError.CREATE_FOLDER_FAILED to "Unable to create the folder.",
            WorkspaceError.SHARE_FAILED to "Unable to add this item to the group.",
            WorkspaceError.REMOVE_FAILED to "Unable to remove this item from the group.",
            WorkspaceError.EDIT_FAILED to "Unable to save this item.",
            WorkspaceError.VISIBILITY_FAILED to "Unable to change this item's visibility.",
            WorkspaceError.OFFLINE to "Needs a connection.",
            WorkspaceError.CANNOT_DELETE_GROUP_ROOT to "A group root cannot be deleted.",
            WorkspaceError.CANNOT_REMOVE_GROUP_ROOT to
                "A group root cannot be removed from its group.",
            WorkspaceError.CANNOT_ADD_GROUP_ROOT to "A group root cannot be added to a group.",
            WorkspaceError.CANNOT_HIDE_GROUP_ROOT to "A group root cannot be hidden.",
            WorkspaceError.NO_GROUP_PLACEMENT to "This item does not belong to the group.",
            WorkspaceError.DESTINATION_MISSING to "Destination folder not found.",
            WorkspaceError.DESTINATION_NOT_FOLDER to "The destination is not a folder.",
            WorkspaceError.DESTINATION_WRONG_GROUP to
                "The destination folder does not belong to the group.",
            WorkspaceError.PLACEMENT_MISSING to "Placement not found.",
            WorkspaceError.PARENT_HIDDEN to "Reveal the parent folder first.",
            WorkspaceError.HIDE_INCOMPLETE to
                "The folder is hidden, but some recently added items may still be visible. " +
                    "Try again.",
            WorkspaceError.REMOVAL_NOT_IN_GROUP to "The item is not in the group.",
            WorkspaceError.CHARACTER_SHEET_UNREADABLE to
                "Unable to rename: the character sheet cannot be read.",
            WorkspaceError.LORE_SHEET_UNREADABLE to
                "Unable to rename: the lore sheet cannot be read.",
            WorkspaceError.DELETE_ERROR to "Unable to delete the item.",
            WorkspaceError.DELETE_NOT_OWNER_ERROR to
                "You cannot delete an item that you do not own.",
            WorkspaceError.NOT_A_FOLDER_ERROR to "Only folders and images can be renamed here.",
            WorkspaceError.RENAME_ERROR to "Unable to rename this item.",
            WorkspaceError.CREATE_FILE_ERROR to "Unable to create the file.",
            WorkspaceError.DELETE_TOO_LARGE to "Too many items to delete at once (maximum 500).",
            WorkspaceError.UPDATE_TOO_LARGE to "Too many items to update at once (maximum 500).",
            WorkspaceError.ADD_TOO_LARGE to "Too many items to add at once (maximum 500).",
        )
  }
}
