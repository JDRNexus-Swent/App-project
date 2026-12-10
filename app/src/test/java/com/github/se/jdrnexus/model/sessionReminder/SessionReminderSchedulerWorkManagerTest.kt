// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.sessionReminder

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.github.se.jdrnexus.utils.plannedSession
import java.time.Duration
import java.time.LocalDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Which reminder jobs [SessionReminderSchedulerWorkManager] schedules, moves and cancels, on the
 * test WorkManager. Its jobs run a worker that only records the reminder it would show: how the
 * reminder is shown is tested with [SessionReminderWorker].
 */
@RunWith(RobolectricTestRunner::class)
class SessionReminderSchedulerWorkManagerTest {

  private companion object {
    const val USER_ID = "player-1"
    const val OTHER_USER_ID = "player-2"
    const val GROUP_ID = "group-1"
    const val OTHER_GROUP_ID = "group-2"

    /** "Now" for every test: 17:00. */
    val NOW: LocalDateTime = LocalDateTime.of(2026, 12, 12, 17, 0)

    /** Delay from [NOW] to the default session's reminder. */
    val DELAY_TO_REMINDER: Duration = Duration.ofHours(2)

    /** The default session: its reminder is due [DELAY_TO_REMINDER] after [NOW]. */
    val SESSION_TIME: LocalDateTime =
        NOW + DELAY_TO_REMINDER + SessionReminderScheduler.REMINDER_LEAD_TIME

    /** A session starting in less than the lead time: its reminder is already due at [NOW]. */
    val SOON_SESSION_TIME: LocalDateTime = NOW.plusMinutes(30)

    /** How far the moved session is pushed back, in `changingTheSessionTimeMovesTheReminder`. */
    val SESSION_MOVE: Duration = Duration.ofHours(1)

    /** Where the session first takes place. */
    const val PLACE = "Lausanne"

    /** Where the moved session takes place. */
    const val MOVED_PLACE = "Geneva"

    /** The group's name once renamed. */
    const val NEW_GROUP_NAME = "The Drowned Crown"
  }

  /** Builds workers that succeed without showing anything, and records what each would show. */
  private class RecordingWorkerFactory : WorkerFactory() {
    val shown = mutableListOf<SessionReminder?>()

    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker {
      shown += SessionReminder.from(workerParameters.inputData)
      return object : Worker(appContext, workerParameters) {
        override fun doWork() = Result.success()
      }
    }
  }

  private val workers = RecordingWorkerFactory()

  private lateinit var context: Context
  private lateinit var workManager: WorkManager
  private lateinit var scheduler: SessionReminderSchedulerWorkManager

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    WorkManagerTestInitHelper.initializeTestWorkManager(
        context,
        Configuration.Builder()
            .setExecutor(SynchronousExecutor())
            .setWorkerFactory(workers)
            .build(),
    )
    workManager = WorkManager.getInstance(context)
    scheduler = SessionReminderSchedulerWorkManager(workManager) { NOW }
  }

  private fun session(
      groupId: String = GROUP_ID,
      dateTime: LocalDateTime = SESSION_TIME,
      placeName: String = PLACE,
  ) = plannedSession(groupId = groupId, dateTime = dateTime, placeName = placeName)

  /** Every job, finished or not, of [groupId]'s unique reminder work. */
  private suspend fun reminders(groupId: String = GROUP_ID) =
      workManager
          .getWorkInfosForUniqueWorkFlow(SessionReminderSchedulerWorkManager.workName(groupId))
          .first()

  /** Makes [groupId]'s pending reminder due, and returns what it showed. */
  private suspend fun showPendingReminder(groupId: String = GROUP_ID): SessionReminder? {
    val pending = reminders(groupId).single { !it.state.isFinished }
    checkNotNull(WorkManagerTestInitHelper.getTestDriver(context)).setInitialDelayMet(pending.id)
    return workers.shown.last()
  }

  @Test
  fun schedulesTheReminderAnHourBeforeTheSession() = runTest {
    scheduler.sync(USER_ID, listOf(session()))

    val reminder = reminders().single()
    assertEquals(WorkInfo.State.ENQUEUED, reminder.state)
    assertEquals(DELAY_TO_REMINDER.toMillis(), reminder.initialDelayMillis)
  }

  @Test
  fun aSessionLessThanAnHourAwayIsRemindedAtOnce() = runTest {
    scheduler.sync(USER_ID, listOf(session(dateTime = SOON_SESSION_TIME)))

    assertEquals(0L, reminders().single().initialDelayMillis)
  }

  @Test
  fun syncingAnUnchangedSessionKeepsItsReminder() = runTest {
    scheduler.sync(USER_ID, listOf(session()))
    val first = reminders().single().id

    scheduler.sync(USER_ID, listOf(session()))

    assertEquals(listOf(first), reminders().map { it.id })
  }

  @Test
  fun aReminderAlreadyShownIsNotShownAgain() = runTest {
    scheduler.sync(USER_ID, listOf(session()))
    val shown = reminders().single().id
    checkNotNull(WorkManagerTestInitHelper.getTestDriver(context)).setInitialDelayMet(shown)

    scheduler.sync(USER_ID, listOf(session()))

    val reminder = reminders().single()
    assertEquals(shown, reminder.id)
    assertEquals(WorkInfo.State.SUCCEEDED, reminder.state)
  }

  @Test
  fun changingTheSessionTimeMovesTheReminder() = runTest {
    scheduler.sync(USER_ID, listOf(session()))

    scheduler.sync(USER_ID, listOf(session(dateTime = SESSION_TIME + SESSION_MOVE)))

    val active = reminders().single { !it.state.isFinished }
    assertEquals((DELAY_TO_REMINDER + SESSION_MOVE).toMillis(), active.initialDelayMillis)
  }

  @Test
  fun anotherUserOnThePhoneGetsTheReminderRescheduled() = runTest {
    scheduler.sync(USER_ID, listOf(session()))
    val first = reminders().single().id

    scheduler.sync(OTHER_USER_ID, listOf(session()))

    // REPLACE deletes the replaced job: only the new one is left.
    val active = reminders().single { !it.state.isFinished }
    assertNotEquals(first, active.id)
  }

  @Test
  fun aGroupWithoutASessionLosesItsReminderAndOthersKeepTheirs() = runTest {
    scheduler.sync(USER_ID, listOf(session(), session(groupId = OTHER_GROUP_ID)))

    scheduler.sync(USER_ID, listOf(session(groupId = OTHER_GROUP_ID)))

    assertEquals(WorkInfo.State.CANCELLED, reminders().single().state)
    assertEquals(WorkInfo.State.ENQUEUED, reminders(OTHER_GROUP_ID).single().state)
  }

  @Test
  fun aCancelledReminderIsScheduledAgain() = runTest {
    scheduler.sync(USER_ID, listOf(session()))
    scheduler.cancelAll()

    scheduler.sync(USER_ID, listOf(session()))

    assertEquals(WorkInfo.State.ENQUEUED, reminders().single { !it.state.isFinished }.state)
  }

  @Test
  fun cancelAllCancelsEveryReminder() = runTest {
    scheduler.sync(USER_ID, listOf(session(), session(groupId = OTHER_GROUP_ID)))

    scheduler.cancelAll()

    assertEquals(WorkInfo.State.CANCELLED, reminders().single().state)
    assertEquals(WorkInfo.State.CANCELLED, reminders(OTHER_GROUP_ID).single().state)
  }

  @Test
  fun aMovedPlaceUpdatesThePendingReminder() = runTest {
    scheduler.sync(USER_ID, listOf(session()))

    scheduler.sync(USER_ID, listOf(session(placeName = MOVED_PLACE)))

    assertEquals(MOVED_PLACE, showPendingReminder()?.placeName)
  }

  @Test
  fun aNewGroupNameUpdatesThePendingReminder() = runTest {
    scheduler.sync(USER_ID, listOf(session()))

    scheduler.sync(USER_ID, listOf(session().copy(groupName = NEW_GROUP_NAME)))

    assertEquals(NEW_GROUP_NAME, showPendingReminder()?.groupName)
  }

  @Test
  fun aShownReminderIsNotShownAgainWhenThePlaceChanges() = runTest {
    scheduler.sync(USER_ID, listOf(session()))
    val shown = reminders().single().id
    checkNotNull(WorkManagerTestInitHelper.getTestDriver(context)).setInitialDelayMet(shown)

    scheduler.sync(USER_ID, listOf(session(placeName = MOVED_PLACE)))

    val reminder = reminders().single()
    assertEquals(shown, reminder.id)
    assertEquals(WorkInfo.State.SUCCEEDED, reminder.state)
  }
}
