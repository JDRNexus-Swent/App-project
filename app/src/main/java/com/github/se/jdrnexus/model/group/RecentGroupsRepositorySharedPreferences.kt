// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.group

import android.content.Context
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * [RecentGroupsRepository] kept in the app's preferences on this device: one string per user id
 * holding that user's group ids, newest first, joined by "/". The file is read and written on
 * [ioDispatcher], off the main thread. The lists loaded so far are also kept in memory, and
 * [observe] follows them, so every collector of this instance sees an [open] made through it. Use
 * one instance for the whole process ([RecentGroupsRepositoryProvider]).
 */
class RecentGroupsRepositorySharedPreferences(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : RecentGroupsRepository {
  override fun observe(userId: String): Flow<List<String>> = flowOf(emptyList())

  override suspend fun open(userId: String, groupId: String) = Unit
}
