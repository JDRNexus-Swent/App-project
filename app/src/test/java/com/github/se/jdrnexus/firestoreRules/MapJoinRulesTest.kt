// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.firestoreRules

import com.github.se.jdrnexus.utils.FirebaseEmulatorTestUtils
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Security rules of joining a group from its Map listing (DATA_ARCHITECTURE.md, 1.10): a signed-in
 * user who is not a member adds only themselves to `campaign_groups/{id}.participantIds`, adds the
 * group to their `users` document, and takes exactly one seat of both the listing
 * `map_sessions/{id}` and the session `campaign_groups/{id}/sessions/next`, in one write, while the
 * listing has a free seat and its session has not started. Runs on the Firestore emulator started
 * with the project rules ("firebase emulators:exec --only auth,firestore").
 */
@RunWith(RobolectricTestRunner::class)
class MapJoinRulesTest {

  companion object {
    private const val GROUP_ID = "map-join-group"
    private const val GM_ID = "map-join-gm"
    private const val JOINER_ID = "map-join-joiner"
    private const val OTHER_ID = "map-join-other"
    private const val PLAYER_ID = "map-join-player"
    private const val LISTING_PATH = "map_sessions/$GROUP_ID"
    private const val SESSION_PATH = "campaign_groups/$GROUP_ID/sessions/next"
    private const val ONE_DAY_SECONDS = 86_400L
  }

  private lateinit var gm: FirebaseFirestore

  @Before
  fun setUp() {
    gm = FirebaseEmulatorTestUtils.signInAs(GM_ID)
  }

  @After
  fun tearDown() = runBlocking {
    FirebaseEmulatorTestUtils.tearDown(
        gm,
        "campaign_groups/$GROUP_ID/sessions",
        "campaign_groups",
        "map_sessions",
        "users",
    )
  }

  // Seeds the group run by GM_ID (its only member), its next session and, unless [listed] is
  // false, its listing, each with [seats] free seats and a session starting at [dateTime].
  private suspend fun seedGroup(
      seats: Long = 2,
      dateTime: Timestamp = Timestamp(Timestamp.now().seconds + ONE_DAY_SECONDS, 0),
      listed: Boolean = true,
  ) {
    FirebaseEmulatorTestUtils.writeGroupBypassingRules(gm, GROUP_ID, GM_ID, listOf(GM_ID))
    FirebaseEmulatorTestUtils.writeUserGroupIdsBypassingRules(gm, GM_ID, GROUP_ID)
    FirebaseEmulatorTestUtils.writeBypassingRules(
        gm,
        SESSION_PATH,
        mapOf("freeSeats" to seats, "dateTime" to dateTime, "showOnMap" to listed),
    )
    if (listed) {
      FirebaseEmulatorTestUtils.writeBypassingRules(
          gm,
          LISTING_PATH,
          mapOf(
              "coordinates" to GeoPoint(46.52, 6.57),
              "geohash" to "u0k8",
              "dateTime" to dateTime,
              "title" to "The Lantern Below",
              "gameMasterName" to "Mira",
              "description" to "",
              "availableSeats" to seats,
              "placeName" to "EPFL",
          ),
      )
    }
  }

  // The join write as [client] (signed in as [userId]) sends it: [participants] as the member
  // list, plus [groupExtra] in the same group update; the user's group list unless [writeUser] is
  // false; the listing's seats set to [listingSeats] (skipped when null), plus [listingExtra]; and
  // the session's seats changed by [sessionDelta] (skipped when null).
  private suspend fun join(
      client: FirebaseFirestore,
      userId: String,
      listingSeats: Long?,
      sessionDelta: Long? = -1,
      participants: Any = FieldValue.arrayUnion(userId),
      groupExtra: Map<String, Any> = emptyMap(),
      listingExtra: Map<String, Any> = emptyMap(),
      writeUser: Boolean = true,
  ) {
    val batch = client.batch()
    batch.update(
        client.document("campaign_groups/$GROUP_ID"),
        mapOf("participantIds" to participants) + groupExtra,
    )
    if (writeUser) {
      batch.set(
          client.document("users/$userId"),
          mapOf("groupIds" to FieldValue.arrayUnion(GROUP_ID)),
          SetOptions.merge(),
      )
    }
    listingSeats?.let {
      batch.update(client.document(LISTING_PATH), mapOf("availableSeats" to it) + listingExtra)
    }
    sessionDelta?.let {
      batch.update(client.document(SESSION_PATH), "freeSeats", FieldValue.increment(it))
    }
    batch.commit().await()
  }

  private suspend fun stored(path: String, field: String): Any? =
      FirebaseEmulatorTestUtils.readBypassingRules(gm, path, Map::class.java)?.get(field)

  private suspend fun seatsOf(path: String, field: String): Long =
      (stored(path, field) as Number).toLong()

  @Test
  fun aUserJoinsTakingOneSeatOfTheListingAndTheSession() = runBlocking {
    seedGroup(seats = 2)
    val joiner = FirebaseEmulatorTestUtils.signInAs(JOINER_ID)

    join(joiner, JOINER_ID, listingSeats = 1)

    assertEquals(
        listOf(GM_ID, JOINER_ID),
        stored("campaign_groups/$GROUP_ID", "participantIds"),
    )
    assertEquals(listOf(GROUP_ID), FirebaseEmulatorTestUtils.userGroupIds(JOINER_ID))
    assertEquals(1L, seatsOf(LISTING_PATH, "availableSeats"))
    assertEquals(1L, seatsOf(SESSION_PATH, "freeSeats"))
  }

  @Test
  fun theLastSeatGoesToOneUserOnly() = runBlocking {
    seedGroup(seats = 1)
    val first = FirebaseEmulatorTestUtils.signInAs(JOINER_ID)
    val second = FirebaseEmulatorTestUtils.signInAs(OTHER_ID)

    join(first, JOINER_ID, listingSeats = 0)
    // The second user read 1 seat before the first one joined.
    FirebaseEmulatorTestUtils.assertPermissionDenied { join(second, OTHER_ID, listingSeats = 0) }

    assertEquals(
        listOf(GM_ID, JOINER_ID),
        stored("campaign_groups/$GROUP_ID", "participantIds"),
    )
    assertEquals(0L, seatsOf(LISTING_PATH, "availableSeats"))
    assertEquals(0L, seatsOf(SESSION_PATH, "freeSeats"))
  }

  @Test
  fun joiningIsDeniedWhenFullStartedOrUnlisted() = runBlocking {
    val joiner = FirebaseEmulatorTestUtils.signInAs(JOINER_ID)

    seedGroup(seats = 0)
    FirebaseEmulatorTestUtils.assertPermissionDenied("full") {
      join(joiner, JOINER_ID, listingSeats = 0)
    }
    // A client of its own could count one seat below zero: still full.
    FirebaseEmulatorTestUtils.assertPermissionDenied("full, below zero") {
      join(joiner, JOINER_ID, listingSeats = -1)
    }

    seedGroup(seats = 2, dateTime = Timestamp(Timestamp.now().seconds - ONE_DAY_SECONDS, 0))
    FirebaseEmulatorTestUtils.assertPermissionDenied("started") {
      join(joiner, JOINER_ID, listingSeats = 1)
    }

    FirebaseEmulatorTestUtils.deleteBypassingRules(gm, LISTING_PATH)
    seedGroup(seats = 2, listed = false)
    FirebaseEmulatorTestUtils.assertPermissionDenied("unlisted") {
      join(joiner, JOINER_ID, listingSeats = null)
    }

    assertEquals(listOf(GM_ID), stored("campaign_groups/$GROUP_ID", "participantIds"))
  }

  @Test
  fun aJoinMustTakeExactlyOneSeatFromBoth() = runBlocking {
    seedGroup(seats = 3)
    val joiner = FirebaseEmulatorTestUtils.signInAs(JOINER_ID)

    FirebaseEmulatorTestUtils.assertPermissionDenied("no seat taken") {
      join(joiner, JOINER_ID, listingSeats = null, sessionDelta = null)
    }
    FirebaseEmulatorTestUtils.assertPermissionDenied("two seats taken") {
      join(joiner, JOINER_ID, listingSeats = 1, sessionDelta = -2)
    }
    FirebaseEmulatorTestUtils.assertPermissionDenied("only the listing's seat") {
      join(joiner, JOINER_ID, listingSeats = 2, sessionDelta = null)
    }
    FirebaseEmulatorTestUtils.assertPermissionDenied("only the session's seat") {
      join(joiner, JOINER_ID, listingSeats = null, sessionDelta = -1)
    }

    assertEquals(listOf(GM_ID), stored("campaign_groups/$GROUP_ID", "participantIds"))
    assertEquals(3L, seatsOf(LISTING_PATH, "availableSeats"))
    assertEquals(3L, seatsOf(SESSION_PATH, "freeSeats"))
  }

  @Test
  fun aJoinCannotChangeAnythingElse() = runBlocking {
    seedGroup(seats = 2)
    val joiner = FirebaseEmulatorTestUtils.signInAs(JOINER_ID)

    // Each case is a valid join plus one extra change, so only that change can be refused.
    FirebaseEmulatorTestUtils.assertPermissionDenied("takes over the group") {
      join(joiner, JOINER_ID, listingSeats = 1, groupExtra = mapOf("gameMasterId" to JOINER_ID))
    }
    FirebaseEmulatorTestUtils.assertPermissionDenied("replaces the members") {
      join(joiner, JOINER_ID, listingSeats = 1, participants = listOf(JOINER_ID, JOINER_ID))
    }
    FirebaseEmulatorTestUtils.assertPermissionDenied("rewrites the listing") {
      join(joiner, JOINER_ID, listingSeats = 1, listingExtra = mapOf("title" to "Mine"))
    }
    FirebaseEmulatorTestUtils.assertPermissionDenied("skips the user's group list") {
      join(joiner, JOINER_ID, listingSeats = 1, writeUser = false)
    }

    assertEquals(listOf(GM_ID), stored("campaign_groups/$GROUP_ID", "participantIds"))
    assertEquals(GM_ID, stored("campaign_groups/$GROUP_ID", "gameMasterId"))
    assertEquals("The Lantern Below", stored(LISTING_PATH, "title"))
    assertEquals(2L, seatsOf(LISTING_PATH, "availableSeats"))
  }

  @Test
  fun aMemberCannotTakeASeat() = runBlocking {
    seedGroup(seats = 2)
    FirebaseEmulatorTestUtils.writeGroupWithMembersBypassingRules(gm, GROUP_ID, GM_ID, PLAYER_ID)
    val player = FirebaseEmulatorTestUtils.signInAs(PLAYER_ID)

    FirebaseEmulatorTestUtils.assertPermissionDenied {
      val batch = player.batch()
      batch.update(player.document(LISTING_PATH), "availableSeats", 1L)
      batch.update(player.document(SESSION_PATH), "freeSeats", FieldValue.increment(-1))
      batch.commit().await()
    }

    assertEquals(2L, seatsOf(LISTING_PATH, "availableSeats"))
    assertEquals(2L, seatsOf(SESSION_PATH, "freeSeats"))
  }

  @Test
  fun noOneCanAddSomeoneElseOrTakeASeatWithoutJoining() = runBlocking {
    seedGroup(seats = 2)
    val joiner = FirebaseEmulatorTestUtils.signInAs(JOINER_ID)

    FirebaseEmulatorTestUtils.assertPermissionDenied("someone else") {
      val batch = joiner.batch()
      batch.update(
          joiner.document("campaign_groups/$GROUP_ID"),
          "participantIds",
          FieldValue.arrayUnion(OTHER_ID),
      )
      batch.update(joiner.document(LISTING_PATH), "availableSeats", 1L)
      batch.update(joiner.document(SESSION_PATH), "freeSeats", FieldValue.increment(-1))
      batch.commit().await()
    }
    FirebaseEmulatorTestUtils.assertPermissionDenied("listing seat alone") {
      joiner.document(LISTING_PATH).update("availableSeats", 1L).await()
    }
    FirebaseEmulatorTestUtils.assertPermissionDenied("session seat alone") {
      joiner.document(SESSION_PATH).update("freeSeats", FieldValue.increment(-1)).await()
    }
    FirebaseEmulatorTestUtils.assertPermissionDenied("listing title") {
      joiner.document(LISTING_PATH).update("title", "Mine").await()
    }

    assertEquals(listOf(GM_ID), stored("campaign_groups/$GROUP_ID", "participantIds"))
    assertEquals(2L, seatsOf(LISTING_PATH, "availableSeats"))
    assertEquals(2L, seatsOf(SESSION_PATH, "freeSeats"))
  }

  @Test
  fun theGameMasterStillWritesTheListingAndSession() = runBlocking {
    seedGroup(seats = 2)

    gm.document(LISTING_PATH).update("availableSeats", 5L).await()
    gm.document(SESSION_PATH).update("freeSeats", 5L).await()

    assertEquals(5L, seatsOf(LISTING_PATH, "availableSeats"))
    assertEquals(5L, seatsOf(SESSION_PATH, "freeSeats"))
  }
}
