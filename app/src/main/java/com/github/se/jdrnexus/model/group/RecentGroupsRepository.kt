// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.group

import kotlinx.coroutines.flow.Flow

/** How many opened groups a [RecentGroupsRepository] remembers for each user. */
const val MAX_STORED_RECENT_GROUPS = 10

/**
 * Remembers, for each user, the groups they opened most recently, so Home can list them. The
 * remembered ids are not checked against the groups the user belongs to: a caller hides the ones
 * that are no longer in the user's groups.
 */
interface RecentGroupsRepository {
  /**
   * The ids of the groups [userId] opened, newest first, at most [MAX_STORED_RECENT_GROUPS]. Emits
   * the remembered list first (empty when none) and again after each [open] for that user.
   */
  fun observe(userId: String): Flow<List<String>>

  /**
   * Records that [userId] opened [groupId]: it becomes the newest id and its older copy, if any, is
   * dropped. The oldest ids beyond [MAX_STORED_RECENT_GROUPS] are forgotten.
   */
  suspend fun open(userId: String, groupId: String)
}
