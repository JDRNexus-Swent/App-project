// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.plannedSession

import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.map.MapGame
import com.github.se.jdrnexus.model.map.MapLocation
import com.github.se.jdrnexus.model.map.MapRepositoryFirestore
import com.github.se.jdrnexus.model.profile.UserProfile
import com.github.se.jdrnexus.utils.FakeProfileRepository
import com.github.se.jdrnexus.utils.FirebaseEmulatorTestUtils
import com.github.se.jdrnexus.utils.waitFor
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import io.mockk.every
import io.mockk.mockk
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Those tests use the Firestore emulator with the project security rules; start it with "firebase
 * emulators:exec --only auth,firestore".
 */
@RunWith(RobolectricTestRunner::class)
class PlannedSessionRepositoryFirestoreTest {

  companion object {
    private const val GM_ID = "session-gm"
    private const val PLAYER_ID = "session-player"
    private const val OUTSIDER_ID = "session-outsider"
    private const val GROUP_NAME = "The Sunken Crown"
    private const val PROFILE_NAME = "Mira"
    private const val SIGN_UP_NAME = "mira42"
    private val NOW = Instant.parse("2026-11-01T00:00:00Z")
  }

  // Three groups run by the GM; the player is a member of the first one only.
  private val groupIds = List(3) { UUID.randomUUID().toString() }
  private val groupId = groupIds[0]
  // A group the GM runs that their users document does not list at first.
  private val lateGroupId = UUID.randomUUID().toString()
  private val sessionPath = "campaign_groups/$groupId/sessions/next"
  private val session =
      PlannedSession(
          groupId = groupId,
          dateTime = LocalDateTime.of(2026, 11, 5, 18, 30),
          placeName = "Lausanne",
          latitude = 46.52,
          longitude = 6.63,
          freeSeats = 2,
          showOnMap = true,
      )
  // The session as the repository reads it back, with the names it filled.
  private val named = session.copy(groupName = GROUP_NAME, gameMasterName = PROFILE_NAME)
  // The session document the repository stores for [session].
  private val storedFields =
      mapOf(
          "dateTime" to Timestamp(Instant.parse("2026-11-05T18:30:00Z").epochSecond, 0),
          "placeName" to "Lausanne",
          "coordinates" to GeoPoint(46.52, 6.63),
          "freeSeats" to 2L,
          "showOnMap" to true,
          "groupName" to GROUP_NAME,
          "gameMasterName" to PROFILE_NAME,
      )

  private lateinit var gm: FirebaseFirestore
  private lateinit var repository: PlannedSessionRepositoryFirestore

  @Before
  fun setUp() {
    gm = FirebaseEmulatorTestUtils.signInAs(GM_ID)
    repository = repositoryAs(GM_ID)
    runBlocking {
      groupIds.forEachIndexed { index, id ->
        val members = if (index == 0) listOf(GM_ID, PLAYER_ID) else listOf(GM_ID)
        FirebaseEmulatorTestUtils.writeGroupBypassingRules(gm, id, GM_ID, members, GROUP_NAME)
      }
      FirebaseEmulatorTestUtils.writeUserGroupIdsBypassingRules(gm, GM_ID, *groupIds.toTypedArray())
      FirebaseEmulatorTestUtils.writeUserGroupIdsBypassingRules(gm, PLAYER_ID, groupId)
    }
  }

  @After
  fun tearDown() = runBlocking {
    val sessions = (groupIds + lateGroupId).map { "campaign_groups/$it/sessions" }.toTypedArray()
    FirebaseEmulatorTestUtils.tearDown(gm, *sessions, "map_sessions", "campaign_groups", "users")
  }

  private fun repositoryAs(
      uid: String,
      authUser: AuthUser? = AuthUser(uid, null, SIGN_UP_NAME),
      profile: Result<UserProfile> = Result.success(UserProfile(uid, username = PROFILE_NAME)),
  ): PlannedSessionRepositoryFirestore {
    val auth = mockk<AuthRepository>()
    every { auth.authState } returns flowOf(authUser)
    val profiles = FakeProfileRepository().apply { profileResult = profile }
    val firestore = FirebaseEmulatorTestUtils.signInAs(uid)
    return PlannedSessionRepositoryFirestore(firestore, auth, profiles, ZoneOffset.UTC) { NOW }
  }

  private suspend fun stored(path: String): Map<*, *>? =
      FirebaseEmulatorTestUtils.readBypassingRules(gm, path, Map::class.java)

  private suspend fun storedSession() = stored(sessionPath)

  private suspend fun storedListing() = stored("map_sessions/$groupId")

  private fun Result<*>.sessionError() = (exceptionOrNull() as? PlannedSessionException)?.error

  /**
   * Collects [flow] in the background from [scope]. [awaitLast] waits until the latest value is the
   * expected one, and fails with the flow's error if the flow ended with one. Cancel [job] at the
   * end of the test.
   */
  private class Observed<T>(scope: CoroutineScope, flow: Flow<T>) {
    private val seen = CopyOnWriteArrayList<T>()
    private val failure = AtomicReference<Throwable?>(null)
    val job =
        scope.launch(Dispatchers.Default) {
          try {
            flow.collect { seen.add(it) }
          } catch (e: CancellationException) {
            throw e
          } catch (e: Throwable) {
            failure.set(e)
          }
        }

    suspend fun awaitLast(expected: T) =
        FirebaseEmulatorTestUtils.pumpMainLooperUntil(
            timeoutMessage = { "Emitted: $seen, ended with: ${failure.get()}" }
        ) {
          failure.get()?.let { throw it }
          seen.isNotEmpty() && seen.last() == expected
        }
  }

  @Test
  fun savingWithShowOnMapWritesTheSessionAndTheListingTheMapReads() = runBlocking {
    assertEquals(Result.success(Unit), repository.saveNextSession(session))

    assertEquals(storedFields, storedSession())
    // Exactly the fields MapRepositoryFirestore reads, plus the place's name.
    assertEquals(
        setOf(
            "coordinates",
            "geohash",
            "dateTime",
            "title",
            "gameMasterName",
            "description",
            "availableSeats",
            "placeName",
        ),
        storedListing()?.keys,
    )
    assertEquals("Lausanne", storedListing()?.get("placeName"))
    val map = MapRepositoryFirestore(gm, ZoneOffset.UTC) { NOW }
    val expectedGame =
        MapGame(
            id = groupId,
            latitude = 46.52,
            longitude = 6.63,
            title = GROUP_NAME,
            gameMasterName = PROFILE_NAME,
            dateTime = LocalDateTime.of(2026, 11, 5, 18, 30),
            availableSeats = 2,
            distanceKm = 0.0,
            placeName = "Lausanne",
        )
    assertEquals(listOf(expectedGame), map.loadGamesNear(MapLocation(46.52, 6.63)))
  }

  @Test
  fun savingWithoutShowOnMapRemovesTheListing() = runBlocking {
    repository.saveNextSession(session)

    assertEquals(Result.success(Unit), repository.saveNextSession(session.copy(showOnMap = false)))

    assertNull(storedListing())
    assertEquals(false, storedSession()?.get("showOnMap"))
  }

  @Test
  fun savingAgainReplacesTheSessionAndItsListing() = runBlocking {
    repository.saveNextSession(session)

    repository.saveNextSession(session.copy(placeName = "Geneva", freeSeats = 0))

    val sessions = "campaign_groups/$groupId/sessions"
    assertEquals(listOf("next"), FirebaseEmulatorTestUtils.documentIdsBypassingRules(gm, sessions))
    assertEquals(
        listOf(groupId),
        FirebaseEmulatorTestUtils.documentIdsBypassingRules(gm, "map_sessions"),
    )
    assertEquals("Geneva", storedSession()?.get("placeName"))
    assertEquals(0L, storedListing()?.get("availableSeats"))
  }

  @Test
  fun cancellingRemovesTheSessionAndTheListing() = runBlocking {
    repository.saveNextSession(session)

    assertEquals(Result.success(Unit), repository.cancelNextSession(groupId))

    assertNull(storedSession())
    assertNull(storedListing())
  }

  @Test
  fun cancellingWhenNothingIsPlannedSucceeds() = runBlocking {
    assertEquals(Result.success(Unit), repository.cancelNextSession(groupId))
  }

  @Test
  fun cancellingWithABlankGroupIdIsUnknown() = runBlocking {
    assertEquals(
        PlannedSessionError.UNKNOWN,
        repository.cancelNextSession("").sessionError(),
    )
  }

  @Test
  fun aMemberSeesTheSessionAppearChangeAndDisappear() = runBlocking {
    val player = repositoryAs(PLAYER_ID)
    val observed = Observed(this, player.observeNextSession(groupId))

    observed.awaitLast(null)
    repository.saveNextSession(session)
    observed.awaitLast(named)
    repository.saveNextSession(session.copy(freeSeats = 1))
    observed.awaitLast(named.copy(freeSeats = 1))
    repository.cancelNextSession(groupId)
    observed.awaitLast(null)
    observed.job.cancel()
  }

  @Test
  fun observeNextSessionsEmitsTheSessionsOfSeveralGroupsAndLeavesOutGroupsWithout() = runBlocking {
    repository.saveNextSession(session)
    repository.saveNextSession(session.copy(groupId = groupIds[1]))

    val sessions = repository.observeNextSessions(groupIds).waitFor { it.size == 2 }

    assertEquals(listOf(named, named.copy(groupId = groupIds[1])), sessions)
  }

  @Test
  fun aSessionWhoseStartHasPassedIsNotEmitted() = runBlocking {
    val past = session.copy(dateTime = LocalDateTime.of(2026, 10, 31, 23, 59))
    assertEquals(Result.success(Unit), repository.saveNextSession(past))
    assertEquals(
        Result.success(Unit),
        repository.saveNextSession(session.copy(groupId = groupIds[1])),
    )

    val sessions = repository.observeNextSessions(groupIds).waitFor { it.isNotEmpty() }

    assertEquals(listOf(named.copy(groupId = groupIds[1])), sessions)
  }

  @Test
  fun aStoredSessionWithARequiredFieldMissingOrWronglyTypedCountsAsNone() = runBlocking {
    val wrongValues =
        mapOf(
            "dateTime" to "tomorrow",
            "coordinates" to "Lausanne",
            "placeName" to 42L,
            "freeSeats" to "two",
            "showOnMap" to "yes",
        )
    val brokenDocuments = wrongValues.flatMap { (field, wrong) ->
      listOf(
          "$field missing" to storedFields - field,
          "$field wrong" to storedFields + (field to wrong),
      )
    }
    val observed = Observed(this, repository.observeNextSession(groupId))

    brokenDocuments.forEach { (case, broken) ->
      // The valid document is seen first, so null comes from the broken field and not from a
      // listener that has not read the document yet.
      FirebaseEmulatorTestUtils.writeBypassingRules(gm, sessionPath, storedFields)
      observed.awaitLast(named)
      FirebaseEmulatorTestUtils.writeBypassingRules(gm, sessionPath, broken)
      runCatching { observed.awaitLast(null) }
          .onFailure { throw AssertionError("$case: ${it.message}", it) }
    }
    observed.job.cancel()
  }

  @Test
  fun aStoredSessionWithoutNamesReadsThemAsEmpty() = runBlocking {
    val nameless = storedFields - "groupName" - "gameMasterName"

    FirebaseEmulatorTestUtils.writeBypassingRules(gm, sessionPath, nameless)

    assertEquals(
        named.copy(groupName = "", gameMasterName = ""),
        repository.observeNextSession(groupId).waitFor { it != null },
    )
  }

  @Test
  fun aGroupTheUserCannotReadCountsAsNoSessionAndTheOthersKeepGoing() = runBlocking {
    assertEquals(Result.success(Unit), repository.saveNextSession(session))
    // The GM is not a member of this group, so the rules refuse its read.
    val unreadable = UUID.randomUUID().toString()
    val observed = Observed(this, repository.observeNextSessions(listOf(groupId, unreadable)))

    observed.awaitLast(listOf(named))
    assertEquals(Result.success(Unit), repository.saveNextSession(session.copy(freeSeats = 1)))
    observed.awaitLast(listOf(named.copy(freeSeats = 1)))
    observed.job.cancel()
  }

  @Test
  fun aRefusedGroupIsWatchedAgainOnceTheUserCanReadIt() = runBlocking {
    // As a group just created on the phone: it exists, but the server does not list it in the
    // user's groupIds yet, so the rules refuse its read.
    FirebaseEmulatorTestUtils.writeGroupBypassingRules(gm, lateGroupId, GM_ID, listOf(GM_ID))
    FirebaseEmulatorTestUtils.writeBypassingRules(
        gm,
        "campaign_groups/$lateGroupId/sessions/next",
        storedFields,
    )
    val observed = Observed(this, repository.observeNextSessions(listOf(lateGroupId)))
    // Cancelled even when an assertion fails, so runBlocking does not wait for the listener.
    try {
      observed.awaitLast(emptyList())

      FirebaseEmulatorTestUtils.writeUserGroupIdsBypassingRules(
          gm,
          GM_ID,
          *groupIds.toTypedArray(),
          lateGroupId,
      )

      observed.awaitLast(listOf(named.copy(groupId = lateGroupId)))
    } finally {
      observed.job.cancel()
    }
  }

  @Test
  fun anErrorThatIsNotAPermissionRefusalStillEndsObserveNextSessions() = runBlocking {
    repository.saveNextSession(session)

    // A blank id is not a valid document path, so it is no refusal.
    val failure = runCatching {
      repository.observeNextSessions(listOf(groupId, "")).waitFor { false }
    }

    assertEquals(PlannedSessionError.UNKNOWN, failure.sessionError())
  }

  @Test
  fun theCopiedGroupAndGameMasterNamesAreShortenedToTheMaximumLength() = runBlocking {
    val longGroupName = "g".repeat(150)
    val longGameMasterName = "m".repeat(150)
    FirebaseEmulatorTestUtils.writeGroupBypassingRules(
        gm,
        groupId,
        GM_ID,
        listOf(GM_ID, PLAYER_ID),
        longGroupName,
    )
    val longNamed =
        repositoryAs(
            GM_ID,
            authUser = AuthUser(GM_ID, null, longGameMasterName),
            profile = Result.success(UserProfile(GM_ID)),
        )

    assertEquals(Result.success(Unit), longNamed.saveNextSession(session))

    val groupName = longGroupName.take(PlannedSession.MAX_TEXT_LENGTH)
    val gameMasterName = longGameMasterName.take(PlannedSession.MAX_TEXT_LENGTH)
    assertEquals(groupName, storedSession()?.get("groupName"))
    assertEquals(gameMasterName, storedSession()?.get("gameMasterName"))
    assertEquals(groupName, storedListing()?.get("title"))
    assertEquals(gameMasterName, storedListing()?.get("gameMasterName"))
  }

  @Test
  fun savingCopiesTheGroupDescriptionIntoTheListingShortenedToTheMaximumLength() = runBlocking {
    FirebaseEmulatorTestUtils.writeGroupBypassingRules(
        gm,
        groupId,
        GM_ID,
        listOf(GM_ID, PLAYER_ID),
        GROUP_NAME,
        description = "d".repeat(600),
    )

    assertEquals(Result.success(Unit), repository.saveNextSession(session))

    assertEquals("d".repeat(500), storedListing()?.get("description"))
    assertEquals(false, storedSession()?.containsKey("description"))
  }

  @Test
  fun aGroupWithoutNameOrDescriptionIsCopiedAsEmptyTexts() = runBlocking {
    // A group created before descriptions existed has no description field.
    FirebaseEmulatorTestUtils.writeBypassingRules(
        gm,
        "campaign_groups/$groupId",
        mapOf(
            "id" to groupId,
            "gameMasterId" to GM_ID,
            "participantIds" to listOf(GM_ID, PLAYER_ID),
        ),
    )

    assertEquals(Result.success(Unit), repository.saveNextSession(session))

    assertEquals("", storedListing()?.get("description"))
    assertEquals("", storedListing()?.get("title"))
    assertEquals("", storedSession()?.get("groupName"))
  }

  @Test
  fun observeNextSessionsOfNoGroupEmitsAnEmptyList() = runBlocking {
    assertEquals(emptyList<PlannedSession>(), repository.observeNextSessions(emptyList()).first())
  }

  @Test
  fun withoutAProfileNameTheSignUpNameIsStored() = runBlocking {
    val noProfile = repositoryAs(GM_ID, profile = Result.success(UserProfile(GM_ID)))

    noProfile.saveNextSession(session)

    assertEquals(SIGN_UP_NAME, storedSession()?.get("gameMasterName"))
  }

  @Test
  fun withoutAnyNameABlankNameIsStoredAndTheMapStillListsTheSession() = runBlocking {
    val nameless =
        repositoryAs(
            GM_ID,
            authUser = AuthUser(GM_ID, null, null),
            profile = Result.failure(IllegalStateException("offline")),
        )

    assertEquals(Result.success(Unit), nameless.saveNextSession(session))

    assertEquals("", storedSession()?.get("gameMasterName"))
    assertEquals("", storedListing()?.get("gameMasterName"))
    val map = MapRepositoryFirestore(gm, ZoneOffset.UTC) { NOW }
    assertEquals(listOf(""), map.loadGamesNear(null).map { it.gameMasterName })
  }

  @Test
  fun aSignUpNameOfOnlySpacesIsStoredAsABlankName() = runBlocking {
    val spaced =
        repositoryAs(
            GM_ID,
            authUser = AuthUser(GM_ID, null, "   "),
            profile = Result.failure(IllegalStateException("offline")),
        )

    assertEquals(Result.success(Unit), spaced.saveNextSession(session))

    assertEquals("", storedSession()?.get("gameMasterName"))
    assertEquals("", storedListing()?.get("gameMasterName"))
  }

  @Test
  fun anInvalidSessionIsRefusedWithoutWriting() = runBlocking {
    val result = repository.saveNextSession(session.copy(freeSeats = -1))

    assertEquals(PlannedSessionError.INVALID_SESSION, result.sessionError())
    assertNull(storedSession())
  }

  @Test
  fun onlyTheGameMasterCanSaveOrCancel() = runBlocking {
    repository.saveNextSession(session)

    listOf(PLAYER_ID, OUTSIDER_ID).forEach { uid ->
      val other = repositoryAs(uid)
      val saved = other.saveNextSession(session.copy(placeName = "Geneva"))
      val cancelled = other.cancelNextSession(groupId)
      assertEquals(
          uid,
          PlannedSessionError.PERMISSION_DENIED,
          saved.sessionError(),
      )
      assertEquals(
          uid,
          PlannedSessionError.PERMISSION_DENIED,
          cancelled.sessionError(),
      )
    }

    assertEquals("Lausanne", storedSession()?.get("placeName"))
    assertEquals("Lausanne", storedListing()?.get("placeName"))
  }

  @Test
  fun savingWhenSignedOutIsPermissionDenied() = runBlocking {
    val signedOut = repositoryAs(GM_ID, authUser = null)

    val result = signedOut.saveNextSession(session)

    assertEquals(PlannedSessionError.PERMISSION_DENIED, result.sessionError())
    assertNull(storedSession())
  }

  @Test
  fun theFlowEndsWithPermissionDeniedForANonMember() = runBlocking {
    val outsider = repositoryAs(OUTSIDER_ID)

    val failure = runCatching { outsider.observeNextSession(groupId).waitFor { true } }

    assertEquals(PlannedSessionError.PERMISSION_DENIED, failure.sessionError())
  }
}
