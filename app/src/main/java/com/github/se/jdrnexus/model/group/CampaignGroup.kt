// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.group

/**
 * Represents a shared campaign group in JDRNexus.
 *
 * This class acts as the central hub for a campaign, providing a dedicated shared workspace for all
 * participants. It manages the metadata of the group, tracks the Game Master (admin), and holds the
 * list of players to enable real-time synchronization across their devices.
 */
data class CampaignGroup(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val gameMasterId: String = "",
    val participantIds: List<String> = emptyList(),

    // might be interesting to add longitude latitude here when we will do the map
) {
  /**
   * Converts the [CampaignGroup] object into a Map for safe Firestore updates. The [id] is
   * deliberately excluded to prevent accidental overwrites of the document's reference key.
   *
   * @return A map containing the updatable fields of the campaign group.
   */
  fun toMap(): Map<String, Any?> {
    return mapOf(
        "name" to name,
        "description" to description,
        "gameMasterId" to gameMasterId,
        "participantIds" to participantIds,
    )
  }

  companion object {
    /**
     * Longest description, in characters. The `campaign_groups` and `map_sessions` rules in
     * `firestore.rules` apply the same limit.
     */
    const val MAX_DESCRIPTION_LENGTH = 500
  }
}
