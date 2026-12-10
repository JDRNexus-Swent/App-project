// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.sessionReminder

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.Duration
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The background side of [SessionReminderSync]: every [SYNC_INTERVAL], when the phone is online,
 * syncs the reminders with the sessions on the server, so a session planned or moved while the app
 * was closed still gets its reminder.
 */
class SessionReminderSyncWorker(
    context: Context,
    params: WorkerParameters,
    private val sync: SessionReminderSync,
) : CoroutineWorker(context, params) {

  /** The constructor WorkManager calls, with the app's repositories. */
  constructor(
      context: Context,
      params: WorkerParameters,
  ) : this(context, params, SessionReminderSyncProvider.create(context))

  override suspend fun doWork(): Result {
    // The first values can come from the phone's cache, with the server's just after: syncing for
    // SYNC_WINDOW takes both, then lets the job end.
    withTimeoutOrNull(SYNC_WINDOW.toMillis()) { sync.run() }
    return Result.success()
  }

  companion object {
    /** How often the background sync runs. */
    val SYNC_INTERVAL: Duration = Duration.ofHours(6)

    /** How long a run keeps listening; the server's answer normally takes a few seconds. */
    val SYNC_WINDOW: Duration = Duration.ofSeconds(30)

    /** Name of the unique periodic work. */
    const val WORK_NAME = "session-reminder-sync"

    /** Schedules the periodic sync unless it already is: calling it again keeps its timing. */
    fun schedule(workManager: WorkManager) {
      workManager.enqueueUniquePeriodicWork(
          WORK_NAME,
          ExistingPeriodicWorkPolicy.KEEP,
          PeriodicWorkRequestBuilder<SessionReminderSyncWorker>(SYNC_INTERVAL)
              .setConstraints(
                  Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
              )
              .build(),
      )
    }
  }
}
