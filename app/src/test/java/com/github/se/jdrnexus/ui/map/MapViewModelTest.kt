// Co-authored-by: OpenAI Codex
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.map

import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.connectivity.ConnectivityRepository
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.group.GroupRepository
import com.github.se.jdrnexus.model.group.MapJoinError
import com.github.se.jdrnexus.model.group.MapJoinException
import com.github.se.jdrnexus.model.map.CitySearchUnavailableException
import com.github.se.jdrnexus.model.map.DeviceLocationError
import com.github.se.jdrnexus.model.map.DeviceLocationException
import com.github.se.jdrnexus.model.map.MapGame
import com.github.se.jdrnexus.model.map.MapLocation
import com.github.se.jdrnexus.model.map.MapLocationRepository
import com.github.se.jdrnexus.model.map.MapRepository
import com.github.se.jdrnexus.model.plannedSession.PlannedSession
import com.github.se.jdrnexus.model.plannedSession.PlannedSessionError
import com.github.se.jdrnexus.model.plannedSession.PlannedSessionRepository
import com.github.se.jdrnexus.utils.FakeAuthRepository
import com.github.se.jdrnexus.utils.FakeConnectivityRepository
import com.github.se.jdrnexus.utils.FakeMapLocationRepository
import com.github.se.jdrnexus.utils.FakeMapRepository
import com.github.se.jdrnexus.utils.FakePlannedSessionRepository
import com.github.se.jdrnexus.utils.FakeUserGroupsRepository
import com.github.se.jdrnexus.utils.MainDispatcherRule
import com.github.se.jdrnexus.utils.SessionNames
import java.io.IOException
import java.time.LocalDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MapViewModelTest {
  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  /**
   * Builds the ViewModel under test. By default nobody is signed in, so there are no own group
   * sessions and only [repository]'s public listings are shown.
   */
  private fun createViewModel(
      repository: MapRepository = FakeMapRepository(),
      locations: MapLocationRepository = FakeMapLocationRepository(),
      sessions: PlannedSessionRepository = FakePlannedSessionRepository(),
      groups: GroupRepository = FakeUserGroupsRepository(),
      auth: AuthRepository = FakeAuthRepository(),
      now: () -> LocalDateTime = LocalDateTime::now,
      connectivity: ConnectivityRepository = FakeConnectivityRepository(),
  ) = MapViewModel(repository, locations, sessions, groups, auth, connectivity, now)

  // ==========================================
  // OWN GROUP SESSIONS
  // ==========================================

  private val sessions =
      FakePlannedSessionRepository(
          now = { NOW },
          namesOf = mapOf(OWN_ID to SessionNames("Our Group", "Morgane")),
      )
  private val groups =
      FakeUserGroupsRepository(mapOf(MEMBER.uid to listOf(CampaignGroup(id = OWN_ID))))
  private val auth = FakeAuthRepository(MEMBER)

  /** The ViewModel as seen by [MEMBER], member of the group [OWN_ID]. */
  private fun memberViewModel(
      repository: MapRepository = FakeMapRepository(),
      locations: MapLocationRepository = FakeMapLocationRepository(),
      now: () -> LocalDateTime = { NOW },
  ) = createViewModel(repository, locations, sessions, groups, auth, now)

  /** [memberViewModel] after the own sessions arrived and a first public load finished. */
  private fun TestScope.loadedMemberViewModel(
      repository: MapRepository = FakeMapRepository()
  ): MapViewModel {
    val viewModel = memberViewModel(repository)
    runCurrent()
    viewModel.loadNearbyGames()
    advanceUntilIdle()
    return viewModel
  }

  private fun ownSession(dateTime: LocalDateTime = OWN_START) =
      PlannedSession(
          groupId = OWN_ID,
          dateTime = dateTime,
          placeName = "Le Barbare, Lausanne",
          latitude = 46.0,
          longitude = 6.0,
          freeSeats = 0,
          showOnMap = false,
      )

  @Test
  fun ownGroupSessionsAppearMarkedAsOwnAndCentreTheMap() = runTest {
    sessions.saveNextSession(ownSession())

    val viewModel = memberViewModel()
    runCurrent()

    val own = viewModel.uiState.value.games.single()
    assertEquals(OWN_ID, own.id)
    assertTrue(own.isOwnGroup)
    assertEquals("Our Group", own.title)
    assertEquals("Morgane", own.gameMasterName)
    assertEquals(OWN_START, own.dateTime)
    assertEquals(0, own.availableSeats)
    assertEquals(MapCoordinates(46.0, 6.0), own.coordinates)
    assertEquals(ownCamera, viewModel.uiState.value.camera)
  }

  @Test
  fun aPublicListingOfAnOwnGroupAppearsOnceAsOwnWithItsDistance() = runTest {
    sessions.saveNextSession(ownSession())
    val listing = game(OWN_ID).copy(distanceKm = 3.0)
    val viewModel = loadedMemberViewModel(FakeMapRepository(games = listOf(listing, game("other"))))

    val games = viewModel.uiState.value.games
    assertEquals(listOf(OWN_ID, "other"), games.map(MapGameUiModel::id))
    assertTrue(games[0].isOwnGroup)
    assertEquals(3.0, games[0].distanceKm)
    assertFalse(games[1].isOwnGroup)
  }

  @Test
  fun anOwnSessionIsShownWhateverTheFilters() = runTest {
    sessions.saveNextSession(ownSession())
    val viewModel =
        loadedMemberViewModel(FakeMapRepository(games = listOf(game("public", seats = 0))))

    viewModel.onFiltersChange(MapFilters(onlyGamesWithAvailableSeats = true))

    assertEquals(listOf(OWN_ID), viewModel.uiState.value.games.map(MapGameUiModel::id))
    assertEquals(
        MapMessage.NO_GAMES_MATCH_FILTERS,
        viewModel.uiState.value.status?.message,
    )
  }

  @Test
  fun anOwnSessionFarAwayIsShownWithTheNoPublicGameMessage() = runTest {
    // The public listings are limited to the radius: here, none is near.
    sessions.saveNextSession(ownSession())
    val viewModel = loadedMemberViewModel(FakeMapRepository())

    assertEquals(listOf(OWN_ID), viewModel.uiState.value.games.map(MapGameUiModel::id))
    assertEquals(MapMessage.NO_GAMES, viewModel.uiState.value.status?.message)
  }

  @Test
  fun aCitySearchWithNoPublicGameSaysSoEvenWithAnOwnSession() = runTest {
    // The own session is at (46.0, 6.0); the search moves the camera to Zurich.
    sessions.saveNextSession(ownSession())
    val zurich = MapLocation(47.37, 8.54, "Zurich")
    val viewModel = memberViewModel(locations = FakeMapLocationRepository(city = zurich))
    runCurrent()

    viewModel.onCityQueryChange("Zurich")
    viewModel.searchCity()
    advanceUntilIdle()

    assertEquals(listOf(OWN_ID), viewModel.uiState.value.games.map(MapGameUiModel::id))
    assertEquals(
        MapStatus(MapOperation.GAMES, MapStatusType.EMPTY, MapMessage.NO_GAMES),
        viewModel.uiState.value.status,
    )
  }

  @Test
  fun aFailureOfTheOwnSessionsKeepsThePublicListings() = runTest {
    sessions.saveNextSession(ownSession())
    sessions.observeFailure = PlannedSessionError.PERMISSION_DENIED
    val viewModel = loadedMemberViewModel(FakeMapRepository(games = listOf(game("public"))))

    assertEquals(listOf("public"), viewModel.uiState.value.games.map(MapGameUiModel::id))
    assertNull(viewModel.uiState.value.status)
  }

  @Test
  fun aFailureOfTheGroupListKeepsThePublicListings() = runTest {
    sessions.saveNextSession(ownSession())
    groups.failure = IOException("groups offline")
    val viewModel = loadedMemberViewModel(FakeMapRepository(games = listOf(game("public"))))

    assertEquals(listOf("public"), viewModel.uiState.value.games.map(MapGameUiModel::id))
  }

  @Test
  fun aFailureOfThePublicListingsKeepsTheOwnSessions() = runTest {
    sessions.saveNextSession(ownSession())
    val viewModel = loadedMemberViewModel(FakeMapRepository(failure = IOException("offline")))

    assertEquals(MapStatusType.ERROR, viewModel.uiState.value.status?.type)
    assertEquals(listOf(OWN_ID), viewModel.uiState.value.games.map(MapGameUiModel::id))
  }

  @Test
  fun noEmptyMessageWhileANewPublicLoadRuns() = runTest {
    // A first load found only the own session; a second load is running when the user signs out.
    sessions.saveNextSession(ownSession())
    val repository = FakeMapRepository()
    val viewModel = loadedMemberViewModel(repository)
    val secondLoad = CompletableDeferred<List<MapGame>>()
    repository.response = secondLoad
    viewModel.loadNearbyGames()
    runCurrent()

    auth.currentUser.value = null
    runCurrent()

    assertTrue(viewModel.uiState.value.isLoading)
    assertNull(viewModel.uiState.value.status)

    secondLoad.complete(emptyList())
    advanceUntilIdle()

    assertEquals(MapMessage.NO_GAMES, viewModel.uiState.value.status?.message)
  }

  @Test
  fun signingOutRemovesTheOwnSessions() = runTest {
    sessions.saveNextSession(ownSession())
    val viewModel = memberViewModel()
    runCurrent()
    assertEquals(1, viewModel.uiState.value.games.size)

    auth.currentUser.value = null
    runCurrent()

    assertTrue(viewModel.uiState.value.games.isEmpty())
  }

  @Test
  fun leavingTheGroupRemovesItsSession() = runTest {
    sessions.saveNextSession(ownSession())
    val viewModel = memberViewModel()
    runCurrent()
    viewModel.selectGame(OWN_ID)
    assertEquals(OWN_ID, viewModel.uiState.value.selectedGame?.id)

    groups.groupsOf.value = mapOf(MEMBER.uid to emptyList())
    runCurrent()

    assertTrue(viewModel.uiState.value.games.isEmpty())
    assertNull(viewModel.uiState.value.selectedGame)
  }

  @Test
  fun anOwnSessionComesBackWhenTheGroupsChangeAfterAFailure() = runTest {
    sessions.saveNextSession(ownSession())
    val viewModel = memberViewModel()
    runCurrent()
    sessions.observeFailure = PlannedSessionError.PERMISSION_DENIED
    sessions.saveNextSession(ownSession().copy(freeSeats = 1)) // makes the flow emit, and fail
    runCurrent()
    assertTrue(viewModel.uiState.value.games.isEmpty())

    sessions.observeFailure = null
    groups.groupsOf.value =
        mapOf(MEMBER.uid to listOf(CampaignGroup(id = OWN_ID), CampaignGroup(id = "new")))
    runCurrent()

    assertEquals(listOf(OWN_ID), viewModel.uiState.value.games.map(MapGameUiModel::id))
  }

  @Test
  fun anOwnSessionThatHasStartedIsHiddenAndNotCentredOn() = runTest {
    // The repository checks the start time only when it emits; the Map checks it again.
    sessions.saveNextSession(ownSession())
    val viewModel =
        memberViewModel(
            FakeMapRepository(listOf(laterPublicGame)),
            now = { OWN_START.plusMinutes(1) },
        )
    runCurrent()
    viewModel.loadNearbyGames()
    advanceUntilIdle()

    assertEquals(listOf("public"), viewModel.uiState.value.games.map { it.id })
    assertEquals(publicCamera, viewModel.uiState.value.camera)
  }

  @Test
  fun selectingAnOwnSessionShowsItAndMovesTheCamera() = runTest {
    sessions.saveNextSession(ownSession())
    val viewModel = memberViewModel()
    runCurrent()

    viewModel.selectGame(OWN_ID)

    assertTrue(viewModel.uiState.value.selectedGame!!.isOwnGroup)
    assertEquals(
        MapCamera(MapCoordinates(46.0, 6.0), MapViewModel.GAME_ZOOM),
        viewModel.uiState.value.camera,
    )
  }

  @Test
  fun aUserOutsideTheGroupSeesItsSessionOnlyAsAPublicListing() = runTest {
    sessions.saveNextSession(ownSession())
    val viewModel =
        createViewModel(
            FakeMapRepository(games = listOf(game(OWN_ID))),
            sessions = sessions,
            groups = groups,
            auth = FakeAuthRepository(AuthUser("stranger", null, null)),
            now = { NOW },
        )
    runCurrent()

    viewModel.loadNearbyGames()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.games.single().isOwnGroup)
  }

  // ==========================================
  // FIRST CAMERA POSITION
  // ==========================================

  /** A public listing that starts a day after the own session, away from it (latitude 47.0). */
  private val laterPublicGame = game("public", dateTime = OWN_START.plusDays(1), latitude = 47.0)

  /** A public listing that starts a day before the own session, away from it (latitude 47.0). */
  private val earlierPublicGame = game("public", dateTime = OWN_START.minusDays(1), latitude = 47.0)

  /** The camera centred on the own session, and on a public game at latitude 47.0. */
  private val ownCamera = MapCamera(MapCoordinates(46.0, 6.0), MapViewModel.CITY_ZOOM)
  private val publicCamera = MapCamera(MapCoordinates(47.0, 6.63), MapViewModel.CITY_ZOOM)

  /** Own sessions that arrive only when the test emits them, after the public listings. */
  private val lateOwnSessions = MutableSharedFlow<List<PlannedSession>>(replay = 1)
  private val lateSessions =
      object : PlannedSessionRepository by sessions {
        override fun observeNextSessions(groupIds: List<String>) = lateOwnSessions
      }

  @Test
  fun theMapOpensOnTheSessionThatStartsFirstWhateverTheOrder() = runTest {
    val repository =
        FakeMapRepository(
            listOf(
                game("later", dateTime = NOW.plusDays(3), latitude = 47.0),
                game("earliest", dateTime = NOW.plusDays(1), latitude = 45.0),
                game("middle", dateTime = NOW.plusDays(2), latitude = 46.5),
            )
        )
    val viewModel = createViewModel(repository, now = { NOW })

    viewModel.loadNearbyGames()
    advanceUntilIdle()

    // The earliest is neither first nor last in the list.
    assertEquals(
        listOf("later", "earliest", "middle"),
        viewModel.uiState.value.games.map { it.id },
    )
    assertEquals(
        MapCamera(MapCoordinates(45.0, 6.63), MapViewModel.CITY_ZOOM),
        viewModel.uiState.value.camera,
    )
  }

  @Test
  fun withNoSessionTheCameraStaysUnset() = runTest {
    val viewModel = createViewModel()

    viewModel.loadNearbyGames()
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.games.isEmpty())
    // The load ran and found nothing.
    assertEquals(MapStatusType.EMPTY, viewModel.uiState.value.status?.type)
    assertNull(viewModel.uiState.value.camera)
  }

  @Test
  fun anEarlierOwnSessionArrivingAfterThePublicListingsMovesTheCamera() = runTest {
    val viewModel =
        createViewModel(
            FakeMapRepository(listOf(laterPublicGame)),
            sessions = lateSessions,
            groups = groups,
            auth = auth,
            now = { NOW },
        )
    viewModel.loadNearbyGames()
    advanceUntilIdle()
    assertEquals(publicCamera, viewModel.uiState.value.camera)

    lateOwnSessions.emit(listOf(ownSession()))
    runCurrent()

    assertEquals(listOf(OWN_ID, "public"), viewModel.uiState.value.games.map { it.id })
    assertEquals(ownCamera, viewModel.uiState.value.camera)
  }

  @Test
  fun anEarlierPublicListingArrivingLaterMovesTheCamera() = runTest {
    sessions.saveNextSession(ownSession())
    val viewModel = memberViewModel(FakeMapRepository(listOf(earlierPublicGame)))
    runCurrent()
    assertEquals(ownCamera, viewModel.uiState.value.camera)

    viewModel.loadNearbyGames()
    advanceUntilIdle()

    assertEquals(listOf(OWN_ID, "public"), viewModel.uiState.value.games.map { it.id })
    assertEquals(publicCamera, viewModel.uiState.value.camera)
  }

  @Test
  fun aLateOwnSessionDoesNotMoveTheCameraAwayFromASearchedCity() = runTest {
    val city = MapLocation(47.37, 8.54, "Zurich")
    val viewModel =
        createViewModel(
            locations = FakeMapLocationRepository(city = city),
            sessions = lateSessions,
            groups = groups,
            auth = auth,
            now = { NOW },
        )
    viewModel.onCityQueryChange("Zurich")
    viewModel.searchCity()
    advanceUntilIdle()
    val cityCamera = MapCamera(city.toUi(), MapViewModel.CITY_ZOOM)
    assertEquals(cityCamera, viewModel.uiState.value.camera)

    lateOwnSessions.emit(listOf(ownSession()))
    runCurrent()

    assertEquals(listOf(OWN_ID), viewModel.uiState.value.games.map { it.id })
    assertEquals(cityCamera, viewModel.uiState.value.camera)
  }

  @Test
  fun aLateOwnSessionDoesNotMoveTheCameraAwayFromTheDeviceLocation() = runTest {
    val device = MapLocation(47.0, 7.0, "Current location")
    val viewModel =
        createViewModel(
            locations = FakeMapLocationRepository(deviceLocation = device),
            sessions = lateSessions,
            groups = groups,
            auth = auth,
            now = { NOW },
        )
    viewModel.onLocationPermissionResult(true)
    advanceUntilIdle()
    val deviceCamera = MapCamera(device.toUi(), MapViewModel.USER_LOCATION_ZOOM)
    assertEquals(deviceCamera, viewModel.uiState.value.camera)

    lateOwnSessions.emit(listOf(ownSession()))
    runCurrent()

    assertEquals(listOf(OWN_ID), viewModel.uiState.value.games.map { it.id })
    assertEquals(deviceCamera, viewModel.uiState.value.camera)
  }

  @Test
  fun aLatePublicListingDoesNotMoveTheCameraAwayFromASelectedGame() = runTest {
    sessions.saveNextSession(ownSession())
    val viewModel = memberViewModel(FakeMapRepository(listOf(earlierPublicGame)))
    runCurrent()
    viewModel.selectGame(OWN_ID)
    val selectedCamera = MapCamera(MapCoordinates(46.0, 6.0), MapViewModel.GAME_ZOOM)
    assertEquals(selectedCamera, viewModel.uiState.value.camera)

    viewModel.loadNearbyGames()
    advanceUntilIdle()

    assertEquals(listOf(OWN_ID, "public"), viewModel.uiState.value.games.map { it.id })
    assertEquals(OWN_ID, viewModel.uiState.value.selectedGame?.id)
    assertEquals(selectedCamera, viewModel.uiState.value.camera)
  }

  @Test
  fun aSessionPlannedOnceBothSourcesAnsweredDoesNotMoveTheCamera() = runTest {
    val viewModel = loadedMemberViewModel(FakeMapRepository(listOf(laterPublicGame)))
    assertEquals(publicCamera, viewModel.uiState.value.camera)

    sessions.saveNextSession(ownSession())
    runCurrent()

    assertEquals(listOf(OWN_ID, "public"), viewModel.uiState.value.games.map { it.id })
    assertEquals(publicCamera, viewModel.uiState.value.camera)
  }

  @Test
  fun aRetryAfterAFailedFirstLoadStillMovesTheCamera() = runTest {
    sessions.saveNextSession(ownSession())
    val repository =
        FakeMapRepository(
            listOf(earlierPublicGame),
            failure = IOException("offline"),
        )
    val viewModel = memberViewModel(repository)
    runCurrent()
    viewModel.loadNearbyGames()
    advanceUntilIdle()
    assertEquals(ownCamera, viewModel.uiState.value.camera)

    repository.failure = null
    viewModel.loadNearbyGames()
    advanceUntilIdle()

    assertEquals(listOf(OWN_ID, "public"), viewModel.uiState.value.games.map { it.id })
    assertEquals(publicCamera, viewModel.uiState.value.camera)
  }

  // ==========================================
  // PUBLIC LISTINGS
  // ==========================================

  @Test
  fun loadNearbyGamesMapsRepositoryGamesAndExposesSuccess() = runTest {
    val repository = FakeMapRepository(games = listOf(game("open")))
    val viewModel = createViewModel(repository, FakeMapLocationRepository())

    viewModel.loadNearbyGames()
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.status)
    assertEquals(listOf("open"), viewModel.uiState.value.games.map(MapGameUiModel::id))
    assertNull(repository.requestedLocations.single())
  }

  @Test
  fun loadNearbyGamesExposesEmptyResult() = runTest {
    val viewModel = createViewModel(FakeMapRepository(), FakeMapLocationRepository())

    viewModel.loadNearbyGames()
    advanceUntilIdle()

    assertEquals(
        MapStatus(MapOperation.GAMES, MapStatusType.EMPTY, MapMessage.NO_GAMES),
        viewModel.uiState.value.status,
    )
    assertTrue(viewModel.uiState.value.games.isEmpty())
  }

  @Test
  fun filterControlsStartHiddenAndCanBeShownThenHidden() = runTest {
    val viewModel = createViewModel(FakeMapRepository(), FakeMapLocationRepository())
    assertFalse(viewModel.uiState.value.filtersExpanded)

    viewModel.onFiltersExpandedChange(true)
    assertTrue(viewModel.uiState.value.filtersExpanded)

    viewModel.onFiltersExpandedChange(false)
    assertFalse(viewModel.uiState.value.filtersExpanded)
  }

  @Test
  fun openSeatsFilterKeepsAVisibleSelectionAndClearsAHiddenOne() = runTest {
    val repository =
        FakeMapRepository(games = listOf(game("open", seats = 2), game("full", seats = 0)))
    val viewModel = createViewModel(repository, FakeMapLocationRepository())
    viewModel.loadNearbyGames()
    advanceUntilIdle()

    viewModel.selectGame("open")
    viewModel.onFiltersChange(MapFilters(onlyGamesWithAvailableSeats = true))
    assertEquals(listOf("open"), viewModel.uiState.value.games.map(MapGameUiModel::id))
    assertEquals("open", viewModel.uiState.value.selectedGame?.id)

    viewModel.onFiltersChange(MapFilters())
    assertEquals(listOf("open", "full"), viewModel.uiState.value.games.map(MapGameUiModel::id))

    viewModel.selectGame("full")
    viewModel.onFiltersChange(MapFilters(onlyGamesWithAvailableSeats = true))
    assertNull(viewModel.uiState.value.selectedGame)
  }

  @Test
  fun turningOffOpenSeatsClearsTheNoMatchMessage() = runTest {
    val viewModel =
        createViewModel(
            FakeMapRepository(games = listOf(game("full", seats = 0))),
            FakeMapLocationRepository(),
        )
    viewModel.loadNearbyGames()
    advanceUntilIdle()
    viewModel.onFiltersChange(MapFilters(onlyGamesWithAvailableSeats = true))
    assertEquals(MapMessage.NO_GAMES_MATCH_FILTERS, viewModel.uiState.value.status?.message)

    viewModel.onFiltersChange(MapFilters())

    assertEquals(listOf("full"), viewModel.uiState.value.games.map(MapGameUiModel::id))
    assertNull(viewModel.uiState.value.status)
  }

  @Test
  fun searchingCityTrimsQueryAndLoadsGamesAroundItsCoordinates() = runTest {
    val city = MapLocation(46.52, 6.63, "Lausanne")
    val locations = FakeMapLocationRepository(city = city)
    val repository = FakeMapRepository(games = listOf(game("nearby")))
    val viewModel = createViewModel(repository, locations)

    viewModel.onCityQueryChange("  Lausanne  ")
    viewModel.searchCity()
    advanceUntilIdle()

    assertEquals(listOf("Lausanne"), locations.searchQueries)
    assertEquals(city.toUi(), viewModel.uiState.value.searchedCity)
    assertEquals("  Lausanne  ", viewModel.uiState.value.cityQuery)
    assertEquals(city, repository.requestedLocations.single())
    assertEquals(MapCamera(city.toUi(), MapViewModel.CITY_ZOOM), viewModel.uiState.value.camera)
    assertNull(viewModel.uiState.value.status)
  }

  @Test
  fun blankCitySearchDoesNotCallRepository() = runTest {
    val locations = FakeMapLocationRepository()
    val viewModel = createViewModel(FakeMapRepository(), locations)

    viewModel.onCityQueryChange("  ")
    viewModel.searchCity()
    advanceUntilIdle()

    assertTrue(locations.searchQueries.isEmpty())
    assertEquals(
        MapStatus(MapOperation.CITY_SEARCH, MapStatusType.ERROR, MapMessage.CITY_NAME_REQUIRED),
        viewModel.uiState.value.status,
    )
  }

  @Test
  fun blankCitySearchDoesNotCancelPendingGamesLoad() = runTest {
    val response = CompletableDeferred<List<MapGame>>()
    val viewModel =
        createViewModel(FakeMapRepository(response = response), FakeMapLocationRepository())
    viewModel.loadNearbyGames()
    runCurrent()

    viewModel.onCityQueryChange("  ")
    viewModel.searchCity()
    assertTrue(viewModel.uiState.value.isLoading)
    response.complete(listOf(game("pending")))
    advanceUntilIdle()

    assertEquals(listOf("pending"), viewModel.uiState.value.games.map(MapGameUiModel::id))
    assertFalse(viewModel.uiState.value.isLoading)
  }

  @Test
  fun citySearchWithoutMatchExposesError() = runTest {
    val viewModel = createViewModel(FakeMapRepository(), FakeMapLocationRepository())

    viewModel.onCityQueryChange("Nowhere")
    viewModel.searchCity()
    advanceUntilIdle()

    assertEquals(
        MapStatus(MapOperation.CITY_SEARCH, MapStatusType.ERROR, MapMessage.CITY_NOT_FOUND),
        viewModel.uiState.value.status,
    )
  }

  @Test
  fun deniedLocationDoesNotRequestDeviceCoordinates() = runTest {
    val locations = FakeMapLocationRepository()
    val viewModel = createViewModel(FakeMapRepository(), locations)

    viewModel.onLocationPermissionResult(false)
    advanceUntilIdle()

    assertEquals(
        MapStatus(
            MapOperation.DEVICE_LOCATION,
            MapStatusType.PERMISSION_DENIED,
            MapMessage.PERMISSION_DENIED,
        ),
        viewModel.uiState.value.status,
    )
    assertEquals(0, locations.deviceLocationRequests)
  }

  @Test
  fun deniedPermissionDoesNotCancelPendingGamesLoad() = runTest {
    val response = CompletableDeferred<List<MapGame>>()
    val viewModel =
        createViewModel(FakeMapRepository(response = response), FakeMapLocationRepository())
    viewModel.loadNearbyGames()
    runCurrent()

    viewModel.onLocationPermissionResult(false)
    response.complete(listOf(game("one")))
    advanceUntilIdle()

    assertEquals(listOf("one"), viewModel.uiState.value.games.map(MapGameUiModel::id))
    assertEquals(MapStatusType.PERMISSION_DENIED, viewModel.uiState.value.status?.type)
  }

  @Test
  fun deniedPermissionDoesNotCancelPendingCitySearch() = runTest {
    val cityResult = CompletableDeferred<MapLocation?>()
    val city = MapLocation(46.52, 6.63, "Lausanne")
    val repository = FakeMapRepository(games = listOf(game("nearby")))
    val viewModel =
        createViewModel(repository, FakeMapLocationRepository(cityResponse = cityResult))
    viewModel.onCityQueryChange("Lausanne")
    viewModel.searchCity()
    runCurrent()

    viewModel.onLocationPermissionResult(false)
    cityResult.complete(city)
    advanceUntilIdle()

    assertEquals(city.toUi(), viewModel.uiState.value.searchedCity)
    assertEquals(city, repository.requestedLocations.single())
    assertEquals(MapStatusType.PERMISSION_DENIED, viewModel.uiState.value.status?.type)
  }

  @Test
  fun grantedLocationLoadsGamesAroundDeviceCoordinates() = runTest {
    val device = MapLocation(46.52, 6.63, "Current location")
    val locations = FakeMapLocationRepository(deviceLocation = device)
    val repository = FakeMapRepository(games = listOf(game("nearby")))
    val viewModel = createViewModel(repository, locations)

    viewModel.onLocationPermissionResult(true)
    advanceUntilIdle()

    assertEquals(device.toUi(), viewModel.uiState.value.userLocation)
    assertEquals(device, repository.requestedLocations.single())
    assertEquals(
        MapCamera(device.toUi(), MapViewModel.USER_LOCATION_ZOOM),
        viewModel.uiState.value.camera,
    )
    assertNull(viewModel.uiState.value.status)
  }

  @Test
  fun deviceLocationFailureIsExposedToScreen() = runTest {
    assertDeviceLocationFailureShows(
        IllegalStateException("offline"),
        MapMessage.DEVICE_LOCATION_FAILED,
    )
  }

  @Test
  fun disabledLocationProvidersAreExposedAsTheirOwnMessage() = runTest {
    assertDeviceLocationFailureShows(
        DeviceLocationException(DeviceLocationError.PROVIDERS_DISABLED),
        MapMessage.LOCATION_PROVIDERS_DISABLED,
    )
  }

  @Test
  fun missingLocationFixIsExposedAsUnavailableLocation() = runTest {
    assertDeviceLocationFailureShows(
        DeviceLocationException(DeviceLocationError.NO_FIX),
        MapMessage.LOCATION_UNAVAILABLE,
    )
  }

  @Test
  fun revokedLocationPermissionIsShownAsPermissionDenied() = runTest {
    val locations =
        FakeMapLocationRepository(deviceLocationFailure = SecurityException("uid 10123 denied"))
    val viewModel = createViewModel(FakeMapRepository(), locations)

    viewModel.onLocationPermissionResult(true)
    advanceUntilIdle()

    assertEquals(
        MapStatus(
            MapOperation.DEVICE_LOCATION,
            MapStatusType.PERMISSION_DENIED,
            MapMessage.PERMISSION_DENIED,
        ),
        viewModel.uiState.value.status,
    )
    assertFalse(viewModel.uiState.value.isLoading)
  }

  @Test
  fun technicalCitySearchErrorIsReplacedByFriendlyMessage() = runTest {
    val viewModel =
        createViewModel(
            FakeMapRepository(),
            FakeMapLocationRepository(cityFailure = IOException("grpc failed")),
        )

    viewModel.onCityQueryChange("Lausanne")
    viewModel.searchCity()
    advanceUntilIdle()

    assertEquals(MapMessage.CITY_SEARCH_FAILED, viewModel.uiState.value.status?.message)
  }

  @Test
  fun aDeviceWithoutAddressSearchSaysSoAndLoadsEverySession() = runTest {
    val repository = FakeMapRepository()
    val viewModel =
        createViewModel(
            repository,
            FakeMapLocationRepository(cityFailure = CitySearchUnavailableException()),
        )
    advanceUntilIdle()
    val loadsBefore = repository.requestedLocations.size
    val cameraBefore = viewModel.uiState.value.camera

    viewModel.onCityQueryChange("Lausanne")
    viewModel.searchCity()
    advanceUntilIdle()

    val status = viewModel.uiState.value.status
    assertEquals(MapMessage.CITY_SEARCH_UNAVAILABLE, status?.message)
    assertEquals(MapStatusType.ERROR, status?.type)
    assertFalse(status!!.canRetry)
    // Every session, not only those near the device, so moving the map finds games anywhere.
    assertEquals(loadsBefore + 1, repository.requestedLocations.size)
    assertNull(repository.requestedLocations.last())
    assertEquals(cameraBefore, viewModel.uiState.value.camera)
  }

  @Test
  fun loadFailureIsExposedToScreen() = runTest {
    val viewModel =
        createViewModel(
            FakeMapRepository(
                failure = IllegalStateException("PERMISSION_DENIED: Missing permissions.")
            ),
            FakeMapLocationRepository(),
        )

    viewModel.loadNearbyGames()
    advanceUntilIdle()

    assertEquals(
        MapStatus(
            MapOperation.GAMES,
            MapStatusType.ERROR,
            MapMessage.GAMES_LOAD_FAILED,
            canRetry = true,
        ),
        viewModel.uiState.value.status,
    )
  }

  @Test
  fun filtersDoNotReplacePermissionDenialWithEmptyStatus() = runTest {
    val viewModel = createViewModel(FakeMapRepository(), FakeMapLocationRepository())
    viewModel.loadNearbyGames()
    advanceUntilIdle()
    viewModel.onLocationPermissionResult(false)

    viewModel.onFiltersChange(MapFilters(onlyGamesWithAvailableSeats = true))

    assertEquals(MapStatusType.PERMISSION_DENIED, viewModel.uiState.value.status?.type)
  }

  @Test
  fun latestLocationActionCancelsOlderCitySearch() = runTest {
    val cityResult = CompletableDeferred<MapLocation?>()
    val viewModel =
        createViewModel(FakeMapRepository(), FakeMapLocationRepository(cityResponse = cityResult))
    viewModel.onCityQueryChange("Paris")
    viewModel.searchCity()
    runCurrent()

    viewModel.onLocationPermissionResult(true)
    runCurrent()
    cityResult.complete(MapLocation(48.85, 2.35, "Paris"))
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.searchedCity)
    assertEquals(MapCoordinates(0.0, 0.0), viewModel.uiState.value.camera?.target)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  @Test
  fun gamesLoadKeepsCityErrorWhileLoadingAndAfterCompletion() = runTest {
    val response = CompletableDeferred<List<MapGame>>()
    val viewModel =
        createViewModel(FakeMapRepository(response = response), FakeMapLocationRepository())
    viewModel.searchCity()
    val error = viewModel.uiState.value.status

    viewModel.loadNearbyGames()
    runCurrent()

    assertTrue(viewModel.uiState.value.isLoading)
    assertEquals(error, viewModel.uiState.value.status)

    response.complete(listOf(game("one")))
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals(error, viewModel.uiState.value.status)
  }

  @Test
  fun cancelledRepositoryCallDoesNotLeaveLoadingStuck() = runTest {
    val viewModel =
        createViewModel(
            FakeMapRepository(failure = CancellationException()),
            FakeMapLocationRepository(),
        )

    viewModel.loadNearbyGames()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
    assertNull(viewModel.uiState.value.status)
  }

  @Test
  fun cityFailureExposesRetryableError() = runTest {
    val locations = FakeMapLocationRepository(cityFailure = IllegalStateException())
    val viewModel = createViewModel(FakeMapRepository(), locations)
    viewModel.onCityQueryChange("Lausanne")

    viewModel.searchCity()
    advanceUntilIdle()

    assertEquals(
        MapStatus(
            MapOperation.CITY_SEARCH,
            MapStatusType.ERROR,
            MapMessage.CITY_SEARCH_FAILED,
            canRetry = true,
        ),
        viewModel.uiState.value.status,
    )
  }

  @Test
  fun citySearchRetryAfterFailureShowsTheCity() = runTest {
    val locations =
        FakeMapLocationRepository(
            city = MapLocation(46.52, 6.63),
            cityFailure = IllegalStateException(),
        )
    val viewModel = createViewModel(FakeMapRepository(games = listOf(game("one"))), locations)
    viewModel.onCityQueryChange("Lausanne")
    viewModel.searchCity()
    advanceUntilIdle()
    locations.cityFailure = null

    viewModel.searchCity()
    advanceUntilIdle()

    assertEquals(MapCoordinates(46.52, 6.63), viewModel.uiState.value.searchedCity)
    assertNull(viewModel.uiState.value.status)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  @Test
  fun citySearchHandsLoadingOverToGamesWithoutAGap() = runTest {
    val games = CompletableDeferred<List<MapGame>>()
    val viewModel =
        createViewModel(
            FakeMapRepository(response = games),
            FakeMapLocationRepository(city = MapLocation(46.52, 6.63)),
        )
    val loadingStates = mutableListOf<Boolean>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      viewModel.uiState.collect { loadingStates += it.isLoading }
    }
    viewModel.onCityQueryChange("Lausanne")

    viewModel.searchCity()
    runCurrent()
    games.complete(emptyList())
    advanceUntilIdle()

    // Idle, then loading (city search, then games) without interruption, then idle.
    assertEquals(listOf(false, true, false), loadingStates.distinctUntilChangedValues())
  }

  @Test
  fun refreshReloadsGamesAroundSearchedCity() = runTest {
    val city = MapLocation(46.52, 6.63, "Lausanne")
    val repository = FakeMapRepository(games = listOf(game("one")))
    val viewModel = createViewModel(repository, FakeMapLocationRepository(city = city))
    viewModel.onCityQueryChange("Lausanne")
    viewModel.searchCity()
    advanceUntilIdle()

    viewModel.loadNearbyGames()
    advanceUntilIdle()

    assertEquals(listOf(city, city), repository.requestedLocations)
  }

  @Test
  fun loadedGameExposesEveryDisplayedField() = runTest {
    val repository = FakeMapRepository(games = listOf(game("one").copy(distanceKm = 2.5)))
    val viewModel = createViewModel(repository, FakeMapLocationRepository())

    viewModel.loadNearbyGames()
    advanceUntilIdle()

    assertEquals(
        MapGameUiModel(
            "one",
            MapCoordinates(46.52, 6.63),
            "Campaign one",
            "GM",
            LocalDateTime.of(2026, 11, 1, 18, 30),
            1,
            2.5,
        ),
        viewModel.uiState.value.games.single(),
    )
  }

  @Test
  fun selectingGameCentersCameraOnIt() = runTest {
    val viewModel =
        createViewModel(FakeMapRepository(games = listOf(game("one"))), FakeMapLocationRepository())
    viewModel.loadNearbyGames()
    advanceUntilIdle()

    viewModel.selectGame("one")

    assertEquals(viewModel.uiState.value.games.single(), viewModel.uiState.value.selectedGame)
    assertEquals(
        MapCamera(MapCoordinates(46.52, 6.63), MapViewModel.GAME_ZOOM),
        viewModel.uiState.value.camera,
    )
  }

  @Test
  fun selectingNoGameClearsSelection() = runTest {
    val viewModel =
        createViewModel(FakeMapRepository(games = listOf(game("one"))), FakeMapLocationRepository())
    viewModel.loadNearbyGames()
    advanceUntilIdle()
    viewModel.selectGame("one")

    viewModel.selectGame(null)

    assertNull(viewModel.uiState.value.selectedGame)
  }

  @Test
  fun selectingUnknownGameClearsSelection() = runTest {
    val viewModel =
        createViewModel(FakeMapRepository(games = listOf(game("one"))), FakeMapLocationRepository())
    viewModel.loadNearbyGames()
    advanceUntilIdle()
    viewModel.selectGame("one")

    viewModel.selectGame("missing")

    assertNull(viewModel.uiState.value.selectedGame)
  }

  @Test
  fun filteringBeforeFirstLoadDoesNotClaimEmptyResult() = runTest {
    val viewModel =
        createViewModel(
            FakeMapRepository(games = listOf(game("one", seats = 0))),
            FakeMapLocationRepository(),
        )

    viewModel.onFiltersChange(MapFilters(onlyGamesWithAvailableSeats = true))

    assertNull(viewModel.uiState.value.status)
  }

  @Test
  fun filtersMatchingNoLoadedGameExposeFilteredEmptyStatus() = runTest {
    val viewModel =
        createViewModel(
            FakeMapRepository(games = listOf(game("one", seats = 0))),
            FakeMapLocationRepository(),
        )
    viewModel.onFiltersChange(MapFilters(onlyGamesWithAvailableSeats = true))

    viewModel.loadNearbyGames()
    advanceUntilIdle()

    assertEquals(
        MapStatus(MapOperation.GAMES, MapStatusType.EMPTY, MapMessage.NO_GAMES_MATCH_FILTERS),
        viewModel.uiState.value.status,
    )
  }

  @Test
  fun refreshReloadsGamesAroundDeviceLocation() = runTest {
    val repository = FakeMapRepository(games = listOf(game("one")))
    val viewModel = createViewModel(repository, FakeMapLocationRepository())
    viewModel.onLocationPermissionResult(true)
    advanceUntilIdle()

    viewModel.loadNearbyGames()
    advanceUntilIdle()

    assertEquals(MapLocation(0.0, 0.0), repository.requestedLocations.last())
  }

  @Test
  fun refreshKeepsCameraAndSelection() = runTest {
    val viewModel =
        createViewModel(FakeMapRepository(games = listOf(game("one"))), FakeMapLocationRepository())
    viewModel.onLocationPermissionResult(true)
    advanceUntilIdle()
    viewModel.selectGame("one")
    val camera = viewModel.uiState.value.camera

    viewModel.loadNearbyGames()
    advanceUntilIdle()

    assertEquals(camera, viewModel.uiState.value.camera)
    assertEquals("one", viewModel.uiState.value.selectedGame?.id)
  }

  @Test
  fun selectedGameShowsTheReloadedDetails() = runTest {
    val repository = FakeMapRepository(games = listOf(game("one")))
    val viewModel = createViewModel(repository, FakeMapLocationRepository())
    viewModel.loadNearbyGames()
    advanceUntilIdle()
    viewModel.selectGame("one")
    assertEquals("Campaign one", viewModel.uiState.value.selectedGame?.title)

    repository.response = CompletableDeferred(listOf(game("one").copy(title = "Renamed")))
    viewModel.loadNearbyGames()
    advanceUntilIdle()

    assertEquals("Renamed", viewModel.uiState.value.selectedGame?.title)
  }

  @Test
  fun selectionDoesNotReappearAfterItsGameLeavesAndReturns() = runTest {
    val repository = FakeMapRepository(games = listOf(game("one")))
    val viewModel = createViewModel(repository, FakeMapLocationRepository())
    viewModel.loadNearbyGames()
    advanceUntilIdle()
    viewModel.selectGame("one")
    assertEquals("one", viewModel.uiState.value.selectedGame?.id)

    repository.response = CompletableDeferred(emptyList())
    viewModel.loadNearbyGames()
    advanceUntilIdle()

    assertEquals(emptyList<String>(), viewModel.uiState.value.games.map(MapGameUiModel::id))
    assertNull(viewModel.uiState.value.selectedGameId)

    repository.response = CompletableDeferred(listOf(game("one")))
    viewModel.loadNearbyGames()
    advanceUntilIdle()

    assertEquals(listOf("one"), viewModel.uiState.value.games.map(MapGameUiModel::id))
    assertNull(viewModel.uiState.value.selectedGame)
  }

  @Test
  fun gamesRetryAfterFailureRecoversGames() = runTest {
    val repository =
        FakeMapRepository(games = listOf(game("one")), failure = IllegalStateException())
    val viewModel = createViewModel(repository, FakeMapLocationRepository())
    viewModel.loadNearbyGames()
    advanceUntilIdle()
    repository.failure = null

    viewModel.loadNearbyGames()
    advanceUntilIdle()

    assertEquals(listOf("one"), viewModel.uiState.value.games.map(MapGameUiModel::id))
    assertNull(viewModel.uiState.value.status)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  @Test
  fun editingCityQueryClearsCitySearchError() = runTest {
    val viewModel =
        createViewModel(
            FakeMapRepository(),
            FakeMapLocationRepository(cityFailure = IllegalStateException("offline")),
        )
    viewModel.onCityQueryChange("City")
    viewModel.searchCity()
    advanceUntilIdle()

    viewModel.onCityQueryChange("Next")

    assertNull(viewModel.uiState.value.status)
  }

  @Test
  fun editingCityQueryKeepsPermissionDenial() = runTest {
    val viewModel = createViewModel(FakeMapRepository(), FakeMapLocationRepository())
    viewModel.onLocationPermissionResult(false)

    viewModel.onCityQueryChange("Another")

    assertEquals(MapStatusType.PERMISSION_DENIED, viewModel.uiState.value.status?.type)
  }

  @Test
  fun otherDeviceLocationIOExceptionShowsTheFixedMessage() = runTest {
    assertDeviceLocationFailureShows(IOException("x"), MapMessage.DEVICE_LOCATION_FAILED)
  }

  @Test
  fun deviceLocationRetryAfterFailureLoadsGames() = runTest {
    val locations = FakeMapLocationRepository(deviceLocationFailure = IllegalStateException())
    val viewModel = createViewModel(FakeMapRepository(games = listOf(game("one"))), locations)
    viewModel.onLocationPermissionResult(true)
    advanceUntilIdle()
    locations.deviceLocationFailure = null

    viewModel.onLocationPermissionResult(true)
    advanceUntilIdle()

    assertEquals(listOf("one"), viewModel.uiState.value.games.map(MapGameUiModel::id))
    assertNull(viewModel.uiState.value.status)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  @Test
  fun cancelledCitySearchFinishesLoadingWithoutError() = runTest {
    val locations = FakeMapLocationRepository(cityFailure = CancellationException())
    val viewModel = createViewModel(FakeMapRepository(), locations)
    viewModel.onCityQueryChange("City")

    viewModel.searchCity()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
    assertNull(viewModel.uiState.value.status)
  }

  @Test
  fun cancelledDeviceLocationFinishesLoadingWithoutError() = runTest {
    val locations = FakeMapLocationRepository(deviceLocationFailure = CancellationException())
    val viewModel = createViewModel(FakeMapRepository(), locations)

    viewModel.onLocationPermissionResult(true)
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
    assertNull(viewModel.uiState.value.status)
  }

  @Test
  fun replacementGameRequestKeepsLoadingUntilItsResultArrives() = runTest {
    val first = CompletableDeferred<List<MapGame>>()
    val second = CompletableDeferred<List<MapGame>>()
    val repository = FakeMapRepository(response = first)
    val viewModel = createViewModel(repository, FakeMapLocationRepository())
    viewModel.loadNearbyGames()
    runCurrent()
    repository.response = second

    viewModel.loadNearbyGames()
    runCurrent()
    first.complete(listOf(game("old")))
    runCurrent()

    assertTrue(viewModel.uiState.value.isLoading)
    assertTrue(viewModel.uiState.value.games.isEmpty())

    second.complete(listOf(game("new")))
    advanceUntilIdle()

    assertEquals(listOf("new"), viewModel.uiState.value.games.map(MapGameUiModel::id))
    assertFalse(viewModel.uiState.value.isLoading)
  }

  @Test
  fun searchCancelsOlderDeviceLocationAndUsesNewestCity() = runTest {
    val response = CompletableDeferred<MapLocation>()
    val locations =
        FakeMapLocationRepository(city = MapLocation(46.52, 6.63), deviceResponse = response)
    val viewModel = createViewModel(FakeMapRepository(), locations)
    viewModel.onLocationPermissionResult(true)
    runCurrent()

    viewModel.onCityQueryChange("Lausanne")
    viewModel.searchCity()
    runCurrent()
    response.complete(MapLocation(48.0, 2.0))
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.userLocation)
    assertEquals(MapCoordinates(46.52, 6.63), viewModel.uiState.value.camera?.target)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  @Test
  fun deniedPermissionCancelsPendingDeviceRequest() = runTest {
    val response = CompletableDeferred<MapLocation>()
    val viewModel =
        createViewModel(FakeMapRepository(), FakeMapLocationRepository(deviceResponse = response))
    viewModel.onLocationPermissionResult(true)
    runCurrent()

    viewModel.onLocationPermissionResult(false)
    response.complete(MapLocation(48.0, 2.0))
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.userLocation)
    assertEquals(MapStatusType.PERMISSION_DENIED, viewModel.uiState.value.status?.type)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  @Test
  fun replacingCitySearchDoesNotPublishTheOldCity() = runTest {
    val first = CompletableDeferred<MapLocation?>()
    val second = CompletableDeferred<MapLocation?>()
    val locations = FakeMapLocationRepository(cityResponse = first)
    val viewModel = createViewModel(FakeMapRepository(), locations)
    viewModel.onCityQueryChange("Old")
    viewModel.searchCity()
    runCurrent()
    locations.cityResponse = second

    viewModel.onCityQueryChange("New")
    viewModel.searchCity()
    runCurrent()
    first.complete(MapLocation(1.0, 1.0))
    runCurrent()

    assertTrue(viewModel.uiState.value.isLoading)

    second.complete(MapLocation(2.0, 2.0))
    advanceUntilIdle()

    assertEquals(MapCoordinates(2.0, 2.0), viewModel.uiState.value.searchedCity)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  // ==========================================
  // GAME DETAILS
  // ==========================================

  /** A ViewModel with the public games "open" (2 seats) and "full" (none) loaded. */
  private fun TestScope.publicGamesViewModel(): MapViewModel {
    val repository =
        FakeMapRepository(games = listOf(game("open", seats = 2), game("full", seats = 0)))
    val viewModel = createViewModel(repository, FakeMapLocationRepository())
    viewModel.loadNearbyGames()
    advanceUntilIdle()
    return viewModel
  }

  @Test
  fun viewingDetailsOpensThemForTheSelectedGameAndClosingHidesThem() = runTest {
    val viewModel = publicGamesViewModel()

    viewModel.selectGame("open")
    viewModel.onDetailsOpenChange(true)
    assertTrue(viewModel.uiState.value.isDetailsOpen)
    assertEquals("open", viewModel.uiState.value.selectedGame?.id)

    viewModel.onDetailsOpenChange(false)
    assertFalse(viewModel.uiState.value.isDetailsOpen)
    assertEquals("open", viewModel.uiState.value.selectedGame?.id)
  }

  @Test
  fun detailsDoNotOpenWithoutASelectedGame() = runTest {
    val viewModel = publicGamesViewModel()

    viewModel.onDetailsOpenChange(true)

    assertFalse(viewModel.uiState.value.isDetailsOpen)
  }

  @Test
  fun detailsCloseWhenTheSelectedGameIsFilteredOut() = runTest {
    val viewModel = publicGamesViewModel()
    viewModel.selectGame("full")
    viewModel.onDetailsOpenChange(true)

    viewModel.onFiltersChange(MapFilters(onlyGamesWithAvailableSeats = true))

    assertFalse(viewModel.uiState.value.isDetailsOpen)
  }

  @Test
  fun detailsStayOpenWhenTheSelectedGameIsStillShown() = runTest {
    val viewModel = publicGamesViewModel()
    viewModel.selectGame("open")
    viewModel.onDetailsOpenChange(true)

    viewModel.onFiltersChange(MapFilters(onlyGamesWithAvailableSeats = true))

    assertTrue(viewModel.uiState.value.isDetailsOpen)
  }

  @Test
  fun detailsCloseWhenTheGameIsDeselected() = runTest {
    val viewModel = publicGamesViewModel()
    viewModel.selectGame("open")
    viewModel.onDetailsOpenChange(true)

    viewModel.selectGame(null)

    assertFalse(viewModel.uiState.value.isDetailsOpen)
  }

  @Test
  fun aPublicGameCarriesTheListingDescriptionAndPlace() = runTest {
    val listing = game("public").copy(description = "A drowned city.", placeName = "EPFL")
    val viewModel = createViewModel(FakeMapRepository(games = listOf(listing)))
    viewModel.loadNearbyGames()
    advanceUntilIdle()

    val shown = viewModel.uiState.value.games.single()
    assertEquals("A drowned city.", shown.description)
    assertEquals("EPFL", shown.placeName)
  }

  @Test
  fun anOwnSessionCarriesItsGroupDescriptionLiveAndItsPlace() = runTest {
    sessions.saveNextSession(ownSession())
    val groupsWithDescription =
        FakeUserGroupsRepository(
            mapOf(MEMBER.uid to listOf(CampaignGroup(id = OWN_ID, description = "Our tale.")))
        )
    val viewModel =
        createViewModel(
            sessions = sessions,
            groups = groupsWithDescription,
            auth = auth,
            now = { NOW },
        )
    runCurrent()
    val own = viewModel.uiState.value.games.single()
    assertEquals("Our tale.", own.description)
    assertEquals("Le Barbare, Lausanne", own.placeName)

    // Same group ids: only the description changes, so the sessions are not read again.
    groupsWithDescription.groupsOf.value =
        mapOf(MEMBER.uid to listOf(CampaignGroup(id = OWN_ID, description = "A new chapter.")))
    runCurrent()

    assertEquals("A new chapter.", viewModel.uiState.value.games.single().description)
  }

  /**
   * Grants the location permission while the device location request throws [failure], and checks
   * that the screen gets a retryable device location error with [expected].
   */
  private fun TestScope.assertDeviceLocationFailureShows(failure: Exception, expected: MapMessage) {
    val locations = FakeMapLocationRepository(deviceLocationFailure = failure)
    val viewModel = createViewModel(FakeMapRepository(), locations)

    viewModel.onLocationPermissionResult(true)
    advanceUntilIdle()

    assertEquals(
        MapStatus(MapOperation.DEVICE_LOCATION, MapStatusType.ERROR, expected, canRetry = true),
        viewModel.uiState.value.status,
    )
  }

  /** Drops consecutive duplicates, so the test checks transitions rather than emission count. */
  private fun List<Boolean>.distinctUntilChangedValues(): List<Boolean> =
      filterIndexed { index, value ->
        index == 0 || value != this[index - 1]
      }

  // ==========================================
  // JOINING FROM THE DETAILS
  // ==========================================

  private val joinGroups = FakeUserGroupsRepository()
  private val connectivity = FakeConnectivityRepository()

  // The signed-in MEMBER sees two public games, "open" (2 seats) and "full" (none), with the
  // details
  // of "open" open.
  private fun TestScope.joinViewModel(
      auth: AuthRepository = FakeAuthRepository(MEMBER)
  ): MapViewModel {
    val repository =
        FakeMapRepository(games = listOf(game("open", seats = 2), game("full", seats = 0)))
    val viewModel =
        createViewModel(
            repository,
            FakeMapLocationRepository(),
            groups = joinGroups,
            auth = auth,
            now = { NOW },
            connectivity = connectivity,
        )
    viewModel.loadNearbyGames()
    advanceUntilIdle()
    viewModel.selectGame("open")
    viewModel.onDetailsOpenChange(true)
    return viewModel
  }

  @Test
  fun joiningTheSelectedGameOpensTheGroupJoinedPopup() = runTest {
    val viewModel = joinViewModel()

    viewModel.joinSelectedGame()
    advanceUntilIdle()

    assertEquals(listOf("open" to MEMBER.uid), joinGroups.joinCalls)
    val state = viewModel.uiState.value
    assertFalse(state.isDetailsOpen)
    assertFalse(state.join.isJoining)
    assertNull(state.join.error)
    assertEquals("Campaign open", state.join.joinedGame?.title)
  }

  @Test
  fun aSecondJoinWhileOneRunsIsIgnored() = runTest {
    val viewModel = joinViewModel()
    val gate = CompletableDeferred<Unit>()
    joinGroups.joinGate = gate

    viewModel.joinSelectedGame()
    runCurrent()
    assertTrue(viewModel.uiState.value.join.isJoining)
    viewModel.joinSelectedGame()
    gate.complete(Unit)
    advanceUntilIdle()

    assertEquals(1, joinGroups.joinCalls.size)
  }

  @Test
  fun theDetailsCannotCloseWhileJoining() = runTest {
    val viewModel = joinViewModel()
    val gate = CompletableDeferred<Unit>()
    joinGroups.joinGate = gate

    viewModel.joinSelectedGame()
    runCurrent()
    viewModel.onDetailsOpenChange(false)

    assertTrue(viewModel.uiState.value.isDetailsOpen)
    gate.complete(Unit)
    advanceUntilIdle()
  }

  @Test
  fun aFullGameShowsItsErrorAndHasNoSeatLeft() = runTest {
    val viewModel = joinViewModel()
    joinGroups.joinResult = Result.failure(MapJoinException(MapJoinError.FULL))

    viewModel.joinSelectedGame()
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(MapJoinError.FULL, state.join.error)
    assertTrue(state.isDetailsOpen)
    assertEquals(0, state.selectedGame?.availableSeats)
    assertNull(state.join.joinedGame)
  }

  @Test
  fun anUnavailableGameShowsItsErrorAndCannotBeJoinedAgain() = runTest {
    val viewModel = joinViewModel()
    joinGroups.joinResult = Result.failure(MapJoinException(MapJoinError.UNAVAILABLE))

    viewModel.joinSelectedGame()
    advanceUntilIdle()
    viewModel.joinSelectedGame()
    advanceUntilIdle()

    assertEquals(MapJoinError.UNAVAILABLE, viewModel.uiState.value.join.error)
    assertEquals(setOf("open"), viewModel.uiState.value.join.unavailableGameIds)
    assertEquals(1, joinGroups.joinCalls.size)
  }

  @Test
  fun anyOtherFailureShowsTheRetryError() = runTest {
    val viewModel = joinViewModel()
    joinGroups.joinResult = Result.failure(MapJoinException(MapJoinError.NETWORK))

    viewModel.joinSelectedGame()
    advanceUntilIdle()

    assertEquals(MapJoinError.NETWORK, viewModel.uiState.value.join.error)
  }

  @Test
  fun aFailedJoinCanBeRetried() = runTest {
    val viewModel = joinViewModel()
    joinGroups.joinResult = Result.failure(MapJoinException(MapJoinError.NETWORK))
    viewModel.joinSelectedGame()
    advanceUntilIdle()

    joinGroups.joinResult = Result.success(Unit)
    viewModel.joinSelectedGame()
    advanceUntilIdle()

    assertEquals(2, joinGroups.joinCalls.size)
    assertNull(viewModel.uiState.value.join.error)
    assertEquals("open", viewModel.uiState.value.join.joinedGame?.id)
  }

  @Test
  fun joiningIsIgnoredWithoutSeats() = runTest {
    val viewModel = joinViewModel()
    viewModel.selectGame("full")
    viewModel.onDetailsOpenChange(true)

    viewModel.joinSelectedGame()
    advanceUntilIdle()

    assertEquals(emptyList<Pair<String, String>>(), joinGroups.joinCalls)
  }

  @Test
  fun joiningIsIgnoredForAnOwnGroup() = runTest {
    // Free seats, so that only its being the user's own group stops the join.
    sessions.saveNextSession(ownSession().copy(freeSeats = 2))
    val own = createViewModel(sessions = sessions, groups = groups, auth = auth, now = { NOW })
    runCurrent()
    own.selectGame(OWN_ID)
    own.onDetailsOpenChange(true)

    own.joinSelectedGame()
    advanceUntilIdle()

    assertEquals(emptyList<Pair<String, String>>(), groups.joinCalls)
    assertNull(own.uiState.value.join.joinedGame)
  }

  @Test
  fun aGameThatFillsUpUnderTheOpenSeatsFilterKeepsItsPopupAndMessage() = runTest {
    val viewModel = joinViewModel()
    viewModel.onFiltersChange(MapFilters(onlyGamesWithAvailableSeats = true))
    joinGroups.joinResult = Result.failure(MapJoinException(MapJoinError.FULL))

    viewModel.joinSelectedGame()
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertTrue(state.isDetailsOpen)
    assertEquals(MapJoinError.FULL, state.join.error)
    assertEquals(0, state.selectedGame?.availableSeats)
  }

  @Test
  fun aGameThatFilledUpFollowsTheFiltersOnceItsPopupCloses() = runTest {
    val viewModel = joinViewModel()
    viewModel.onFiltersChange(MapFilters(onlyGamesWithAvailableSeats = true))
    joinGroups.joinResult = Result.failure(MapJoinException(MapJoinError.FULL))
    viewModel.joinSelectedGame()
    advanceUntilIdle()

    viewModel.onDetailsOpenChange(false)

    assertEquals(emptyList<String>(), viewModel.uiState.value.games.map { it.id })
    assertNull(viewModel.uiState.value.selectedGameId)
  }

  @Test
  fun joiningSignedOutFailsWithoutARequest() = runTest {
    val viewModel = joinViewModel(auth = FakeAuthRepository(null))

    viewModel.joinSelectedGame()
    advanceUntilIdle()

    assertEquals(MapJoinError.NOT_SIGNED_IN, viewModel.uiState.value.join.error)
    assertEquals(emptyList<Pair<String, String>>(), joinGroups.joinCalls)
  }

  @Test
  fun anUnexpectedJoinFailureAsksToRetry() = runTest {
    val viewModel = joinViewModel()
    joinGroups.joinResult = Result.failure(IllegalStateException("unexpected"))

    viewModel.joinSelectedGame()
    advanceUntilIdle()

    assertEquals(MapJoinError.NETWORK, viewModel.uiState.value.join.error)
  }

  @Test
  fun offlineAJoinFailsWithTheRetryError() = runTest {
    val viewModel = joinViewModel()
    connectivity.online.value = false

    viewModel.joinSelectedGame()
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(MapJoinError.NETWORK, state.join.error)
    assertFalse(state.join.isJoining)
    assertTrue(state.isDetailsOpen)
    assertNull(state.join.joinedGame)
    assertEquals(emptyList<Pair<String, String>>(), joinGroups.joinCalls)
  }

  @Test
  fun losingTheConnectionDuringAJoinFailsWithTheRetryError() = runTest {
    val viewModel = joinViewModel()
    // Never released: the join hangs, as a Firestore request does offline.
    joinGroups.joinGate = CompletableDeferred()

    viewModel.joinSelectedGame()
    runCurrent()
    connectivity.online.value = false
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(MapJoinError.NETWORK, state.join.error)
    assertFalse(state.join.isJoining)
    assertNull(state.join.joinedGame)
  }

  @Test
  fun dismissingTheGroupJoinedPopupClosesIt() = runTest {
    val viewModel = joinViewModel()
    viewModel.joinSelectedGame()
    advanceUntilIdle()

    viewModel.dismissJoined()

    assertNull(viewModel.uiState.value.join.joinedGame)
  }

  @Test
  fun theJoinErrorClearsWhenTheDetailsClose() = runTest {
    val viewModel = joinViewModel()
    joinGroups.joinResult = Result.failure(MapJoinException(MapJoinError.NETWORK))
    viewModel.joinSelectedGame()
    advanceUntilIdle()

    viewModel.onDetailsOpenChange(false)

    assertNull(viewModel.uiState.value.join.error)
  }

  @Test
  fun theJoinErrorClearsWhenAnotherGameIsSelected() = runTest {
    val viewModel = joinViewModel()
    joinGroups.joinResult = Result.failure(MapJoinException(MapJoinError.NETWORK))
    viewModel.joinSelectedGame()
    advanceUntilIdle()

    viewModel.selectGame("full")

    assertNull(viewModel.uiState.value.join.error)
  }

  private fun game(
      id: String,
      seats: Int = 1,
      dateTime: LocalDateTime = LocalDateTime.of(2026, 11, 1, 18, 30),
      latitude: Double = 46.52,
  ) =
      MapGame(
          id = id,
          latitude = latitude,
          longitude = 6.63,
          title = "Campaign $id",
          gameMasterName = "GM",
          dateTime = dateTime,
          availableSeats = seats,
      )

  private fun MapLocation.toUi() = MapCoordinates(latitude, longitude, label)

  private companion object {
    const val OWN_ID = "own-group"
    val MEMBER = AuthUser("member", null, null)
    val NOW: LocalDateTime = LocalDateTime.of(2026, 12, 1, 12, 0)
    val OWN_START: LocalDateTime = LocalDateTime.of(2026, 12, 5, 20, 0)
  }
}
