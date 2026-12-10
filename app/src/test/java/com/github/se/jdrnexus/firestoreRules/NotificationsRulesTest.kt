// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.firestoreRules

import com.github.se.jdrnexus.model.notification.NotificationType
import com.github.se.jdrnexus.utils.FirebaseEmulatorTestUtils
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Security rules of `notifications/{id}` for a membership notification about a group, on the
 * Firestore emulator started with the project rules ("firebase emulators:exec --only
 * auth,firestore"). Only the cases the join notification relies on: the new member may notify the
 * Game Master; nobody outside the group may, and a member may not notify someone outside it.
 */
@RunWith(RobolectricTestRunner::class)
class NotificationsRulesTest {

  companion object {
    private const val GM_ID = "gm"
    private const val PLAYER_ID = "player"
    private const val OUTSIDER_ID = "outsider"
  }

  private val groupId = UUID.randomUUID().toString()

  // Signed in as the GM; also used to seed data bypassing the rules.
  private lateinit var gm: FirebaseFirestore
  private lateinit var player: FirebaseFirestore
  private lateinit var outsider: FirebaseFirestore

  /** A membership notification document, as NotificationRepositoryFirestore writes it. */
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

  private suspend fun FirebaseFirestore.create(data: Map<String, Any?>) {
    collection("notifications").document().set(data).await()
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
}
