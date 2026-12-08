// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.sessionReminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthRepositoryProvider
import com.github.se.jdrnexus.model.plannedSession.PlannedSession
import java.time.LocalDateTime
import java.time.format.DateTimeParseException
import kotlinx.coroutines.flow.first

/** What one reminder shows, and to whom: the data its job carries. */
data class SessionReminder(
    val userId: String,
    val groupId: String,
    val groupName: String,
    val placeName: String,
    val sessionTime: LocalDateTime,
) {
  companion object {
    /** Reads back the reminder [SessionReminderWorker.inputData] wrote; null if it is malformed. */
    fun from(data: Data): SessionReminder? {
      val sessionTime =
          try {
            LocalDateTime.parse(data.getString(KEY_SESSION_TIME) ?: return null)
          } catch (_: DateTimeParseException) {
            return null
          }
      return SessionReminder(
          userId = data.getString(KEY_USER_ID) ?: return null,
          groupId = data.getString(KEY_GROUP_ID) ?: return null,
          groupName = data.getString(KEY_GROUP_NAME) ?: return null,
          placeName = data.getString(KEY_PLACE_NAME) ?: return null,
          sessionTime = sessionTime,
      )
    }

    internal const val KEY_USER_ID = "userId"
    internal const val KEY_GROUP_ID = "groupId"
    internal const val KEY_GROUP_NAME = "groupName"
    internal const val KEY_PLACE_NAME = "placeName"
    internal const val KEY_SESSION_TIME = "sessionTime"
  }
}

/**
 * Shows one session reminder, when the job [SessionReminderSchedulerWorkManager] scheduled is due.
 * Shows nothing when the signed-in user is not the one it was scheduled for: signed out, or another
 * account on the phone.
 */
class SessionReminderWorker(
    context: Context,
    params: WorkerParameters,
    private val authRepository: AuthRepository,
    private val notifications: SessionReminderNotifications,
) : CoroutineWorker(context, params) {

  /** The constructor WorkManager calls, with the app's repositories. */
  constructor(
      context: Context,
      params: WorkerParameters,
  ) : this(
      context,
      params,
      AuthRepositoryProvider.repository,
      SessionReminderNotifications(context),
  )

  override suspend fun doWork(): Result {
    // A malformed job will never succeed: failing it stops WorkManager from retrying.
    val reminder = SessionReminder.from(inputData) ?: return Result.failure()
    if (authRepository.authState.first()?.uid == reminder.userId) {
      notifications.show(reminder)
    }
    return Result.success()
  }

  companion object {
    /** The data a reminder job needs, as [SessionReminder.from] reads it back. */
    fun inputData(userId: String, session: PlannedSession): Data =
        workDataOf(
            SessionReminder.KEY_USER_ID to userId,
            SessionReminder.KEY_GROUP_ID to session.groupId,
            SessionReminder.KEY_GROUP_NAME to session.groupName,
            SessionReminder.KEY_PLACE_NAME to session.placeName,
            SessionReminder.KEY_SESSION_TIME to session.dateTime.toString(),
        )
  }
}
