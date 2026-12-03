// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.functions

import com.github.se.jdrnexus.utils.FirebaseEmulatorTestUtils
import com.google.firebase.firestore.FirebaseFirestore
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Cloud Functions of `functions/index.js`, run by the Functions emulator ("firebase emulators:exec
 * --only auth,firestore,functions"). Firestore starts them after a deletion, so each test deletes a
 * document, then waits until the function has deleted what is under it.
 *
 * The data is written in the emulators' own project
 * ([FirebaseEmulatorTestUtils.emulatorProjectFirestore]), bypassing the rules: the functions react
 * to any deletion, whoever makes it.
 */
@RunWith(RobolectricTestRunner::class)
class GroupCleanupFunctionsTest {

  companion object {
    // The Functions emulator loads the functions on their first call, which takes a few seconds.
    private const val FUNCTION_TIMEOUT_MS = 60_000L

    // How long a document that must stay is watched after the function has deleted its target.
    private const val STAYS_CHECK_MS = 2_000L

    // What a group stores under itself (the sessions document is the planned session, #364), plus
    // a sub-collection the app does not use: the function must delete any sub-collection.
    private val GROUP_DOCUMENTS =
        listOf(
            "dice_rolls/roll",
            "activities/activity",
            "gm_data/session",
            "gm_lore/lore",
            "sessions/next",
            "unknown_collection/document",
        )
  }

  private val groupId = UUID.randomUUID().toString()
  private val otherGroupId = UUID.randomUUID().toString()
  private val code = UUID.randomUUID().toString()
  private val otherCode = UUID.randomUUID().toString()

  private lateinit var firestore: FirebaseFirestore

  private suspend fun write(path: String) =
      FirebaseEmulatorTestUtils.writeBypassingRules(firestore, path, mapOf("test" to true))

  // Deletes only the document at [path], as the app does: its sub-collections stay. This only
  // starts the function under test, which must then delete them.
  private suspend fun deleteToStartTheFunction(path: String) =
      FirebaseEmulatorTestUtils.deleteBypassingRules(firestore, path)

  private suspend fun exists(path: String) =
      FirebaseEmulatorTestUtils.readBypassingRules(firestore, path, Map::class.java) != null

  // Writes a group with a document in each of its sub-collections and its Map listing.
  private suspend fun writeGroupWithData(id: String) {
    write("campaign_groups/$id")
    GROUP_DOCUMENTS.forEach { write("campaign_groups/$id/$it") }
    write("map_sessions/$id")
  }

  private suspend fun waitUntilDeleted(path: String) =
      FirebaseEmulatorTestUtils.pumpMainLooperUntil(
          timeoutMs = FUNCTION_TIMEOUT_MS,
          timeoutMessage = { "$path was not deleted" },
      ) {
        !exists(path)
      }

  @Before
  fun setUp() {
    // Before the check below, because tearDown also runs when setUp fails.
    firestore = FirebaseEmulatorTestUtils.emulatorProjectFirestore()
    assertTrue(
        "The Functions emulator is not running. Start the emulators with " +
            "--only auth,firestore,functions",
        FirebaseEmulatorTestUtils.isFunctionsEmulatorRunning(),
    )
    runBlocking {
      writeGroupWithData(groupId)
      writeGroupWithData(otherGroupId)
      write("invitations/$code")
      write("invitations/$code/redemptions/player")
      write("invitations/$otherCode")
      write("invitations/$otherCode/redemptions/player")
    }
  }

  @After
  fun tearDown() = runBlocking {
    val groupPaths =
        listOf(groupId, otherGroupId).flatMap { id ->
          GROUP_DOCUMENTS.map { "campaign_groups/$id/${it.substringBefore('/')}" }
        }
    val invitationPaths = listOf(code, otherCode).map { "invitations/$it/redemptions" }
    FirebaseEmulatorTestUtils.tearDown(
        firestore,
        *(groupPaths + invitationPaths).toTypedArray(),
        "campaign_groups",
        "map_sessions",
        "invitations",
    )
  }

  @Test
  fun deletingAGroupDeletesEverythingUnderItAndItsMapListing() = runBlocking {
    deleteToStartTheFunction("campaign_groups/$groupId")

    GROUP_DOCUMENTS.forEach { waitUntilDeleted("campaign_groups/$groupId/$it") }
    waitUntilDeleted("map_sessions/$groupId")
  }

  @Test
  fun deletingAGroupKeepsTheDataOfTheOtherGroups() = runBlocking {
    deleteToStartTheFunction("campaign_groups/$groupId")
    // The listing is deleted first, then the group's documents: once they are gone, the function
    // has finished.
    GROUP_DOCUMENTS.forEach { waitUntilDeleted("campaign_groups/$groupId/$it") }

    val kept =
        GROUP_DOCUMENTS.map { "campaign_groups/$otherGroupId/$it" } +
            "campaign_groups/$otherGroupId" +
            "map_sessions/$otherGroupId"
    assertEquals(kept, kept.filter { exists(it) })
  }

  @Test
  fun deletingAnInvitationDeletesItsRedemptionsOnly() = runBlocking {
    deleteToStartTheFunction("invitations/$code")

    waitUntilDeleted("invitations/$code/redemptions/player")
    // Nothing marks the end of the function here: check for a while that the other one stays.
    val end = System.currentTimeMillis() + STAYS_CHECK_MS
    while (System.currentTimeMillis() < end) {
      assertTrue(
          "Another invitation's redemption must stay",
          exists("invitations/$otherCode/redemptions/player"),
      )
      delay(100)
    }
  }
}
