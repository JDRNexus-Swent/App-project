// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import com.github.se.jdrnexus.model.notification.Notification
import com.github.se.jdrnexus.model.notification.NotificationRepository
import kotlinx.coroutines.awaitCancellation

/**
 * [NotificationRepository] that only supports creation: each created notification is recorded in
 * [created]. Set [createFailure] to make every creation fail with it, without recording anything.
 * Set [createNeverAnswers] to make every creation wait until cancelled, as a write the server never
 * confirms (offline). Reading, marking and deleting fail the test, since the code under test should
 * not call them.
 */
class FakeNotificationRepository : NotificationRepository {
  val created = mutableListOf<Notification>()
  var createFailure: Throwable? = null
  var createNeverAnswers = false
  private var nextId = 0

  override fun getNewNotificationId() = "notification-${nextId++}"

  override suspend fun createNotification(notification: Notification): Result<Unit> {
    if (createNeverAnswers) awaitCancellation()
    createFailure?.let {
      return Result.failure(it)
    }
    created += notification
    return Result.success(Unit)
  }

  override fun getUserNotifications(userId: String) = error("Not used")

  override suspend fun markAsRead(notificationId: String, userId: String) = error("Not used")

  override suspend fun markAllAsRead(userId: String) = error("Not used")

  override suspend fun deleteNotification(notificationId: String, userId: String) =
      error("Not used")
}
