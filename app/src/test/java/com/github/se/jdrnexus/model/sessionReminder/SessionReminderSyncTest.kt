// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.sessionReminder

import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.utils.FakeAuthRepository
import com.github.se.jdrnexus.utils.FakePlannedSessionRepository
import com.github.se.jdrnexus.utils.FakeUserGroupsRepository
import com.github.se.jdrnexus.utils.RecordingSessionReminderScheduler
import com.github.se.jdrnexus.utils.plannedSession
import java.time.Duration
import java.time.LocalDateTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Which sessions [SessionReminderSync] passes to the scheduler, and when it cancels them all. */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionReminderSyncTest {

  private companion object {
    val NOW: LocalDateTime = LocalDateTime.of(2026, 12, 12, 17, 0)

    /** Start of every planned session: after [NOW], so the fake repository shows it. */
    val SESSION_TIME: LocalDateTime = NOW.plusDays(1)

    /** How far `aMovedSessionIsSyncedAgain` pushes the session back. */
    val SESSION_MOVE: Duration = Duration.ofHours(1)

    val USER = AuthUser(uid = "player-1", email = null, username = null)
    val OTHER_USER = AuthUser(uid = "player-2", email = null, username = null)
    val GROUP = CampaignGroup(id = "group-1")
    val OTHER_GROUP = CampaignGroup(id = "group-2")
  }

  private val auth = FakeAuthRepository(USER)
  private val groups =
      FakeUserGroupsRepository(
          mapOf(USER.uid to listOf(GROUP), OTHER_USER.uid to listOf(OTHER_GROUP))
      )
  private val sessions = FakePlannedSessionRepository(now = { NOW })
  private val scheduler = RecordingSessionReminderScheduler()
  private val sync = SessionReminderSync(auth, groups, sessions, scheduler)

  /** Starts [SessionReminderSync.run] for the whole test, and lets it sync once. */
  private fun TestScope.startSync() {
    backgroundScope.launch { sync.run() }
    runCurrent()
  }

  /** The Game Master of [groupId] plans its next session at [dateTime]. */
  private suspend fun plan(groupId: String, dateTime: LocalDateTime = SESSION_TIME) =
      sessions.saveNextSession(plannedSession(groupId = groupId, dateTime = dateTime)).getOrThrow()

  /** The last sync, as (user id, ids of the groups whose session was passed). */
  private fun lastSync() =
      scheduler.syncs.last().let { (user, list) -> user to list.map { it.groupId } }

  @Test
  fun syncsTheNextSessionsOfTheSignedInUsersGroups() = runTest {
    plan(GROUP.id)
    plan(OTHER_GROUP.id)

    startSync()

    assertEquals(USER.uid to listOf(GROUP.id), lastSync())
  }

  @Test
  fun aMovedSessionIsSyncedAgain() = runTest {
    plan(GROUP.id)
    startSync()

    plan(GROUP.id, SESSION_TIME + SESSION_MOVE)
    runCurrent()

    assertEquals(SESSION_TIME + SESSION_MOVE, scheduler.syncs.last().second.single().dateTime)
  }

  @Test
  fun joiningAGroupAddsItsSession() = runTest {
    plan(GROUP.id)
    plan(OTHER_GROUP.id)
    startSync()

    groups.groupsOf.value = mapOf(USER.uid to listOf(GROUP, OTHER_GROUP))
    runCurrent()

    assertEquals(USER.uid to listOf(GROUP.id, OTHER_GROUP.id), lastSync())
  }

  @Test
  fun signingOutCancelsEveryReminder() = runTest {
    plan(GROUP.id)
    startSync()
    val syncsBefore = scheduler.syncs.size

    auth.currentUser.value = null
    runCurrent()

    assertEquals(1, scheduler.cancelAllCalls)
    assertEquals(syncsBefore, scheduler.syncs.size)
  }

  @Test
  fun anotherAccountGetsItsOwnSessions() = runTest {
    plan(GROUP.id)
    plan(OTHER_GROUP.id)
    startSync()

    auth.currentUser.value = OTHER_USER
    runCurrent()

    assertEquals(OTHER_USER.uid to listOf(OTHER_GROUP.id), lastSync())
  }

  @Test
  fun aReadFailureDoesNotStopTheSync() = runTest {
    groups.failure = IllegalStateException("offline")
    startSync()

    auth.currentUser.value = null
    runCurrent()

    assertEquals(1, scheduler.cancelAllCalls)
  }
}
