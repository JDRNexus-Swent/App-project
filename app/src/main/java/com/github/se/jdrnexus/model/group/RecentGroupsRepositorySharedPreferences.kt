// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.group

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** Name of the preferences file where [RecentGroupsRepositorySharedPreferences] keeps its lists. */
private const val RECENT_GROUPS_PREFERENCES_NAME = "recent_groups"

/** Separates the ids in a stored list; a Firestore document id never contains it. */
private const val ID_SEPARATOR = "/"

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
  private val preferences =
      context.applicationContext.getSharedPreferences(
          RECENT_GROUPS_PREFERENCES_NAME,
          Context.MODE_PRIVATE,
      )

  /** The lists read or written so far, by user id; changed only while holding [lock]. */
  private val lists = MutableStateFlow<Map<String, List<String>>>(emptyMap())
  private val lock = Any()

  override fun observe(userId: String): Flow<List<String>> = flow {
    withContext(ioDispatcher) {
      synchronized(lock) {
        if (userId !in lists.value) lists.update { it + (userId to read(userId)) }
      }
    }
    emitAll(lists.map { it.getValue(userId) }.distinctUntilChanged())
  }

  override suspend fun open(userId: String, groupId: String) {
    withContext(ioDispatcher) {
      synchronized(lock) {
        // Reads the file when this user's list was not loaded yet, so it is extended, not replaced.
        val current = lists.value[userId] ?: read(userId)
        val updated =
            (listOf(groupId) + current.filter { it != groupId }).take(MAX_STORED_RECENT_GROUPS)
        preferences.edit { putString(userId, updated.joinToString(ID_SEPARATOR)) }
        lists.update { it + (userId to updated) }
      }
    }
  }

  /** The stored ids of [userId], newest first; empty when nothing is stored. */
  private fun read(userId: String): List<String> =
      preferences.getString(userId, null).orEmpty().split(ID_SEPARATOR).filter(String::isNotEmpty)
}
