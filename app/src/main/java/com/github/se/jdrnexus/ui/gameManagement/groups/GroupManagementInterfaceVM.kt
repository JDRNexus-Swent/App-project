// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.groups

import kotlinx.coroutines.flow.StateFlow

/**
 * One member of a campaign group, as shown by the group management screen.
 *
 * @property uid The member's user id.
 * @property name The member's username, or null when it is not known; the screen then shows a
 *   neutral label made from [uid].
 * @property pictureUrl The URL of the member's profile picture, or "" when they have none.
 * @property isGameMaster Whether the member is the group's Game Master, who cannot be removed.
 */
data class GroupMember(
    val uid: String,
    val name: String?,
    val pictureUrl: String,
    val isGameMaster: Boolean,
)

/** A failure the group management screen reports; the screen picks the matching text. */
enum class GroupManagementError {
  /** The group could not be read. */
  LOAD_FAILED,

  /** Removing a player failed; the group is unchanged. */
  REMOVE_FAILED,

  /** Deleting the group failed; the group is unchanged. */
  DELETE_FAILED,

  /** Leaving the group failed; the player is still a member. */
  LEAVE_FAILED,

  /**
   * Removing a player, leaving or deleting the group was refused: too many documents would change
   * at once. The group is unchanged.
   */
  TOO_MANY_DOCUMENTS,

  /** Saving the description failed; the group is unchanged. */
  EDIT_FAILED,

  /**
   * Removing a player, leaving, deleting the group or saving the description was refused, or
   * stopped, because the device is offline. The group is unchanged.
   */
  NEEDS_CONNECTION,

  /**
   * The connection dropped after removing a player, leaving or deleting the group was saved on the
   * device: Firestore sends the change when the connection comes back, so it is shown as done.
   */
  FINISHES_ONLINE,
}

/**
 * State of the group management screen.
 *
 * @property groupName The name of the group.
 * @property members The Game Master first, then the players.
 * @property isLoading True until the group and its members' profiles are read for the first time.
 * @property canManage True when the signed-in user is the Game Master of the group.
 * @property canLeave True when the signed-in user is a player of the group, who may leave it.
 * @property isWorking True while a removal, a departure, the deletion of the group or the saving of
 *   its description is running.
 * @property error The last failure, cleared when the next action starts.
 * @property isGroupDeleted True once the group no longer exists; the screen then leaves.
 * @property hasLeft True once the signed-in player has left the group; the screen then leaves.
 * @property descriptionDraft The description being edited, or null when the edit dialog is closed.
 */
data class GroupManagementUiState(
    val groupName: String = "",
    val members: List<GroupMember> = emptyList(),
    val isLoading: Boolean = true,
    val canManage: Boolean = false,
    val canLeave: Boolean = false,
    val isWorking: Boolean = false,
    val error: GroupManagementError? = null,
    val isGroupDeleted: Boolean = false,
    val hasLeft: Boolean = false,
    val descriptionDraft: String? = null,
)

/** What the group management screen needs from its ViewModel. */
interface GroupManagementInterfaceVM {
  /** The current state of the screen. */
  val uiState: StateFlow<GroupManagementUiState>

  /** Whether the device is online; removing a player, leaving and deleting the group need it. */
  val isOnline: StateFlow<Boolean>

  /**
   * Removes the player [uid] from the group. Ignored while another action runs, when the user is
   * not the Game Master, or when [uid] is the Game Master or not a player of the group.
   */
  fun removeMember(uid: String)

  /** Deletes the whole group. Ignored while another action runs or when the user is not the GM. */
  fun deleteGroup()

  /**
   * Removes the signed-in player from the group; their documents leave it and stay in their
   * personal space. Ignored while another action runs or when the user cannot leave (see
   * [GroupManagementUiState.canLeave]).
   */
  fun leaveGroup()

  /**
   * Follows the group again after it could not be read ([GroupManagementError.LOAD_FAILED]).
   * Ignored while the group is still followed.
   */
  fun retry()

  /**
   * Opens the edit dialog with the group's current description. Ignored when the user is not the
   * Game Master or while another action runs.
   */
  fun openDescriptionEditor()

  /** Replaces the description being edited by [text], cut to the maximum length. */
  fun onDescriptionChange(text: String)

  /**
   * Closes the edit dialog and clears a failed save ([GroupManagementError.EDIT_FAILED]). Ignored
   * while the description is being saved.
   */
  fun closeDescriptionEditor()

  /**
   * Saves the description being edited, trimmed. On success the dialog closes; on failure it stays
   * open with the text and [GroupManagementError.EDIT_FAILED]. Ignored while another action runs.
   */
  fun saveDescription()
}
