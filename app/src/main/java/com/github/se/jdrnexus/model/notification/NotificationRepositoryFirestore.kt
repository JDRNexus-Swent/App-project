// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.notification

import com.github.se.jdrnexus.model.firestore.safeFirestoreRequest
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Date
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Firestore implementation of [NotificationRepository].
 *
 * Notification documents are stored in [COLLECTION_PATH]. Live user queries are ordered by creation
 * time, and mutations verify that the notification belongs to the requesting user before writing.
 *
 * A [NotificationType.PLAYER_JOINED] notification is stored with `groupName` and `playerName` and
 * no `title` or `message`; every other type is stored with `title` and `message` and no names. On
 * read, a field the document does not have is empty in the returned [Notification].
 */
class NotificationRepositoryFirestore(private val firestore: FirebaseFirestore) :
    NotificationRepository {

  companion object {
    const val COLLECTION_PATH = "notifications"
  }

  private val notifications = firestore.collection(COLLECTION_PATH)

  override fun getNewNotificationId(): String = notifications.document().id

  override suspend fun createNotification(notification: Notification): Result<Unit> =
      safeFirestoreRequest {
        require(notification.userId.isNotBlank()) { "Notification user id cannot be blank." }
        require(notification.senderId.isNotBlank()) { "Notification sender id cannot be blank." }
        // A join stores names only, so each reader's screen writes the text in its own language.
        val content =
            if (notification.type == NotificationType.PLAYER_JOINED) {
              require(!notification.groupId.isNullOrBlank()) {
                "A join notification needs its group id."
              }
              require(notification.groupName.isNotBlank()) {
                "A join notification needs its group name."
              }
              mapOf("groupName" to notification.groupName, "playerName" to notification.playerName)
            } else {
              require(notification.title.isNotBlank()) { "Notification title cannot be blank." }
              require(notification.message.isNotBlank()) { "Notification message cannot be blank." }
              mapOf("title" to notification.title, "message" to notification.message)
            }
        val data =
            mapOf(
                "userId" to notification.userId,
                "senderId" to notification.senderId,
                "type" to notification.type.name,
                "groupId" to notification.groupId,
                "createdAt" to FieldValue.serverTimestamp(),
                "isRead" to notification.isRead,
            ) + content
        notifications.document(notification.id.ifBlank { getNewNotificationId() }).set(data).await()
      }

  override fun getUserNotifications(userId: String): Flow<List<Notification>> = callbackFlow {
    if (userId.isBlank()) {
      close(IllegalArgumentException("Notification user id cannot be blank."))
      return@callbackFlow
    }
    val registration =
        notifications.whereEqualTo("userId", userId).addSnapshotListener { snapshot, error ->
          if (error != null) {
            close(error)
          } else if (snapshot != null) {
            trySend(
                snapshot.documents.mapNotNull(::toNotification).sortedByDescending {
                  it.createdAt ?: Date(0)
                }
            )
          }
        }
    awaitClose { registration.remove() }
  }

  override suspend fun markAsRead(notificationId: String, userId: String): Result<Unit> =
      safeFirestoreRequest {
        ownedNotificationReference(notificationId, userId).update("isRead", true).await()
      }

  override suspend fun markAllAsRead(userId: String): Result<Unit> = safeFirestoreRequest {
    require(userId.isNotBlank()) { "Notification user id cannot be blank." }
    val unread =
        notifications.whereEqualTo("userId", userId).whereEqualTo("isRead", false).get().await()
    unread.documents.chunked(500).forEach { chunk ->
      val batch = firestore.batch()
      chunk.forEach { batch.update(it.reference, "isRead", true) }
      batch.commit().await()
    }
  }

  override suspend fun deleteNotification(notificationId: String, userId: String): Result<Unit> =
      safeFirestoreRequest {
        ownedNotificationReference(notificationId, userId).delete().await()
      }

  private suspend fun ownedNotificationReference(
      notificationId: String,
      userId: String,
  ): DocumentReference {
    require(notificationId.isNotBlank()) { "Notification id cannot be blank." }
    require(userId.isNotBlank()) { "Notification user id cannot be blank." }
    val reference = notifications.document(notificationId)
    val snapshot = reference.get().await()
    require(snapshot.exists()) { "Notification not found." }
    require(snapshot.getString("userId") == userId) { "Notification does not belong to user." }
    return reference
  }

  private fun toNotification(document: DocumentSnapshot): Notification? {
    val type =
        document.getString("type")?.let { value ->
          runCatching { NotificationType.valueOf(value) }.getOrNull()
        } ?: return null
    return Notification(
        id = document.id,
        userId = document.getString("userId") ?: return null,
        senderId = document.getString("senderId") ?: "",
        type = type,
        title = document.getString("title") ?: "",
        message = document.getString("message") ?: "",
        groupId = document.getString("groupId"),
        groupName = document.getString("groupName") ?: "",
        playerName = document.getString("playerName") ?: "",
        createdAt = document.getDate("createdAt"),
        isRead = document.getBoolean("isRead") ?: false,
    )
  }
}
