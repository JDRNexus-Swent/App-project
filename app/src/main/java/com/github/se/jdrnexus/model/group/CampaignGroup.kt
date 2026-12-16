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
    /**
     * Id of the image file (`documents/{id}`, type IMAGE) the Game Master chose as the group's
     * cover, or "" for none. Written only by [GroupRepository.setCoverImage]. The image may since
     * have been deleted, hidden or removed from the group: readers check it before showing it.
     */
    val coverImageId: String = "",
) {
  /**
   * The fields the Game Master may update: its name and description, as a Map for Firestore. The
   * [id] (the document's key), [gameMasterId], [participantIds] and [coverImageId] are left out, so
   * an update never overwrites a member added or removed, or a cover chosen, since the group was
   * read.
   *
   * @return A map containing the updatable fields of the campaign group.
   */
  fun toMap(): Map<String, Any?> {
    return mapOf(
        "name" to name,
        "description" to description,
    )
  }

  companion object {
    /**
     * Longest group name, in characters. The create dialog and the `campaign_groups` create rule in
     * `firestore.rules` apply it, but not the edit rule: groups created before it may hold longer
     * names, which stay editable and which the screens cut when they show them.
     */
    const val MAX_NAME_LENGTH = 50

    /**
     * Longest description, in characters. The `campaign_groups` and `map_sessions` rules in
     * `firestore.rules` apply the same limit.
     */
    const val MAX_DESCRIPTION_LENGTH = 500
  }
}
