// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.personalSpace

import com.google.firebase.firestore.FieldValue

/*
 * Writes on the placements of a document, shared by WorkspaceRepositoryFirestore and
 * GroupRepositoryFirestore. The security rules accept a write on another user's document only when
 * it has exactly this shape (DATA_ARCHITECTURE.md §7.5), so both repositories build it here.
 */

/** Most writes a Firestore `WriteBatch` accepts. A cascade above it is refused, never split. */
internal const val MAX_BATCH_WRITES = 500

internal const val FIELD_PLACEMENTS = "placements"
internal const val FIELD_SHARED_GROUPS_IDS = "sharedGroupsIds"

/**
 * Targeted write that unshares a file from [groupId]: it deletes that group's placement and removes
 * the group from `sharedGroupsIds` in the same update, and leaves every other field (including the
 * placements of other groups) untouched.
 */
internal fun removePlacementUpdate(groupId: String): Map<String, Any> =
    mapOf(
        "$FIELD_PLACEMENTS.$groupId" to FieldValue.delete(),
        FIELD_SHARED_GROUPS_IDS to FieldValue.arrayRemove(groupId),
    )

/** Targeted write that adds a file to [groupId]: its placement and the group in the list. */
internal fun addPlacementUpdate(
    groupId: String,
    folderId: String,
    isHidden: Boolean,
): Map<String, Any> =
    mapOf(
        "$FIELD_PLACEMENTS.$groupId" to mapOf("folderId" to folderId, "isHidden" to isHidden),
        FIELD_SHARED_GROUPS_IDS to FieldValue.arrayUnion(groupId),
    )
