// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.group

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** Name of the preferences file where [RecentGroupsRepositorySharedPreferences] keeps its lists. */
private const val RECENT_GROUPS_PREFERENCES_NAME = "recent_groups"

/** Separates the ids in a stored list; a Firestore document id never contains it. */
private const val ID_SEPARATOR = "/"

/**
 * [RecentGroupsRepository] kept in the app's preferences on this device: one string per user id
 * holding that user's group ids, newest first, joined by "/". The file is read and written on
 * [ioDispatcher], off the main thread. Collectors follow changes to the same preferences file,
 * including writes made through a different repository instance.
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

  override fun observe(userId: String): Flow<List<String>> = callbackFlow {
    val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
      if (key == userId || key == null) trySend(Unit)
    }
    preferences.registerOnSharedPreferenceChangeListener(listener)
    trySend(Unit)
    awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
  }
      .conflate()
      .map { read(userId) }
      .distinctUntilChanged()
      .flowOn(ioDispatcher)

  override suspend fun open(userId: String, groupId: String) {
    withContext(ioDispatcher) {
      synchronized(writeLock) {
        val updated = read(userId).withOpened(groupId)
        preferences.edit { putString(userId, updated.joinToString(ID_SEPARATOR)) }
      }
    }
  }

  private companion object {
    // SharedPreferences protects individual operations. The read and write must stay together.
    val writeLock = Any()
  }

  /** The stored ids of [userId], newest first; empty when nothing is stored. */
  private fun read(userId: String): List<String> =
      preferences.getString(userId, null).orEmpty().split(ID_SEPARATOR).filter(String::isNotEmpty)
}
