// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.workspace.WorkspaceError

@Composable
internal fun WorkspaceError.text(): String =
    stringResource(
        when (this) {
          WorkspaceError.SIGNED_OUT -> R.string.workspace_error_signed_out
          WorkspaceError.NOT_MEMBER -> R.string.workspace_error_not_member
          WorkspaceError.NOT_OWNER -> R.string.workspace_error_not_owner
          WorkspaceError.FORBIDDEN -> R.string.workspace_error_forbidden
          WorkspaceError.WRONG_GROUP -> R.string.workspace_error_wrong_group
          WorkspaceError.FOLDER_MISSING -> R.string.workspace_error_folder_missing
          WorkspaceError.NOT_FOLDER -> R.string.workspace_error_not_folder
          WorkspaceError.FOLDER_FORBIDDEN -> R.string.workspace_error_folder_forbidden
          WorkspaceError.WRONG_FOLDER -> R.string.workspace_error_wrong_folder
          WorkspaceError.ITEM_FORBIDDEN -> R.string.workspace_error_item_forbidden
          WorkspaceError.MEMBERSHIP_LOST -> R.string.workspace_error_membership_lost
          WorkspaceError.MEMBERSHIP_LOAD_FAILED -> R.string.workspace_error_membership_load_failed
          WorkspaceError.PERSONAL_FILES_LOAD_FAILED ->
              R.string.workspace_error_personal_files_load_failed
          WorkspaceError.FOLDER_UNAVAILABLE -> R.string.workspace_error_folder_unavailable
          WorkspaceError.CONTENTS_LOAD_FAILED -> R.string.workspace_error_contents_load_failed
          WorkspaceError.WORKSPACE_LOAD_FAILED -> R.string.workspace_error_workspace_load_failed
          WorkspaceError.FOLDER_NAME_REQUIRED -> R.string.workspace_error_folder_name_required
          WorkspaceError.ITEM_ID_REQUIRED -> R.string.workspace_error_item_id_required
          WorkspaceError.CANNOT_SHARE_GROUP_ROOT -> R.string.workspace_error_cannot_share_group_root
          WorkspaceError.CANNOT_SHARE_OTHER_OWNERS_ITEM ->
              R.string.workspace_error_cannot_share_other_owners_item
          WorkspaceError.ALREADY_SHARED -> R.string.workspace_error_already_shared
          WorkspaceError.ITEM_MISSING -> R.string.workspace_error_item_missing
          WorkspaceError.ITEM_NAME_REQUIRED -> R.string.workspace_error_item_name_required
          WorkspaceError.ITEMS_LOAD_FAILED -> R.string.workspace_error_items_load_failed
          WorkspaceError.CREATE_FOLDER_FAILED -> R.string.workspace_error_create_folder_failed
          WorkspaceError.SHARE_FAILED -> R.string.workspace_error_share_failed
          WorkspaceError.REMOVE_FAILED -> R.string.workspace_error_remove_failed
          WorkspaceError.EDIT_FAILED -> R.string.workspace_error_edit_failed
          WorkspaceError.VISIBILITY_FAILED -> R.string.workspace_error_visibility_failed
          WorkspaceError.OFFLINE -> R.string.workspace_error_offline
          WorkspaceError.CANNOT_DELETE_GROUP_ROOT ->
              R.string.workspace_error_cannot_delete_group_root
          WorkspaceError.CANNOT_REMOVE_GROUP_ROOT ->
              R.string.workspace_error_cannot_remove_group_root
          WorkspaceError.CANNOT_ADD_GROUP_ROOT -> R.string.workspace_error_cannot_add_group_root
          WorkspaceError.CANNOT_HIDE_GROUP_ROOT -> R.string.workspace_error_cannot_hide_group_root
          WorkspaceError.NO_GROUP_PLACEMENT -> R.string.workspace_error_no_group_placement
          WorkspaceError.DESTINATION_MISSING -> R.string.workspace_error_destination_missing
          WorkspaceError.DESTINATION_NOT_FOLDER -> R.string.workspace_error_destination_not_folder
          WorkspaceError.DESTINATION_WRONG_GROUP -> R.string.workspace_error_destination_wrong_group
          WorkspaceError.PLACEMENT_MISSING -> R.string.workspace_error_placement_missing
          WorkspaceError.PARENT_HIDDEN -> R.string.workspace_error_parent_hidden
          WorkspaceError.HIDE_INCOMPLETE -> R.string.workspace_error_hide_incomplete
          WorkspaceError.REMOVAL_NOT_IN_GROUP -> R.string.workspace_error_removal_not_in_group
          WorkspaceError.CHARACTER_SHEET_UNREADABLE ->
              R.string.workspace_error_character_sheet_unreadable
          WorkspaceError.LORE_SHEET_UNREADABLE -> R.string.workspace_error_lore_sheet_unreadable
          WorkspaceError.DELETE_ERROR -> R.string.workspace_error_delete_error
          WorkspaceError.DELETE_NOT_OWNER_ERROR -> R.string.workspace_error_delete_not_owner_error
          WorkspaceError.NOT_A_FOLDER_ERROR -> R.string.workspace_error_not_a_folder_error
          WorkspaceError.RENAME_ERROR -> R.string.workspace_error_rename_error
          WorkspaceError.CREATE_FILE_ERROR -> R.string.workspace_error_create_file_error
          WorkspaceError.DELETE_TOO_LARGE -> R.string.workspace_error_delete_too_large
          WorkspaceError.UPDATE_TOO_LARGE -> R.string.workspace_error_update_too_large
          WorkspaceError.ADD_TOO_LARGE -> R.string.workspace_error_add_too_large
        }
    )
