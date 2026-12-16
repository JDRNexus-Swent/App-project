// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.firestoreRules

import com.github.se.jdrnexus.model.notification.Notification
import com.github.se.jdrnexus.model.notification.NotificationType
import com.github.se.jdrnexus.utils.FirebaseEmulatorTestUtils
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Security rules of `notifications/{id}` for a notification about a group, on the Firestore
 * emulator started with the project rules ("firebase emulators:exec --only auth,firestore"). Only
 * the cases the join notification relies on: the new member may notify the Game Master; nobody
 * outside the group may, and a member may not notify someone outside it. A join is stored as the
 * group and player names (`PLAYER_JOINED`); other notifications store their title and message,
 * which is also how joins were stored before.
 */
@RunWith(RobolectricTestRunner::class)
class NotificationsRulesTest {

  companion object {
    private const val GM_ID = "gm"
    private const val PLAYER_ID = "player"
    private const val OUTSIDER_ID = "outsider"
    private const val GROUP_NAME = "The Sunken Crown"
    private const val PLAYER_NAME = "Bob"

    /** Longest group or player name the rules accept in a join notification. */
    private val LONGEST_NAME = "n".repeat(Notification.MAX_NAME_LENGTH)
  }

  private val groupId = UUID.randomUUID().toString()

  // Signed in as the GM; also used to seed data bypassing the rules.
  private lateinit var gm: FirebaseFirestore
  private lateinit var player: FirebaseFirestore
  private lateinit var outsider: FirebaseFirestore

  /**
   * A membership notification that stores its title and message, the shape of joins already in
   * Firestore and of every notification type other than `PLAYER_JOINED`.
   */
  private fun membershipNotification(userId: String, senderId: String) =
      mapOf(
          "userId" to userId,
          "senderId" to senderId,
          "type" to NotificationType.MEMBERSHIP_CHANGE.name,
          "title" to "New player",
          "message" to "A new player joined The Sunken Crown.",
          "groupId" to groupId,
          "createdAt" to FieldValue.serverTimestamp(),
          "isRead" to false,
      )

  /** A join notification document, as NotificationRepositoryFirestore writes it. */
  private fun playerJoined(
      userId: String = GM_ID,
      senderId: String = PLAYER_ID,
      groupName: Any = GROUP_NAME,
      playerName: Any = PLAYER_NAME,
  ) =
      mapOf(
          "userId" to userId,
          "senderId" to senderId,
          "type" to NotificationType.PLAYER_JOINED.name,
          "groupId" to groupId,
          "groupName" to groupName,
          "playerName" to playerName,
          "createdAt" to FieldValue.serverTimestamp(),
          "isRead" to false,
      )

  private suspend fun FirebaseFirestore.create(data: Map<String, Any?>) {
    withTimeout(FirebaseEmulatorTestUtils.DEFAULT_TIMEOUT_MS) {
      collection("notifications").document().set(data).await()
    }
  }

  @Before
  fun setUp() {
    gm = FirebaseEmulatorTestUtils.signInAs(GM_ID)
    player = FirebaseEmulatorTestUtils.signInAs(PLAYER_ID)
    outsider = FirebaseEmulatorTestUtils.signInAs(OUTSIDER_ID)
    runBlocking {
      // The state right after the player's join: both are in participantIds.
      FirebaseEmulatorTestUtils.writeGroupBypassingRules(
          gm,
          groupId,
          GM_ID,
          listOf(GM_ID, PLAYER_ID),
      )
    }
  }

  @After
  fun tearDown() = runBlocking {
    FirebaseEmulatorTestUtils.tearDown(gm, "notifications", "campaign_groups")
  }

  @Test
  fun aMemberCanNotifyTheGameMasterOfTheirGroup() = runBlocking {
    // Throws, failing the test, if the rules refuse the write.
    player.create(membershipNotification(userId = GM_ID, senderId = PLAYER_ID))
  }

  @Test
  fun anOutsiderCannotNotifyTheGameMasterOfAGroupTheyAreNotIn() = runBlocking {
    FirebaseEmulatorTestUtils.assertPermissionDenied {
      outsider.create(membershipNotification(userId = GM_ID, senderId = OUTSIDER_ID))
    }
  }

  @Test
  fun aMemberCannotNotifySomeoneOutsideTheGroup() = runBlocking {
    FirebaseEmulatorTestUtils.assertPermissionDenied {
      player.create(membershipNotification(userId = OUTSIDER_ID, senderId = PLAYER_ID))
    }
  }

  @Test
  fun aMemberCanNotifyTheGameMasterThatTheyJoined() = runBlocking {
    player.create(playerJoined())
  }

  @Test
  fun aJoinNotificationMayLeaveThePlayerNameEmpty() = runBlocking {
    player.create(playerJoined(playerName = ""))
  }

  @Test
  fun aJoinNotificationAcceptsNamesAtTheLimit() = runBlocking {
    player.create(playerJoined(groupName = LONGEST_NAME, playerName = LONGEST_NAME))
  }

  @Test
  fun anOutsiderCannotSendAJoinNotification() = runBlocking {
    FirebaseEmulatorTestUtils.assertPermissionDenied {
      outsider.create(playerJoined(senderId = OUTSIDER_ID))
    }
  }

  @Test
  fun badlyShapedNotificationsAreRefused() = runBlocking {
    val refused =
        mapOf(
            "join with a title" to playerJoined() + ("title" to "New player"),
            "join with a message" to playerJoined() + ("message" to "Bob joined."),
            "join without a group name" to playerJoined() - "groupName",
            "join without a player name" to playerJoined() - "playerName",
            "join without a group id" to playerJoined() - "groupId",
            "join with an empty group name" to playerJoined(groupName = ""),
            "join with a group name that is not text" to playerJoined(groupName = 42),
            "join with a player name that is not text" to playerJoined(playerName = 42),
            "join with a group name over the limit" to
                playerJoined(groupName = LONGEST_NAME + "n"),
            "join with a player name over the limit" to
                playerJoined(playerName = LONGEST_NAME + "n"),
            "stored text with a group name" to
                membershipNotification(GM_ID, PLAYER_ID) + ("groupName" to GROUP_NAME),
            "stored text without a title" to membershipNotification(GM_ID, PLAYER_ID) - "title",
        )

    refused.forEach { (case, data) ->
      FirebaseEmulatorTestUtils.assertPermissionDenied(case) { player.create(data) }
    }
    assertEquals(
        emptyList<String>(),
        FirebaseEmulatorTestUtils.documentIdsBypassingRules(gm, "notifications"),
    )
  }
}
