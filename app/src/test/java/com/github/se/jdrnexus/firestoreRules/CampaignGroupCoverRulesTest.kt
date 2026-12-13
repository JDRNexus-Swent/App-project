// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.firestoreRules

import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.Placement
import com.github.se.jdrnexus.utils.FirebaseEmulatorTestUtils
import com.google.firebase.firestore.FieldValue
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
 * Security rules of the group's cover, `campaign_groups/{groupId}.coverImageId`
 * (DATA_ARCHITECTURE.md §1.11), on the Firestore emulator started with the project rules ("firebase
 * emulators:exec --only auth,firestore"). Only the Game Master sets it, alone in its write, to ""
 * or to an IMAGE document shared and visible in the group; a new group has none.
 */
@RunWith(RobolectricTestRunner::class)
class CampaignGroupCoverRulesTest {

  companion object {
    private const val GM_ID = "gm"
    private const val PLAYER_ID = "player"
    // Signed in, member of no group.
    private const val OUTSIDER_ID = "outsider"
  }

  private val run = UUID.randomUUID().toString()
  private val groupId = "$run-group"
  private val otherGroupId = "$run-other"
  private val newGroupId = "$run-new"

  // An image of the group players see, one hidden there, one of another group, and a lore.
  private val visibleImage = "$run-visible"
  private val hiddenImage = "$run-hidden"
  private val otherGroupImage = "$run-elsewhere"
  private val lore = "$run-lore"

  private lateinit var gm: FirebaseFirestore
  private lateinit var player: FirebaseFirestore
  private lateinit var outsider: FirebaseFirestore

  private fun FirebaseFirestore.group(id: String = groupId) =
      collection("campaign_groups").document(id)

  private fun file(
      id: String,
      inGroup: String = groupId,
      isHidden: Boolean = false,
      type: DocumentType = DocumentType.IMAGE,
  ) =
      JDRFile(
          id = id,
          name = id,
          ownerId = PLAYER_ID,
          sharedGroupsIds = listOf(inGroup),
          placements = mapOf(inGroup to Placement(inGroup, isHidden)),
          type = type,
          content = if (type == DocumentType.IMAGE) "images/$PLAYER_ID/$id" else "",
      )

  @Before
  fun setUp() {
    gm = FirebaseEmulatorTestUtils.signInAs(GM_ID)
    player = FirebaseEmulatorTestUtils.signInAs(PLAYER_ID)
    outsider = FirebaseEmulatorTestUtils.signInAs(OUTSIDER_ID)
    runBlocking {
      FirebaseEmulatorTestUtils.writeGroupWithMembersBypassingRules(gm, groupId, GM_ID, PLAYER_ID)
      FirebaseEmulatorTestUtils.writeAllBypassingRules(
          gm,
          mapOf(
              "documents/$visibleImage" to file(visibleImage),
              "documents/$hiddenImage" to file(hiddenImage, isHidden = true),
              "documents/$otherGroupImage" to file(otherGroupImage, inGroup = otherGroupId),
              "documents/$lore" to file(lore, type = DocumentType.TEXT),
          ),
      )
    }
  }

  @After
  fun tearDown() = runBlocking {
    FirebaseEmulatorTestUtils.tearDown(gm, "campaign_groups", "documents", "users")
  }

  private suspend fun storedCover(id: String = groupId) =
      FirebaseEmulatorTestUtils.readBypassingRules(gm, "campaign_groups/$id", Map::class.java)
          ?.get("coverImageId")

  private suspend fun setCover(client: FirebaseFirestore, value: Any) {
    client.group().update("coverImageId", value).await()
  }

  @Test
  fun theGameMasterSetsAVisibleImageOfTheGroupThenRemovesIt() = runBlocking {
    setCover(gm, visibleImage)
    assertEquals(visibleImage, storedCover())

    setCover(gm, "")
    assertEquals("", storedCover())
  }

  @Test
  fun aPlayerCannotSetOrRemoveTheCover() = runBlocking {
    FirebaseEmulatorTestUtils.assertPermissionDenied("player sets") {
      setCover(player, visibleImage)
    }
    FirebaseEmulatorTestUtils.assertPermissionDenied("player removes") { setCover(player, "") }
    FirebaseEmulatorTestUtils.assertPermissionDenied("outsider") { setCover(outsider, "") }
    assertEquals(null, storedCover())
  }

  @Test
  fun onlyAnImageSharedAndVisibleInTheGroupIsAccepted() = runBlocking {
    FirebaseEmulatorTestUtils.assertPermissionDenied("hidden image") { setCover(gm, hiddenImage) }
    FirebaseEmulatorTestUtils.assertPermissionDenied("image of another group") {
      setCover(gm, otherGroupImage)
    }
    FirebaseEmulatorTestUtils.assertPermissionDenied("not an image") { setCover(gm, lore) }
    FirebaseEmulatorTestUtils.assertPermissionDenied("missing document") {
      setCover(gm, "$run-missing")
    }
    FirebaseEmulatorTestUtils.assertPermissionDenied("not a string") { setCover(gm, 5) }
    assertEquals(null, storedCover())
  }

  @Test
  fun theCoverChangesAlone() = runBlocking {
    FirebaseEmulatorTestUtils.assertPermissionDenied("with the description") {
      gm.group().update(mapOf("coverImageId" to visibleImage, "description" to "New")).await()
    }
    assertEquals(null, storedCover())
  }

  private suspend fun create(cover: String) {
    val batch = outsider.batch()
    batch.set(
        outsider.group(newGroupId),
        mapOf(
            "id" to newGroupId,
            "name" to "The Drowned Keep",
            "description" to "",
            "gameMasterId" to OUTSIDER_ID,
            "participantIds" to listOf(OUTSIDER_ID),
            "coverImageId" to cover,
        ),
    )
    batch.set(
        outsider.collection("documents").document(newGroupId),
        FirebaseEmulatorTestUtils.groupRootOf(newGroupId, OUTSIDER_ID, "The Drowned Keep"),
    )
    batch.set(
        outsider.collection("users").document(OUTSIDER_ID),
        mapOf("groupIds" to FieldValue.arrayUnion(newGroupId)),
        SetOptions.merge(),
    )
    batch.commit().await()
  }

  @Test
  fun aNewGroupMayOnlyHaveNoCover() = runBlocking {
    FirebaseEmulatorTestUtils.assertPermissionDenied("created with a cover") {
      create(visibleImage)
    }

    create("")
    assertEquals("", storedCover(newGroupId))
  }
}
