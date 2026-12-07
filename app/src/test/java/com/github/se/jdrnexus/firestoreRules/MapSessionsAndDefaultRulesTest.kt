// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.firestoreRules

import com.github.se.jdrnexus.utils.FirebaseEmulatorTestUtils
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Security rules of `map_sessions` (any signed-in user reads; only the group's Game Master writes
 * the listing whose id is the group id) and of the final `match /{document=**}` (everything not
 * matched above is denied), on the Firestore emulator started with the project rules ("firebase
 * emulators:exec --only auth,firestore").
 */
@RunWith(RobolectricTestRunner::class)
class MapSessionsAndDefaultRulesTest {

  companion object {
    private const val USER_ID = "map-user"
    private const val GM_ID = "map-gm"
    private const val PLAYER_ID = "map-player"
    private const val SESSION_ID = "session"
    private const val UNKNOWN_COLLECTION = "unknown_collection"
    // A listing as the repository writes it: exactly these fields, each within its limit.
    private val SESSION: Map<String, Any> =
        mapOf(
            "coordinates" to GeoPoint(46.52, 6.63),
            "geohash" to "u0m",
            "dateTime" to Timestamp(1_800_000_000, 0),
            "title" to "Friday one-shot",
            "gameMasterName" to "Mira",
            "gameSystem" to "Pathfinder",
            "availableSeats" to 2,
            "placeName" to "Lausanne",
        )
  }

  private lateinit var user: FirebaseFirestore

  @Before
  fun setUp() {
    user = FirebaseEmulatorTestUtils.signInAs(USER_ID)
  }

  @After
  fun tearDown() = runBlocking {
    FirebaseEmulatorTestUtils.tearDown(user, "map_sessions", "campaign_groups", UNKNOWN_COLLECTION)
  }

  // Signs in as the Game Master of the group whose id is SESSION_ID, with a player in it.
  private suspend fun signInAsGameMaster(): FirebaseFirestore {
    val gm = FirebaseEmulatorTestUtils.signInAs(GM_ID)
    FirebaseEmulatorTestUtils.writeGroupBypassingRules(
        gm,
        SESSION_ID,
        GM_ID,
        listOf(GM_ID, PLAYER_ID),
    )
    return gm
  }

  @Test
  fun signedInUsersCanReadMapSessions() = runBlocking {
    FirebaseEmulatorTestUtils.writeBypassingRules(user, "map_sessions/$SESSION_ID", SESSION)

    assertEquals(
        "Friday one-shot",
        user.collection("map_sessions").document(SESSION_ID).get().await().getString("title"),
    )
    assertEquals(
        listOf(SESSION_ID),
        user.collection("map_sessions").get().await().documents.map { it.id },
    )
  }

  @Test
  fun signedOutUsersCannotReadMapSessions() = runBlocking {
    FirebaseEmulatorTestUtils.writeBypassingRules(user, "map_sessions/$SESSION_ID", SESSION)
    val signedOut = FirebaseEmulatorTestUtils.signedOutFirestore()

    FirebaseEmulatorTestUtils.assertPermissionDenied {
      signedOut.collection("map_sessions").get().await()
    }
  }

  @Test
  fun onlyTheGroupGameMasterCanWriteItsListing() = runBlocking {
    // The listing's id is the id of the group whose session it shows.
    val gm = signInAsGameMaster()
    val player = FirebaseEmulatorTestUtils.signInAs(PLAYER_ID)
    val others = listOf("player" to player, "stranger" to user)
    others.forEach { (case, client) ->
      FirebaseEmulatorTestUtils.assertPermissionDenied("$case create") {
        client.collection("map_sessions").document(SESSION_ID).set(SESSION).await()
      }
    }
    // No group has this id, so nobody is its Game Master.
    FirebaseEmulatorTestUtils.assertPermissionDenied("listing of no group") {
      gm.collection("map_sessions").document("new").set(SESSION).await()
    }
    assertEquals(
        emptyList<String>(),
        FirebaseEmulatorTestUtils.documentIdsBypassingRules(user, "map_sessions"),
    )

    val listing = gm.collection("map_sessions").document(SESSION_ID)
    listing.set(SESSION).await()
    others.forEach { (case, client) ->
      val theirs = client.collection("map_sessions").document(SESSION_ID)
      FirebaseEmulatorTestUtils.assertPermissionDenied("$case update") {
        theirs.update("title", "Cancelled").await()
      }
      FirebaseEmulatorTestUtils.assertPermissionDenied("$case delete") { theirs.delete().await() }
    }
    assertEquals("Friday one-shot", listing.get().await().getString("title"))

    listing.update("title", "Saturday one-shot").await()
    assertEquals("Saturday one-shot", listing.get().await().getString("title"))
    listing.delete().await()
    assertEquals(
        emptyList<String>(),
        FirebaseEmulatorTestUtils.documentIdsBypassingRules(user, "map_sessions"),
    )
  }

  @Test
  fun theGameMasterCanWriteAListingWithEveryTextAtItsLimitAndDeleteIt() = runBlocking {
    val gm = signInAsGameMaster()
    val atTheLimits =
        SESSION +
            mapOf(
                "geohash" to "0".repeat(12),
                "title" to "t".repeat(100),
                "gameMasterName" to "m".repeat(100),
                "gameSystem" to "s".repeat(100),
                "placeName" to "p".repeat(200),
            )
    val listing = gm.collection("map_sessions").document(SESSION_ID)

    listing.set(atTheLimits).await()

    assertEquals(
        listOf(SESSION_ID),
        FirebaseEmulatorTestUtils.documentIdsBypassingRules(gm, "map_sessions"),
    )
    listing.delete().await()
    assertEquals(
        emptyList<String>(),
        FirebaseEmulatorTestUtils.documentIdsBypassingRules(gm, "map_sessions"),
    )
  }

  @Test
  fun aListingWithADescriptionUpTo500CharactersIsAccepted() = runBlocking {
    val gm = signInAsGameMaster()
    val listing = gm.collection("map_sessions").document(SESSION_ID)
    val withDescription = SESSION - "gameSystem" + ("description" to "d".repeat(500))

    listing.set(withDescription).await()

    FirebaseEmulatorTestUtils.assertPermissionDenied("description above 500") {
      listing.set(withDescription + ("description" to "d".repeat(501))).await()
    }
  }

  @Test
  fun aListingThatDoesNotMatchTheShapeIsDenied() = runBlocking {
    val gm = signInAsGameMaster()

    listOf(
            "extra key" to SESSION + ("host" to "Mira"),
            "missing key" to SESSION - "placeName",
            "seats as a string" to SESSION + ("availableSeats" to "2"),
            "negative seats" to SESSION + ("availableSeats" to -1),
            "fractional seats" to SESSION + ("availableSeats" to 2.5),
            "coordinates as a string" to SESSION + ("coordinates" to "46.52, 6.63"),
            "date as a string" to SESSION + ("dateTime" to "2027-01-15"),
            "title above 100" to SESSION + ("title" to "t".repeat(101)),
            "Game Master name above 100" to SESSION + ("gameMasterName" to "m".repeat(101)),
            "game system above 100" to SESSION + ("gameSystem" to "s".repeat(101)),
            "geohash above 12" to SESSION + ("geohash" to "0".repeat(13)),
            "place above 200" to SESSION + ("placeName" to "p".repeat(201)),
        )
        .forEach { (case, listing) ->
          FirebaseEmulatorTestUtils.assertPermissionDenied(case) {
            gm.collection("map_sessions").document(SESSION_ID).set(listing).await()
          }
        }

    assertEquals(
        emptyList<String>(),
        FirebaseEmulatorTestUtils.documentIdsBypassingRules(gm, "map_sessions"),
    )
  }

  @Test
  fun anyOtherCollectionIsDenied() = runBlocking {
    FirebaseEmulatorTestUtils.writeBypassingRules(user, "$UNKNOWN_COLLECTION/existing", SESSION)
    val collection = user.collection(UNKNOWN_COLLECTION)

    FirebaseEmulatorTestUtils.assertPermissionDenied("get") {
      collection.document("existing").get().await()
    }
    FirebaseEmulatorTestUtils.assertPermissionDenied("list") { collection.get().await() }
    FirebaseEmulatorTestUtils.assertPermissionDenied("create") {
      collection.document("new").set(SESSION).await()
    }

    assertEquals(
        listOf("existing"),
        FirebaseEmulatorTestUtils.documentIdsBypassingRules(user, UNKNOWN_COLLECTION),
    )
  }
}
