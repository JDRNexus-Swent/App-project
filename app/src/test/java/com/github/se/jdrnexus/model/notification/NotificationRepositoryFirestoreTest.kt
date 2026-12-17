// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.notification

import com.github.se.jdrnexus.utils.FirebaseEmulatorTestUtils
import com.github.se.jdrnexus.utils.waitFor
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Date
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotificationRepositoryFirestoreTest {
  private lateinit var firestore: FirebaseFirestore
  private lateinit var repository: NotificationRepository

  @Before
  fun setUp() {
    firestore = FirebaseEmulatorTestUtils.signInAs("target")
    repository = NotificationRepositoryFirestore(firestore)
    runBlocking {
      FirebaseEmulatorTestUtils.writeBypassingRules(
          firestore,
          "campaign_groups/group-1",
          mapOf(
              "id" to "group-1",
              "name" to "Test Campaign",
              "gameMasterId" to "gm",
              "participantIds" to listOf("gm", "target"),
              "description" to "",
          ),
      )
    }
  }

  @After
  fun tearDown() {
    runBlocking {
      FirebaseEmulatorTestUtils.tearDown(
          firestore,
          "notifications",
          "campaign_groups",
      )
    }
  }

  @Test
  fun rejectsNotificationWhenSenderIdDoesNotMatchAuthenticatedUser() = runBlocking {
    val result =
        repository.createNotification(
            Notification(
                id = "forged-sender",
                userId = "target",
                type = NotificationType.CAMPAIGN_UPDATE,
                title = "Update",
                message = "Campaign updated.",
                groupId = null,
                senderId = "someone-else",
            ),
        )

    assertTrue(result.isFailure)
    assertFalse(
        "forged-sender" in
            FirebaseEmulatorTestUtils.documentIdsBypassingRules(
                firestore,
                NotificationRepositoryFirestore.COLLECTION_PATH,
            )
    )
  }

  @Test
  fun getNewNotificationIdReturnsAUniqueNonBlankId() {
    val first = repository.getNewNotificationId()
    val second = repository.getNewNotificationId()

    assertTrue(first.isNotBlank())
    assertTrue(second.isNotBlank())
    assertFalse(first == second)
  }

  @Test
  fun getUserNotificationsRejectsBlankUserId() {
    val failure =
        assertThrows(IllegalArgumentException::class.java) {
          runBlocking { repository.getUserNotifications("").first() }
        }

    assertEquals("Notification user id cannot be blank.", failure.message)
  }

  @Test
  fun createsAndRetrievesNotificationsForOnlyTheTargetUser() = runBlocking {
    val gmFirestore = FirebaseEmulatorTestUtils.signInAs("gm")
    val gmRepository = NotificationRepositoryFirestore(gmFirestore)
    gmRepository
        .createNotification(
            Notification(
                id = "target-notification",
                userId = "target",
                type = NotificationType.GROUP_INVITATION,
                title = "Invitation",
                message = "You were invited.",
                groupId = "group-1",
                senderId = "gm",
            ),
        )
        .getOrThrow()

    FirebaseEmulatorTestUtils.writeBypassingRules(
        firestore,
        "notifications/other-notification",
        mapOf(
            "userId" to "other",
            "senderId" to "gm",
            "type" to "CAMPAIGN_UPDATE",
            "title" to "Update",
            "message" to "Campaign updated.",
            "groupId" to null,
            "createdAt" to com.google.firebase.Timestamp(Date(2000)),
            "isRead" to false,
        ),
    )

    val notifications = repository.getUserNotifications("target").waitFor { it.isNotEmpty() }

    assertEquals(listOf("target-notification"), notifications.map { it.id })
    assertEquals(NotificationType.GROUP_INVITATION, notifications.single().type)
    assertEquals("gm", notifications.single().senderId)
    assertFalse(notifications.single().isRead)
  }

  @Test
  fun gameMasterCanInviteAUserOutsideTheGroup() = runBlocking {
    val gmFirestore = FirebaseEmulatorTestUtils.signInAs("gm")
    val gmRepository = NotificationRepositoryFirestore(gmFirestore)
    val result =
        gmRepository.createNotification(
            Notification(
                id = "outsider-invitation",
                userId = "outsider",
                type = NotificationType.GROUP_INVITATION,
                title = "Invitation",
                message = "Join the campaign.",
                groupId = "group-1",
                senderId = "gm",
            ),
        )

    assertTrue(result.isSuccess)
  }

  @Test
  fun managesReadStateAndRejectsAnotherUsersNotification() = runBlocking {
    repository
        .createNotification(
            Notification(
                id = "notification-1",
                userId = "target",
                type = NotificationType.MEMBERSHIP_CHANGE,
                title = "Membership",
                message = "A member joined.",
                groupId = "group-1",
                senderId = "target",
            ),
        )
        .getOrThrow()

    val wrongOwner = repository.markAsRead("notification-1", "other")
    assertTrue(wrongOwner.isFailure)
    assertEquals("Notification does not belong to user.", wrongOwner.exceptionOrNull()?.message)

    repository.markAsRead("notification-1", "target").getOrThrow()

    FirebaseEmulatorTestUtils.pumpMainLooperUntil {
      firestore
          .collection(NotificationRepositoryFirestore.COLLECTION_PATH)
          .document("notification-1")
          .get()
          .await()
          .getBoolean("isRead") == true
    }

    repository.deleteNotification("notification-1", "target").getOrThrow()
    assertFalse(
        "notification-1" in
            FirebaseEmulatorTestUtils.documentIdsBypassingRules(
                firestore,
                NotificationRepositoryFirestore.COLLECTION_PATH,
            )
    )
  }

  @Test
  fun markAllAsReadUpdatesEveryUnreadNotification() = runBlocking {
    listOf("one", "two").forEach { id ->
      repository
          .createNotification(
              Notification(
                  id = id,
                  userId = "target",
                  title = id,
                  message = "Message",
                  groupId = "group-1",
                  senderId = "target",
              ),
          )
          .getOrThrow()
    }

    repository.markAllAsRead("target").getOrThrow()

    val notifications =
        repository.getUserNotifications("target").waitFor {
          it.size == 2 && it.all(Notification::isRead)
        }
    assertTrue(notifications.all(Notification::isRead))
  }

  @Test
  fun getUserNotificationsIgnoresUnknownNotificationTypes() = runBlocking {
    FirebaseEmulatorTestUtils.writeBypassingRules(
        firestore,
        "notifications/unknown-type",
        mapOf(
            "userId" to "target",
            "senderId" to "gm",
            "type" to "UNKNOWN_TYPE",
            "title" to "Malformed",
            "message" to "Ignored",
            "groupId" to null,
            "createdAt" to com.google.firebase.Timestamp(Date(1000)),
            "isRead" to false,
        ),
    )

    val notifications = repository.getUserNotifications("target").waitFor { it.isEmpty() }
    assertTrue(notifications.isEmpty())
  }

  @Test
  fun getUserNotificationsIgnoresNotificationWithMissingUserId() = runBlocking {
    FirebaseEmulatorTestUtils.writeBypassingRules(
        firestore,
        "notifications/missing-user",
        mapOf(
            "type" to "CAMPAIGN_UPDATE",
            "title" to "Malformed",
            "message" to "Ignored",
            "groupId" to null,
            "createdAt" to com.google.firebase.Timestamp(Date(1000)),
            "isRead" to false,
        ),
    )

    val notifications = repository.getUserNotifications("target").waitFor { it.isEmpty() }
    assertTrue(notifications.isEmpty())
  }

  @Test
  fun rejectsNotificationsWithoutATargetUser() = runBlocking {
    val result =
        repository.createNotification(
            Notification(
                title = "Missing target",
                message = "Message",
                senderId = "gm",
            ),
        )

    assertTrue(result.isFailure)
    assertEquals("Notification user id cannot be blank.", result.exceptionOrNull()?.message)
  }

  /** `target` telling the GM of `group-1` that they joined it, as the join flow writes it. */
  private fun playerJoined(groupName: String = "Test Campaign") =
      Notification(
          id = JOIN_ID,
          userId = "gm",
          senderId = "target",
          type = NotificationType.PLAYER_JOINED,
          groupId = "group-1",
          groupName = groupName,
          playerName = "Bob",
      )

  @Test
  fun joinNotificationStoresTheNamesAndNoText() = runBlocking {
    repository.createNotification(playerJoined()).getOrThrow()

    val stored =
        FirebaseEmulatorTestUtils.readBypassingRules(
            firestore,
            "${NotificationRepositoryFirestore.COLLECTION_PATH}/$JOIN_ID",
            Map::class.java,
        )!!
    assertEquals(
        setOf(
            "userId",
            "senderId",
            "type",
            "groupId",
            "groupName",
            "playerName",
            "createdAt",
            "isRead",
        ),
        stored.keys,
    )
    assertEquals("PLAYER_JOINED", stored["type"])
    assertEquals("Test Campaign", stored["groupName"])
    assertEquals("Bob", stored["playerName"])
  }

  @Test
  fun gameMasterReadsTheJoinNotificationWithItsNames() = runBlocking {
    repository.createNotification(playerJoined()).getOrThrow()
    val gmRepository = NotificationRepositoryFirestore(FirebaseEmulatorTestUtils.signInAs("gm"))

    val notification = gmRepository.getUserNotifications("gm").waitFor { it.isNotEmpty() }.single()

    assertEquals(NotificationType.PLAYER_JOINED, notification.type)
    assertEquals("group-1", notification.groupId)
    assertEquals("Test Campaign", notification.groupName)
    assertEquals("Bob", notification.playerName)
  }

  @Test
  fun joinNotificationWithoutAGroupNameIsRejected() = runBlocking {
    val result = repository.createNotification(playerJoined(groupName = " "))

    assertEquals("A join notification needs its group name.", result.exceptionOrNull()?.message)
    assertFalse(
        JOIN_ID in
            FirebaseEmulatorTestUtils.documentIdsBypassingRules(
                firestore,
                NotificationRepositoryFirestore.COLLECTION_PATH,
            )
    )
  }

  @Test
  fun storedJoinTextFromEarlierVersionsIsStillRead() = runBlocking {
    FirebaseEmulatorTestUtils.writeBypassingRules(
        firestore,
        "${NotificationRepositoryFirestore.COLLECTION_PATH}/legacy-join",
        mapOf(
            "userId" to "target",
            "senderId" to "other",
            "type" to "MEMBERSHIP_CHANGE",
            "title" to "New player",
            "message" to "Bob joined Test Campaign.",
            "groupId" to "group-1",
            "createdAt" to com.google.firebase.Timestamp(Date(1000)),
            "isRead" to false,
        ),
    )

    val notification =
        repository.getUserNotifications("target").waitFor { it.isNotEmpty() }.single()

    assertEquals(NotificationType.MEMBERSHIP_CHANGE, notification.type)
    assertEquals("New player", notification.title)
    assertEquals("Bob joined Test Campaign.", notification.message)
    assertEquals("group-1", notification.groupId)
  }

  /** A session reminder written by `target`'s phone, for [userId]. */
  private fun sessionReminder(userId: String = "target") =
      Notification(
          id = REMINDER_ID,
          userId = userId,
          senderId = "target",
          type = NotificationType.SESSION_REMINDER,
          title = "Session reminder",
          message = "Test Campaign starts at 8:00 PM, at Lausanne.",
          groupId = "group-1",
      )

  @Test
  fun aMemberCanRemindThemselvesOfTheirGroupsSession() = runBlocking {
    val result = repository.createNotification(sessionReminder())

    assertTrue(result.isSuccess)
  }

  @Test
  fun aReminderAlreadyInTheBellIsNotWrittenAgain() = runBlocking {
    repository.createNotification(sessionReminder()).getOrThrow()

    val second = repository.createNotification(sessionReminder())

    assertTrue(second.isFailure)
  }

  @Test
  fun aMemberCannotRemindAnotherMember() = runBlocking {
    val result = repository.createNotification(sessionReminder(userId = "gm"))

    assertTrue(result.isFailure)
    assertFalse(
        REMINDER_ID in
            FirebaseEmulatorTestUtils.documentIdsBypassingRules(
                firestore,
                NotificationRepositoryFirestore.COLLECTION_PATH,
            )
    )
  }

  private companion object {
    /** A bell entry id as the reminder worker builds it: user, group and session time. */
    const val REMINDER_ID = "target_group-1_2026-12-12T20:00"

    /** Id of the join notification written by [playerJoined]. */
    const val JOIN_ID = "join-notification"
  }
}
