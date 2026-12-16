// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.notification

import java.util.Date

/** Events that can be presented to a user as an application notification. */
enum class NotificationType {
  /** An invitation to join a campaign group. */
  GROUP_INVITATION,
  /**
   * A membership change for a campaign, stored with its [Notification.title] and
   * [Notification.message]. Joins stored before [PLAYER_JOINED] existed have this type.
   */
  MEMBERSHIP_CHANGE,
  /**
   * A player joined a campaign group. It stores [Notification.groupName] and
   * [Notification.playerName] instead of a title and message, so the screen that shows it writes
   * the text in the reader's language.
   */
  PLAYER_JOINED,
  /** A change to campaign content or campaign status. */
  CAMPAIGN_UPDATE,
  /** A reminder of a group's next session, one hour before it starts. */
  SESSION_REMINDER,
}

/**
 * A notification persisted for exactly one authenticated user.
 *
 * @property title Text shown as the notification's title; empty for
 *   [NotificationType.PLAYER_JOINED].
 * @property message Text shown under the title; empty for [NotificationType.PLAYER_JOINED].
 * @property groupName For [NotificationType.PLAYER_JOINED], the name of the group joined, at most
 *   [MAX_NAME_LENGTH] characters; empty for the other types.
 * @property playerName For [NotificationType.PLAYER_JOINED], the name of the player who joined, at
 *   most [MAX_NAME_LENGTH] characters, or empty when the player has no name; empty for the other
 *   types.
 */
data class Notification(
    val id: String = "",
    val userId: String = "",
    val senderId: String = "",
    val type: NotificationType = NotificationType.CAMPAIGN_UPDATE,
    val title: String = "",
    val message: String = "",
    val groupId: String? = null,
    val groupName: String = "",
    val playerName: String = "",
    val createdAt: Date? = null,
    val isRead: Boolean = false,
) {
  companion object {
    /** Longest [groupName] and [playerName] the Firestore rules accept. */
    const val MAX_NAME_LENGTH = 100
  }
}
