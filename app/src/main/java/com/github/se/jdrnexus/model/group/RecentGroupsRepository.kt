// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.group

import kotlinx.coroutines.flow.Flow

/**
 * History size per account. Keeping more IDs than Home shows lets it skip groups the user left
 * and still fill the visible list with previously opened groups.
 */
const val MAX_STORED_RECENT_GROUPS = 10

/**
 * Remembers, for each user, the groups they opened most recently, so Home can list them. The
 * remembered ids are not checked against the groups the user belongs to: a caller hides the ones
 * that are no longer in the user's groups.
 */
interface RecentGroupsRepository {
  /**
   * The ids of the groups [userId] opened, newest first, at most [MAX_STORED_RECENT_GROUPS]. Emits
   * the remembered list first (empty when none), then follows changes for that user.
   */
  fun observe(userId: String): Flow<List<String>>

  /**
   * Records that [userId] opened [groupId]: it becomes the newest id and its older copy, if any, is
   * dropped. The oldest ids beyond [MAX_STORED_RECENT_GROUPS] are forgotten.
   */
  suspend fun open(userId: String, groupId: String)
}

/**
 * This list with [groupId] first, its older copy dropped, and at most [MAX_STORED_RECENT_GROUPS].
 */
internal fun List<String>.withOpened(groupId: String): List<String> =
    (listOf(groupId) + filter { it != groupId }).take(MAX_STORED_RECENT_GROUPS)
