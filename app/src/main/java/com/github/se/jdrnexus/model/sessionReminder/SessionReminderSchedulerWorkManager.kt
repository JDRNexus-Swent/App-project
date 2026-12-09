// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.sessionReminder

import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.github.se.jdrnexus.model.plannedSession.PlannedSession
import java.time.Duration
import java.time.LocalDateTime
import kotlinx.coroutines.flow.first

/**
 * [SessionReminderScheduler] on WorkManager: each reminder is a [SessionReminderWorker] job, stored
 * by WorkManager so it survives the app closing and the phone restarting.
 *
 * Each group's job is unique work named [workName]. Its tags tell which group it reminds of and
 * which user and session time it was scheduled for, so [sync] can find what changed. WorkManager
 * keeps a finished job for at least a day; that is how [sync] knows a reminder was already shown.
 *
 * @param now The current time, in the phone's time zone like [PlannedSession.dateTime].
 */
class SessionReminderSchedulerWorkManager(
    private val workManager: WorkManager,
    private val now: () -> LocalDateTime = LocalDateTime::now,
) : SessionReminderScheduler {

  override suspend fun sync(userId: String, sessions: List<PlannedSession>) {
    cancelRemindersOfGroupsOutside(sessions.map { it.groupId }.toSet())
    for (session in sessions) scheduleUnlessAlreadyScheduled(userId, session)
  }

  override fun cancelAll() {
    workManager.cancelAllWorkByTag(REMINDER_TAG)
  }

  /** Cancels the pending reminders of the groups not in [groupIds]: their session is gone. */
  private suspend fun cancelRemindersOfGroupsOutside(groupIds: Set<String>) {
    val pendingGroupIds =
        workManager
            .getWorkInfosByTagFlow(REMINDER_TAG)
            .first()
            .filterNot { it.state.isFinished }
            .mapNotNull(::groupIdOf)
    for (groupId in pendingGroupIds - groupIds) {
      workManager.cancelUniqueWork(workName(groupId))
    }
  }

  /**
   * Schedules [session]'s reminder for [userId], replacing the group's earlier one, unless the
   * group already has one for this user and this session time, pending or already shown.
   */
  private suspend fun scheduleUnlessAlreadyScheduled(userId: String, session: PlannedSession) {
    val scheduledFor = scheduledForTag(userId, session)
    val name = workName(session.groupId)
    val existing = workManager.getWorkInfosForUniqueWorkFlow(name).first()
    // A cancelled job does not count: after a sign-out, or a session cancelled then planned again
    // at the same time, the reminder is scheduled again.
    if (existing.any { it.state != WorkInfo.State.CANCELLED && scheduledFor in it.tags }) return
    workManager.enqueueUniqueWork(
        name,
        ExistingWorkPolicy.REPLACE,
        reminderRequest(userId, session, scheduledFor),
    )
  }

  /** The job showing [session]'s reminder to [userId], tagged so [sync] can find it again. */
  private fun reminderRequest(userId: String, session: PlannedSession, scheduledFor: String) =
      OneTimeWorkRequestBuilder<SessionReminderWorker>()
          .setInitialDelay(delayUntilReminder(session))
          .setInputData(SessionReminderWorker.inputData(userId, session))
          .addTag(REMINDER_TAG)
          .addTag(GROUP_TAG_PREFIX + session.groupId)
          .addTag(scheduledFor)
          .build()

  /** Time left until [session]'s reminder is due; zero when that time has already passed. */
  private fun delayUntilReminder(session: PlannedSession): Duration {
    val remindAt = session.dateTime - SessionReminderScheduler.REMINDER_LEAD_TIME
    return Duration.between(now(), remindAt).coerceAtLeast(Duration.ZERO)
  }

  private fun groupIdOf(info: WorkInfo): String? =
      info.tags.firstOrNull { it.startsWith(GROUP_TAG_PREFIX) }?.removePrefix(GROUP_TAG_PREFIX)

  companion object {
    /** Tag of every reminder job. */
    const val REMINDER_TAG = "session-reminder"

    /** Prefix of the tag holding the reminded group's id. */
    private const val GROUP_TAG_PREFIX = "session-reminder-group:"

    /** Prefix of the tag holding the user and session time the job was scheduled for. */
    private const val SCHEDULED_FOR_TAG_PREFIX = "session-reminder-for:"

    /** Name of the unique work reminding of [groupId]'s session. */
    fun workName(groupId: String) = "session-reminder-$groupId"

    private fun scheduledForTag(userId: String, session: PlannedSession) =
        "$SCHEDULED_FOR_TAG_PREFIX$userId@${session.dateTime}"
  }
}
