// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import com.github.se.jdrnexus.model.plannedSession.PlannedSession
import com.github.se.jdrnexus.model.plannedSession.PlannedSessionError
import com.github.se.jdrnexus.model.plannedSession.PlannedSessionException
import com.github.se.jdrnexus.model.plannedSession.PlannedSessionRepository
import java.time.LocalDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * The names a [PlannedSessionRepository] reads from the group and its Game Master, which the fake
 * stores on each saved session.
 *
 * @property groupName Becomes [PlannedSession.groupName].
 * @property gameMasterName Becomes [PlannedSession.gameMasterName].
 */
data class SessionNames(val groupName: String, val gameMasterName: String)

/**
 * In-memory [PlannedSessionRepository] shared by the session planning screen and the Map tests.
 * Like the real one, it validates before saving, keeps one session per group, and hides sessions
 * whose start has passed (per [now]). That time is checked when a value is emitted, so a session
 * that starts while it is observed stays until the next change.
 *
 * Set [failWith] to make the next save or cancel fail with that error, and [observeFailure] to make
 * the flows fail, and [deniedGroups] to make some groups unreadable; [namesOf] maps a group id to
 * the group and Game Master names the real repository would read.
 */
class FakePlannedSessionRepository(
    private val now: () -> LocalDateTime = { LocalDateTime.now() },
    private val namesOf: Map<String, SessionNames> = emptyMap(),
) : PlannedSessionRepository {

  private val sessions = MutableStateFlow<Map<String, PlannedSession>>(emptyMap())

  var failWith: PlannedSessionError? = null

  /**
   * When set, the flows end with this error, as when the user leaves the group or signs out. It
   * applies the next time an observe flow emits: when a flow starts being collected, or when the
   * stored sessions next change. An observer already collecting is not notified when it is set.
   */
  var observeFailure: PlannedSessionError? = null

  /**
   * Group ids the user cannot read, as after leaving them. [observeNextSession] of such an id ends
   * with [PlannedSessionError.PERMISSION_DENIED]; [observeNextSessions] leaves it out and still
   * emits the other groups. Read at each emission: an observer already collecting is not notified
   * when it is set, and unlike the real repository, a group removed from it shows again at the next
   * change.
   */
  var deniedGroups: Set<String> = emptySet()
  var saveCalls = 0
  var cancelCalls = 0

  override fun observeNextSession(groupId: String): Flow<PlannedSession?> = sessions.map { all ->
    observeFailure?.let { throw PlannedSessionException(it) }
    if (groupId in deniedGroups)
        throw PlannedSessionException(PlannedSessionError.PERMISSION_DENIED)
    all[groupId]?.takeIf { it.dateTime.isAfter(now()) }
  }

  override fun observeNextSessions(groupIds: List<String>): Flow<List<PlannedSession>> =
      sessions.map { all ->
        observeFailure?.let { throw PlannedSessionException(it) }
        groupIds
            .filter { it !in deniedGroups }
            .mapNotNull { id -> all[id]?.takeIf { it.dateTime.isAfter(now()) } }
      }

  override suspend fun saveNextSession(session: PlannedSession): Result<Unit> {
    saveCalls++
    failure()?.let {
      return it
    }
    session.validate().onFailure {
      return Result.failure(it)
    }
    val names = namesOf[session.groupId] ?: SessionNames("", "")
    val stored = session.copy(groupName = names.groupName, gameMasterName = names.gameMasterName)
    sessions.value = sessions.value + (session.groupId to stored)
    return Result.success(Unit)
  }

  override suspend fun cancelNextSession(groupId: String): Result<Unit> {
    cancelCalls++
    failure()?.let {
      return it
    }
    sessions.value = sessions.value - groupId
    return Result.success(Unit)
  }

  private fun failure(): Result<Unit>? = failWith?.let {
    failWith = null
    Result.failure(PlannedSessionException(it))
  }
}
