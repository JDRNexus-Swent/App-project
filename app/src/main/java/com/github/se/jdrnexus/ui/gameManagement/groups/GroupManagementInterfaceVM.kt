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

/**
 * An image the Game Master may choose as the group's cover: an image file shared in the group and
 * visible to its players.
 *
 * @property fileId The id of the image file.
 * @property name The name of the image file.
 * @property url A download link to its picture, or null while it is being read or when it could not
 *   be read; the screen then shows a default picture.
 */
data class CoverImage(val fileId: String, val name: String, val url: String?)

/** Where the reading of the images offered as covers stands. */
enum class CoverImagesLoad {
  /** Not read yet. */
  LOADING,

  /** Read: [GroupManagementUiState.coverImages] holds them, possibly none. */
  LOADED,

  /** The group's files could not be read; opening the cover picker reads them again. */
  FAILED,
}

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

  /** Choosing or removing the cover failed; the group is unchanged. */
  COVER_FAILED,

  /**
   * Removing a player, leaving, deleting the group, saving the description or the cover was
   * refused, or stopped, because the device is offline. The group is unchanged.
   */
  NEEDS_CONNECTION,

  /**
   * The connection dropped after removing a player, leaving the group or changing the cover was
   * saved on the device: Firestore sends the change when the connection comes back, so it is shown
   * as done.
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
 * @property groupId The id of the group, which picks its default cover picture.
 * @property coverImages For the Game Master, the images of the group the cover may be chosen from,
 *   sorted by name; empty for a player, who cannot choose it.
 * @property coverImagesLoad Where the reading of [coverImages] stands.
 * @property currentCover The group's cover, when it is one of [coverImages]; null when the group
 *   has none, or its image was since deleted, hidden or removed from the group.
 * @property isCoverPickerOpen True while the Game Master's cover picker is open.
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
    val groupId: String = "",
    val coverImages: List<CoverImage> = emptyList(),
    val coverImagesLoad: CoverImagesLoad = CoverImagesLoad.LOADING,
    val currentCover: CoverImage? = null,
    val isCoverPickerOpen: Boolean = false,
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

  /**
   * Opens the cover picker, and reads the group's images again when they could not be read
   * ([CoverImagesLoad.FAILED]). Ignored when the user is not the Game Master or while another
   * action runs.
   */
  fun openCoverPicker()

  /**
   * Closes the cover picker and clears a failed save ([GroupManagementError.COVER_FAILED]). Ignored
   * while the cover is being saved.
   */
  fun closeCoverPicker()

  /**
   * Makes the image [fileId], one of [GroupManagementUiState.coverImages], the group's cover. On
   * success the picker closes; on failure it stays open with [GroupManagementError.COVER_FAILED].
   * Choosing the current cover only closes the picker. Ignored for any other id, while another
   * action runs, or when the user is not the Game Master.
   */
  fun chooseCover(fileId: String)

  /**
   * Removes the group's cover, so the default picture shows again. Like [chooseCover], the picker
   * closes on success. Ignored when there is no [GroupManagementUiState.currentCover].
   */
  fun removeCover()
}
