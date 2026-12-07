// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import com.github.se.jdrnexus.model.group.MAX_STORED_RECENT_GROUPS
import com.github.se.jdrnexus.model.group.RecentGroupsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * [RecentGroupsRepository] in memory: like the real one, [observe] emits the user's list first and
 * again after each [open], and [open] puts the group first without a duplicate, keeping at most
 * [MAX_STORED_RECENT_GROUPS] ids. Set [observeFailure] to make [observe] fail.
 */
class FakeRecentGroupsRepository(initial: Map<String, List<String>> = emptyMap()) :
    RecentGroupsRepository {
  private val lists = MutableStateFlow(initial)

  /** When set, [observe] fails with it. */
  var observeFailure: Exception? = null

  override fun observe(userId: String): Flow<List<String>> = lists.map { all ->
    observeFailure?.let { throw it }
    all[userId].orEmpty()
  }

  override suspend fun open(userId: String, groupId: String) {
    lists.update { all ->
      val updated =
          (listOf(groupId) + all[userId].orEmpty().filter { it != groupId }).take(
              MAX_STORED_RECENT_GROUPS
          )
      all + (userId to updated)
    }
  }
}
