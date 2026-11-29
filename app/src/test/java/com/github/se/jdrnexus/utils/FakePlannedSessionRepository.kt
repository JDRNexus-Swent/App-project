// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import com.github.se.jdrnexus.model.session.PlannedSession
import com.github.se.jdrnexus.model.session.PlannedSessionError
import com.github.se.jdrnexus.model.session.PlannedSessionException
import com.github.se.jdrnexus.model.session.PlannedSessionRepository
import java.time.LocalDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * In-memory [PlannedSessionRepository] shared by the session planning screen and the Map tests.
 * Like the real one, it validates before saving, hides sessions whose start has passed (per [now]),
 * and keeps one session per group.
 *
 * Set [failWith] to make the next save or cancel fail with that error, and [observeFailure] to make
 * the flows fail; [gameMasterOf] maps a group id to the names the real repository would read.
 */
class FakePlannedSessionRepository(
    private val now: () -> LocalDateTime = { LocalDateTime.now() },
    private val gameMasterOf: Map<String, Pair<String, String>> = emptyMap(),
) : PlannedSessionRepository {

  private val sessions = MutableStateFlow<Map<String, PlannedSession>>(emptyMap())

  var failWith: PlannedSessionError? = null

  /** When set, the flows end with this error, as when the user leaves the group or signs out. */
  var observeFailure: PlannedSessionError? = null
  var saveCalls = 0
  var cancelCalls = 0

  override fun observeNextSession(groupId: String): Flow<PlannedSession?> = sessions.map { all ->
    observeFailure?.let { throw PlannedSessionException(it) }
    all[groupId]?.takeIf { it.dateTime.isAfter(now()) }
  }

  override fun observeNextSessions(groupIds: List<String>): Flow<List<PlannedSession>> =
      sessions.map { all ->
        observeFailure?.let { throw PlannedSessionException(it) }
        groupIds.mapNotNull { id -> all[id]?.takeIf { it.dateTime.isAfter(now()) } }
      }

  override suspend fun saveNextSession(session: PlannedSession): Result<Unit> {
    saveCalls++
    failure()?.let {
      return it
    }
    session.validate().onFailure {
      return Result.failure(it)
    }
    val (groupName, gameMasterName) = gameMasterOf[session.groupId] ?: ("" to "")
    val stored = session.copy(groupName = groupName, gameMasterName = gameMasterName)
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
