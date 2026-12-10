// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.help

import android.content.Context
import androidx.core.content.edit
import com.github.se.jdrnexus.model.authentication.AuthRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Name of the preferences file where [HelpSeenRepositorySharedPreferences] keeps its records. */
internal const val HELP_SEEN_PREFERENCES_NAME = "help_seen"

/**
 * [HelpSeenRepository] kept in the app's preferences on this device: one boolean per account and
 * topic, so each account signed in on the device gets its own first visit. The account is the one
 * [authRepository] reports when a function is called. While nobody is signed in, every help counts
 * as seen and nothing is recorded. The file is read and written on [ioDispatcher], off the main
 * thread.
 */
class HelpSeenRepositorySharedPreferences(
    context: Context,
    private val authRepository: AuthRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : HelpSeenRepository {
  private val preferences =
      context.applicationContext.getSharedPreferences(
          HELP_SEEN_PREFERENCES_NAME,
          Context.MODE_PRIVATE,
      )

  override suspend fun hasSeen(topic: String): Boolean {
    val key = keyOf(topic) ?: return true
    return withContext(ioDispatcher) { preferences.getBoolean(key, false) }
  }

  override suspend fun markSeen(topic: String) {
    val key = keyOf(topic) ?: return
    withContext(ioDispatcher) { preferences.edit { putBoolean(key, true) } }
  }

  /** The key of [topic]'s record for the signed-in account, or null when nobody is signed in. */
  private suspend fun keyOf(topic: String): String? =
      authRepository.authState.first()?.let { user -> "${user.uid}/$topic" }
}
