// Co-authored-by: OpenAI Codex
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.map

import com.firebase.geofire.GeoFireUtils
import com.firebase.geofire.GeoLocation
import com.github.se.jdrnexus.model.map.MapRepositoryFirestore.Companion.GEOHASH_FIELD
import com.github.se.jdrnexus.model.map.MapRepositoryFirestore.Companion.MAP_SESSIONS_COLLECTION
import com.github.se.jdrnexus.utils.FirebaseEmulatorTestUtils
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Date
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Those tests use the Firestore emulator with the project security rules; start it with "firebase
 * emulators:exec --only auth,firestore".
 */
@RunWith(RobolectricTestRunner::class)
class MapRepositoryFirestoreTest {

  private lateinit var firestore: FirebaseFirestore
  private lateinit var repository: MapRepositoryFirestore

  @Before
  fun setUp() {
    firestore = FirebaseEmulatorTestUtils.signInAs(USER_ID)
    repository = MapRepositoryFirestore(firestore, ZoneOffset.UTC) { NOW }
    runBlocking { FirebaseEmulatorTestUtils.clearCollection(firestore, MAP_SESSIONS_COLLECTION) }
  }

  @After
  fun tearDown() {
    runBlocking { FirebaseEmulatorTestUtils.tearDown(firestore, MAP_SESSIONS_COLLECTION) }
  }

  private fun session(
      coordinates: GeoPoint = GeoPoint(0.0, 0.0),
      date: String = "2026-11-05T18:30:00Z",
      overrides: Map<String, Any?> = emptyMap(),
  ): Map<String, Any?> =
      mapOf(
          "coordinates" to coordinates,
          // Stored the way publishing a listing must store it.
          GEOHASH_FIELD to
              GeoFireUtils.getGeoHashForLocation(
                  GeoLocation(coordinates.latitude, coordinates.longitude)
              ),
          "title" to "Campaign",
          "gameMasterName" to "Alex",
          "description" to "A grim campaign",
          "dateTime" to Timestamp(Date.from(Instant.parse(date))),
          "availableSeats" to 2L,
      ) + overrides

  private fun seed(vararg sessions: Pair<String, Map<String, Any?>>) = runBlocking {
    sessions.forEach { (id, data) ->
      // Clients cannot write listings (security rules), so the test setup bypasses them.
      FirebaseEmulatorTestUtils.writeBypassingRules(
          firestore,
          "$MAP_SESSIONS_COLLECTION/$id",
          data,
      )
    }
  }

  @Test
  fun loadsAllFieldsWithoutDistanceWhenNoLocationIsGiven() = runBlocking {
    seed("one" to session())

    val expected =
        MapGame(
            id = "one",
            latitude = 0.0,
            longitude = 0.0,
            title = "Campaign",
            gameMasterName = "Alex",
            dateTime = LocalDateTime.of(2026, 11, 5, 18, 30),
            availableSeats = 2,
            description = "A grim campaign",
        )
    assertEquals(listOf(expected), repository.loadGamesNear(null))
  }

  @Test
  fun aListingWithoutADescriptionReadsItAsEmpty() = runBlocking {
    seed("one" to session(overrides = mapOf("description" to null)))

    assertEquals("", repository.loadGamesNear(null).single().description)
  }

  @Test
  fun aListingWithABlankGameMasterNameIsKeptWithThatName() = runBlocking {
    seed("one" to session(overrides = mapOf("gameMasterName" to "")))

    assertEquals(listOf(""), repository.loadGamesNear(null).map { it.gameMasterName })
  }

  @Test
  fun theListingPlaceIsRead() = runBlocking {
    seed("one" to session(overrides = mapOf("placeName" to "EPFL")))

    assertEquals("EPFL", repository.loadGamesNear(null).single().placeName)
  }

  @Test
  fun aListingWithoutAPlaceReadsItAsEmpty() = runBlocking {
    seed("one" to session(overrides = mapOf("placeName" to null)))

    assertEquals("", repository.loadGamesNear(null).single().placeName)
  }

  @Test
  fun sessionsThatAlreadyStartedAreExcluded() = runBlocking {
    seed(
        "past" to session(date = "2026-10-31T23:59:00Z"),
        "upcoming" to session(date = "2026-11-01T00:00:00Z"),
    )

    assertEquals(listOf("upcoming"), repository.loadGamesNear(null).map { it.id })
  }

  @Test
  fun fractionalSeatsRoundDown() = runBlocking {
    seed("decimal" to session(overrides = mapOf("availableSeats" to 2.7)))

    assertEquals(2, repository.loadGamesNear(null).single().availableSeats)
  }

  @Test
  fun withoutLocationGamesAreSortedByDate() = runBlocking {
    seed(
        "later" to session(date = "2026-12-01T10:00:00Z"),
        "sooner" to session(date = "2026-11-10T10:00:00Z"),
    )

    assertEquals(listOf("sooner", "later"), repository.loadGamesNear(null).map { it.id })
  }

  @Test
  fun withLocationOnlySessionsInsideTheRadiusAreReturnedNearestFirst() = runBlocking {
    seed(
        "outside" to session(GeoPoint(0.0, 1.0)), // About 111 km away.
        "inside" to session(GeoPoint(0.0, 0.2)), // About 22 km away.
        "here" to session(GeoPoint(0.0, 0.0)),
    )

    val games = repository.loadGamesNear(MapLocation(0.0, 0.0))

    assertEquals(listOf("here", "inside"), games.map { it.id })
    assertEquals(0.0, games[0].distanceKm!!, 0.001)
    assertEquals(22.24, games[1].distanceKm!!, 0.1)
  }

  @Test
  fun radiusCrossesTheDateLine() = runBlocking {
    seed("across" to session(GeoPoint(0.0, -179.9)))

    assertEquals(
        22.24,
        repository.loadGamesNear(MapLocation(0.0, 179.9)).single().distanceKm!!,
        0.1,
    )
  }

  @Test
  fun withLocationSessionsThatAlreadyStartedAreExcluded() = runBlocking {
    seed(
        "past" to session(date = "2026-10-31T23:59:00Z"),
        "upcoming" to session(date = "2026-11-01T00:00:00Z"),
    )

    assertEquals(listOf("upcoming"), repository.loadGamesNear(MapLocation(0.0, 0.0)).map { it.id })
  }

  @Test
  fun listingsWithoutGeohashAreNotFoundAroundALocation() = runBlocking {
    seed("unindexed" to session(overrides = mapOf(GEOHASH_FIELD to null)))

    assertTrue(repository.loadGamesNear(MapLocation(0.0, 0.0)).isEmpty())
    assertEquals(listOf("unindexed"), repository.loadGamesNear(null).map { it.id })
  }

  @Test
  fun emptyCollectionReturnsNoGames() = runBlocking {
    assertTrue(repository.loadGamesNear(null).isEmpty())
  }

  @Test
  fun malformedListingsAreSkipped() = runBlocking {
    val invalidFields =
        listOf(
            mapOf("coordinates" to null),
            mapOf("title" to " "),
            mapOf("gameMasterName" to 1L),
            mapOf("dateTime" to "tomorrow"),
            mapOf("availableSeats" to -1L),
            mapOf("availableSeats" to -0.5),
            mapOf("availableSeats" to Double.NaN),
        )
    seed(
        "valid" to session(overrides = mapOf("availableSeats" to 0L)),
        *invalidFields
            .mapIndexed { index, fields -> "invalid$index" to session(overrides = fields) }
            .toTypedArray(),
    )

    val game = repository.loadGamesNear(null).single()
    assertEquals("valid", game.id)
    assertEquals(0, game.availableSeats)
    assertNull(game.distanceKm)
  }

  private companion object {
    /** Fixed clock: every seeded session is upcoming unless a test says otherwise. */
    val NOW: Instant = Instant.parse("2026-11-01T00:00:00Z")

    // Any signed-in user may read the listings.
    const val USER_ID = "map-reader"
  }
}
