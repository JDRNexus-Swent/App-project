// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.sessionReminder

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.plannedSession.PlannedSession
import com.github.se.jdrnexus.utils.FakeAuthRepository
import com.github.se.jdrnexus.utils.FakePlannedSessionRepository
import com.github.se.jdrnexus.utils.FakeUserGroupsRepository
import com.github.se.jdrnexus.utils.RecordingSessionReminderScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What a run of [SessionReminderSyncWorker] does, and how its periodic job is scheduled. */
@RunWith(RobolectricTestRunner::class)
class SessionReminderSyncWorkerTest {

  private companion object {
    val USER = AuthUser(uid = "player-1", email = null, username = null)
  }

  private val context: Context = ApplicationProvider.getApplicationContext()

  /** The periodic sync job, as WorkManager stores it at the time of the call. */
  private suspend fun WorkManager.syncJob() =
      getWorkInfosForUniqueWorkFlow(SessionReminderSyncWorker.WORK_NAME).first().single()

  @Test
  fun aPeriodicRunSyncsThenSucceeds() = runTest {
    val scheduler = RecordingSessionReminderScheduler()
    val sync =
        SessionReminderSync(
            FakeAuthRepository(USER),
            FakeUserGroupsRepository(),
            FakePlannedSessionRepository(),
            scheduler,
        )
    val worker =
        TestListenableWorkerBuilder<SessionReminderSyncWorker>(context)
            .setWorkerFactory(
                object : WorkerFactory() {
                  override fun createWorker(
                      appContext: Context,
                      workerClassName: String,
                      workerParameters: WorkerParameters,
                  ) = SessionReminderSyncWorker(appContext, workerParameters, sync)
                }
            )
            .build()

    val result = worker.doWork()

    assertEquals(ListenableWorker.Result.success(), result)
    assertEquals(listOf(USER.uid to emptyList<PlannedSession>()), scheduler.syncs)
  }

  @Test
  fun schedulingTwiceKeepsTheSamePeriodicJob() = runTest {
    WorkManagerTestInitHelper.initializeTestWorkManager(
        context,
        Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
    )
    val workManager = WorkManager.getInstance(context)
    SessionReminderSyncWorker.schedule(workManager)
    val afterFirst = workManager.syncJob()

    SessionReminderSyncWorker.schedule(workManager)

    val afterSecond = workManager.syncJob()
    assertEquals(afterFirst.id, afterSecond.id)
    assertEquals(
        SessionReminderSyncWorker.SYNC_INTERVAL.toMillis(),
        afterSecond.periodicityInfo?.repeatIntervalMillis,
    )
    assertEquals(NetworkType.CONNECTED, afterSecond.constraints.requiredNetworkType)
  }
}
