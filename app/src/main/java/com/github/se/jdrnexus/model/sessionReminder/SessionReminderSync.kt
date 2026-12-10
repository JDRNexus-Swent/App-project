// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.sessionReminder

import android.util.Log
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.group.GroupRepository
import com.github.se.jdrnexus.model.plannedSession.PlannedSession
import com.github.se.jdrnexus.model.plannedSession.PlannedSessionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/**
 * Keeps the session reminders in step with the next sessions of the signed-in user's groups: every
 * change (a session planned, moved or cancelled, a group joined or left) is passed to [scheduler],
 * and signing out cancels every reminder.
 */
class SessionReminderSync(
    private val authRepository: AuthRepository,
    private val groupRepository: GroupRepository,
    private val plannedSessionRepository: PlannedSessionRepository,
    private val scheduler: SessionReminderScheduler,
) {

  /**
   * Syncs now and after every change, until cancelled. If the groups or sessions can't be read,
   * that user's syncing stops until the next sign-in or the next call. It never throws: an error
   * here would crash the app.
   */
  suspend fun run() {
    authRepository.authState
        .map { it?.uid }
        .distinctUntilChanged()
        .collectLatest { userId ->
          if (userId == null) {
            scheduler.cancelAll()
          } else {
            nextSessionsOf(userId)
                .catch { e -> Log.w(TAG, "Unable to sync the session reminders", e) }
                .collect { sessions -> scheduler.sync(userId, sessions) }
          }
        }
  }

  /** Changing a group's name or members re-reads nothing: only a change in which groups counts. */
  @OptIn(ExperimentalCoroutinesApi::class)
  private fun nextSessionsOf(userId: String): Flow<List<PlannedSession>> =
      groupRepository
          .getUserGroups(userId)
          .map { groups -> groups.map(CampaignGroup::id).sorted() }
          .distinctUntilChanged()
          .flatMapLatest(plannedSessionRepository::observeNextSessions)

  private companion object {
    const val TAG = "SessionReminderSync"
  }
}
