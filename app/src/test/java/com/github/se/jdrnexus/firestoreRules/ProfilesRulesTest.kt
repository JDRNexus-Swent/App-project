// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.firestoreRules

import com.github.se.jdrnexus.utils.FirebaseEmulatorTestUtils
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Security rules of `profiles/{userId}` (`{ username, bio, pictureUrl }`), on the Firestore
 * emulator started with the project rules ("firebase emulators:exec --only auth,firestore"). The
 * owner reads and writes their profile. Another signed-in user may get it, one document at a time,
 * only while the two share a group in their `users/{uid}.groupIds`; listing and writing stay the
 * owner's.
 */
@RunWith(RobolectricTestRunner::class)
class ProfilesRulesTest {

  companion object {
    private const val GM_ID = "gm"
    private const val PLAYER_ID = "player"
    private const val OUTSIDER_ID = "outsider"
    // Signed in, but in no group: they have no users document.
    private const val NEWCOMER_ID = "newcomer"
  }

  private val run = UUID.randomUUID().toString()
  // The group of the GM and the player.
  private val sharedGroupId = "$run-shared"
  // The outsider's group, without the GM and the player.
  private val otherGroupId = "$run-other"

  // Signed in as the GM; also used to seed data bypassing the rules.
  private lateinit var gm: FirebaseFirestore
  private lateinit var player: FirebaseFirestore
  private lateinit var outsider: FirebaseFirestore

  private fun FirebaseFirestore.profile(userId: String) = collection("profiles").document(userId)

  private fun profileOf(username: String) =
      mapOf("username" to username, "bio" to "", "pictureUrl" to "")

  private suspend fun usernameAs(reader: FirebaseFirestore, userId: String): String? =
      reader.profile(userId).get().await().getString("username")

  @Before
  fun setUp() {
    gm = FirebaseEmulatorTestUtils.signInAs(GM_ID)
    player = FirebaseEmulatorTestUtils.signInAs(PLAYER_ID)
    outsider = FirebaseEmulatorTestUtils.signInAs(OUTSIDER_ID)
    runBlocking {
      // The rules read only groupIds, so the groups themselves are not needed.
      FirebaseEmulatorTestUtils.writeUserGroupIdsBypassingRules(gm, GM_ID, sharedGroupId)
      FirebaseEmulatorTestUtils.writeUserGroupIdsBypassingRules(gm, PLAYER_ID, sharedGroupId)
      FirebaseEmulatorTestUtils.writeUserGroupIdsBypassingRules(gm, OUTSIDER_ID, otherGroupId)
      listOf(GM_ID to "Game Master", PLAYER_ID to "Aria", OUTSIDER_ID to "Stranger").forEach {
          (userId, username) ->
        FirebaseEmulatorTestUtils.writeBypassingRules(gm, "profiles/$userId", profileOf(username))
      }
    }
  }

  @After
  fun tearDown() = runBlocking { FirebaseEmulatorTestUtils.tearDown(gm, "profiles", "users") }

  // ========================================== read one profile

  @Test
  fun aUserCanReadTheirOwnProfile() = runBlocking {
    val newcomer = FirebaseEmulatorTestUtils.signInAs(NEWCOMER_ID)
    FirebaseEmulatorTestUtils.writeBypassingRules(gm, "profiles/$NEWCOMER_ID", profileOf("Nova"))

    listOf(
            Triple(player, PLAYER_ID, "Aria"),
            // The owner needs no users document: reading one's own profile reads nothing else.
            Triple(newcomer, NEWCOMER_ID, "Nova"),
        )
        .forEach { (reader, userId, username) ->
          assertEquals(username, usernameAs(reader, userId))
        }
  }

  @Test
  fun membersOfAGroupCanReadEachOthersProfile() = runBlocking {
    listOf(Triple(player, GM_ID, "Game Master"), Triple(gm, PLAYER_ID, "Aria")).forEach {
        (reader, userId, username) ->
      assertEquals(username, usernameAs(reader, userId))
    }
  }

  @Test
  fun aUserWhoSharesNoGroupCannotReadAProfile() = runBlocking {
    val newcomer = FirebaseEmulatorTestUtils.signInAs(NEWCOMER_ID)
    val signedOut = FirebaseEmulatorTestUtils.signedOutFirestore()
    FirebaseEmulatorTestUtils.writeBypassingRules(gm, "profiles/$NEWCOMER_ID", profileOf("Nova"))

    listOf(
            Triple("a user in another group", outsider, PLAYER_ID),
            Triple("a member reading the outsider", player, OUTSIDER_ID),
            Triple("a reader without a users document", newcomer, PLAYER_ID),
            Triple("a profile owner without a users document", player, NEWCOMER_ID),
            Triple("signed out", signedOut, PLAYER_ID),
        )
        .forEach { (case, reader, userId) ->
          FirebaseEmulatorTestUtils.assertPermissionDenied(case) {
            reader.profile(userId).get().await()
          }
        }
  }

  @Test
  fun aFormerMemberCannotReadTheProfileAnyMore() = runBlocking {
    assertEquals("Game Master", usernameAs(player, GM_ID))

    // What removeUserFromGroup leaves: the group is gone from the player's groupIds.
    FirebaseEmulatorTestUtils.writeUserGroupIdsBypassingRules(gm, PLAYER_ID)

    listOf(
            Triple("the removed player", player, GM_ID),
            Triple("the GM reading the removed player", gm, PLAYER_ID),
        )
        .forEach { (case, reader, userId) ->
          FirebaseEmulatorTestUtils.assertPermissionDenied(case) {
            reader.profile(userId).get().await()
          }
        }
  }

  // ========================================== list

  @Test
  fun profilesCannotBeListed() = runBlocking {
    FirebaseEmulatorTestUtils.assertPermissionDenied("all profiles") {
      player.collection("profiles").get().await()
    }
    FirebaseEmulatorTestUtils.assertPermissionDenied("the profiles of a group's members") {
      player.collection("profiles").whereEqualTo("username", "Game Master").get().await()
    }
  }

  // ========================================== write

  @Test
  fun aMemberCannotWriteAnotherMembersProfile() = runBlocking {
    FirebaseEmulatorTestUtils.assertPermissionDenied("update") {
      player.profile(GM_ID).set(mapOf("bio" to "Hacked"), SetOptions.merge()).await()
    }
    FirebaseEmulatorTestUtils.assertPermissionDenied("create") {
      player.profile(OUTSIDER_ID + "-new").set(profileOf("Fake")).await()
    }
    FirebaseEmulatorTestUtils.assertPermissionDenied("delete") {
      player.profile(GM_ID).delete().await()
    }

    assertEquals("", gm.profile(GM_ID).get().await().getString("bio"))
  }
}
