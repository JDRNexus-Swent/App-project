// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.home

import com.github.se.jdrnexus.model.map.MapGame
import com.github.se.jdrnexus.model.map.MapLocation
import com.github.se.jdrnexus.utils.FakeConnectivityRepository
import com.github.se.jdrnexus.utils.FakeMapLocationRepository
import com.github.se.jdrnexus.utils.FakeMapRepository
import com.github.se.jdrnexus.utils.MainDispatcherRule
import java.io.IOException
import java.time.LocalDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NearYouViewModelTest {
  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  private val deviceLocation = MapLocation(46.52, 6.63)
  private val locations = FakeMapLocationRepository(deviceLocation = deviceLocation)
  private val connectivity = FakeConnectivityRepository()

  private fun viewModel(repository: FakeMapRepository) =
      NearYouViewModel(repository, locations, connectivity)

  /** Grants the permission and lets the load finish. */
  private fun TestScope.grantAndLoad(viewModel: NearYouViewModel) {
    viewModel.onLocationPermissionChecked(true)
    runCurrent()
  }

  private fun game(id: String, km: Double?, seats: Int = 1) =
      MapGame(
          id = id,
          latitude = 46.52,
          longitude = 6.63,
          title = "Campaign $id",
          gameMasterName = "GM $id",
          dateTime = LocalDateTime.of(2026, 12, 20, 18, 0),
          availableSeats = seats,
          distanceKm = km,
      )

  private fun NearYouViewModel.ids(): List<String> =
      (uiState.value as NearYouState.Loaded).adventures.map { it.id }

  @Test
  fun initialStateIsLoadingAndNothingIsRequested() = runTest {
    val repository = FakeMapRepository(listOf(game("a", 1.0)))
    val viewModel = viewModel(repository)
    runCurrent()

    assertEquals(NearYouState.Loading, viewModel.uiState.value)
    assertEquals(0, locations.deviceLocationRequests)
    assertTrue(repository.requestedLocations.isEmpty())
  }

  @Test
  fun grantedPermissionShowsTheThreeClosestInOrderWithTheirFields() = runTest {
    val response = CompletableDeferred<List<MapGame>>()
    val repository = FakeMapRepository(response = response)
    val viewModel = viewModel(repository)
    grantAndLoad(viewModel)
    assertEquals(NearYouState.Loading, viewModel.uiState.value)

    response.complete(
        listOf(game("4", 4.0), game("1", 1.0), game("6", 6.0), game("3", 3.0), game("2", 2.0))
    )
    runCurrent()

    assertEquals(
        NearYouState.Loaded(
            listOf(
                NearYouAdventure("1", "Campaign 1", "GM 1", 1.0),
                NearYouAdventure("2", "Campaign 2", "GM 2", 2.0),
                NearYouAdventure("3", "Campaign 3", "GM 3", 3.0),
            )
        ),
        viewModel.uiState.value,
    )
    assertEquals(listOf<MapLocation?>(deviceLocation), repository.requestedLocations)
  }

  @Test
  fun gameAtExactlyTenKmIsKeptAndOneJustBeyondIsDropped() = runTest {
    val viewModel =
        viewModel(FakeMapRepository(listOf(game("edge", 10.0), game("beyond", 10.0001))))
    grantAndLoad(viewModel)

    assertEquals(listOf("edge"), viewModel.ids())
  }

  @Test
  fun onlyFarGamesGiveAnEmptyListWhereANearOneGivesARow() = runTest {
    val withNear = viewModel(FakeMapRepository(listOf(game("near", 1.0), game("far", 12.0))))
    grantAndLoad(withNear)
    assertEquals(listOf("near"), withNear.ids())

    val onlyFar = viewModel(FakeMapRepository(listOf(game("far", 12.0), game("farther", 30.0))))
    grantAndLoad(onlyFar)

    assertEquals(NearYouState.Loaded(emptyList()), onlyFar.uiState.value)
  }

  @Test
  fun gameWithoutDistanceIsDropped() = runTest {
    val viewModel = viewModel(FakeMapRepository(listOf(game("none", null), game("near", 1.0))))
    grantAndLoad(viewModel)

    assertEquals(listOf("near"), viewModel.ids())
  }

  @Test
  fun fullSessionsAreHidden() = runTest {
    val viewModel =
        viewModel(FakeMapRepository(listOf(game("full", 1.0, seats = 0), game("open", 2.0))))
    grantAndLoad(viewModel)

    assertEquals(listOf("open"), viewModel.ids())
  }

  @Test
  fun deniedPermissionDropsTheListAndIgnoresALateResult() = runTest {
    val repository = FakeMapRepository(listOf(game("a", 1.0)))
    val viewModel = viewModel(repository)
    grantAndLoad(viewModel)
    assertEquals(listOf("a"), viewModel.ids())

    viewModel.onLocationPermissionChecked(false)
    runCurrent()
    assertEquals(NearYouState.LocationOff, viewModel.uiState.value)

    val response = CompletableDeferred<List<MapGame>>()
    repository.response = response
    grantAndLoad(viewModel)
    val history = mutableListOf<NearYouState>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      viewModel.uiState.toList(history)
    }
    viewModel.onLocationPermissionChecked(false)
    response.complete(listOf(game("late", 1.0)))
    runCurrent()

    assertEquals(NearYouState.LocationOff, viewModel.uiState.value)
    assertTrue(history.none { it is NearYouState.Error })
  }

  @Test
  fun deniedPermissionAsFirstEventMakesNoRequest() = runTest {
    val repository = FakeMapRepository(listOf(game("a", 1.0)))
    val viewModel = viewModel(repository)
    viewModel.onLocationPermissionChecked(false)
    runCurrent()

    assertEquals(NearYouState.LocationOff, viewModel.uiState.value)
    assertEquals(0, locations.deviceLocationRequests)
    assertTrue(repository.requestedLocations.isEmpty())
  }

  @Test
  fun offlineBeforeTheLoadShowsOfflineAndMakesNoRequest() = runTest {
    connectivity.online.value = false
    val repository = FakeMapRepository(listOf(game("a", 1.0)))
    val viewModel = viewModel(repository)
    grantAndLoad(viewModel)

    assertEquals(NearYouState.Offline, viewModel.uiState.value)
    assertEquals(0, locations.deviceLocationRequests)
    assertTrue(repository.requestedLocations.isEmpty())
  }

  @Test
  fun connectionLostDuringTheLoadShowsOffline() = runTest {
    val repository = FakeMapRepository(response = CompletableDeferred())
    val viewModel = viewModel(repository)
    grantAndLoad(viewModel)
    assertEquals(NearYouState.Loading, viewModel.uiState.value)

    connectivity.online.value = false
    runCurrent()

    assertEquals(NearYouState.Offline, viewModel.uiState.value)
  }

  @Test
  fun connectionReturningFromOfflineReloads() = runTest {
    connectivity.online.value = false
    val repository = FakeMapRepository(listOf(game("a", 1.0)))
    val viewModel = viewModel(repository)
    grantAndLoad(viewModel)
    assertEquals(NearYouState.Offline, viewModel.uiState.value)

    connectivity.online.value = true
    runCurrent()

    assertEquals(listOf("a"), viewModel.ids())
  }

  @Test
  fun connectionReturningWhileLocationIsOffDoesNotLoad() = runTest {
    val repository = FakeMapRepository(listOf(game("a", 1.0)))
    val viewModel = viewModel(repository)
    grantAndLoad(viewModel)
    assertEquals(1, repository.requestedLocations.size)
    viewModel.onLocationPermissionChecked(false)
    runCurrent()

    connectivity.online.value = false
    runCurrent()
    connectivity.online.value = true
    runCurrent()

    assertEquals(NearYouState.LocationOff, viewModel.uiState.value)
    assertEquals(1, repository.requestedLocations.size)
  }

  @Test
  fun locationFailureShowsLocationFailedAndLoadsNothing() = runTest {
    locations.deviceLocationFailure = IOException("no fix")
    val repository = FakeMapRepository(listOf(game("a", 1.0)))
    val viewModel = viewModel(repository)
    grantAndLoad(viewModel)

    assertEquals(NearYouState.Error(NearYouError.LOCATION_FAILED), viewModel.uiState.value)
    assertTrue(repository.requestedLocations.isEmpty())
  }

  @Test
  fun permissionRevokedWhileLocatingShowsLocationOff() = runTest {
    locations.deviceLocationFailure = SecurityException("revoked")
    val viewModel = viewModel(FakeMapRepository(listOf(game("a", 1.0))))
    grantAndLoad(viewModel)

    assertEquals(NearYouState.LocationOff, viewModel.uiState.value)
  }

  @Test
  fun loadFailureShowsLoadFailed() = runTest {
    val viewModel = viewModel(FakeMapRepository(failure = IOException("down")))
    grantAndLoad(viewModel)

    assertEquals(NearYouState.Error(NearYouError.LOAD_FAILED), viewModel.uiState.value)
  }

  @Test
  fun securityExceptionFromTheLoadIsALoadFailureNotLocationOff() = runTest {
    val viewModel = viewModel(FakeMapRepository(failure = SecurityException("rules")))
    grantAndLoad(viewModel)

    assertEquals(NearYouState.Error(NearYouError.LOAD_FAILED), viewModel.uiState.value)
  }

  @Test
  fun retryAfterAnErrorLoadsAgain() = runTest {
    val repository = FakeMapRepository(listOf(game("a", 1.0)), failure = IOException("down"))
    val viewModel = viewModel(repository)
    grantAndLoad(viewModel)
    assertEquals(NearYouState.Error(NearYouError.LOAD_FAILED), viewModel.uiState.value)

    repository.failure = null
    viewModel.retry()
    runCurrent()

    assertEquals(listOf("a"), viewModel.ids())
    assertEquals(2, repository.requestedLocations.size)
  }

  @Test
  fun retryIsIgnoredWhileLoadingAndWhenLoaded() = runTest {
    val response = CompletableDeferred<List<MapGame>>()
    val repository = FakeMapRepository(response = response)
    val viewModel = viewModel(repository)
    grantAndLoad(viewModel)

    viewModel.retry()
    viewModel.retry()
    runCurrent()
    assertEquals(1, repository.requestedLocations.size)

    response.complete(listOf(game("a", 1.0)))
    runCurrent()
    viewModel.retry()
    runCurrent()

    assertEquals(1, repository.requestedLocations.size)
  }

  @Test
  fun latestLoadWins() = runTest {
    val first = CompletableDeferred<List<MapGame>>()
    val repository = FakeMapRepository(listOf(game("second", 2.0)), response = first)
    val viewModel = viewModel(repository)
    grantAndLoad(viewModel)

    repository.response = null
    grantAndLoad(viewModel)
    assertEquals(listOf("second"), viewModel.ids())

    first.complete(listOf(game("first", 1.0)))
    runCurrent()

    assertEquals(listOf("second"), viewModel.ids())
  }

  @Test
  fun refreshKeepsTheListWhileLoading() = runTest {
    val repository = FakeMapRepository(listOf(game("old", 1.0)))
    val viewModel = viewModel(repository)
    grantAndLoad(viewModel)
    val old = viewModel.uiState.value
    assertEquals(listOf("old"), viewModel.ids())

    val response = CompletableDeferred<List<MapGame>>()
    repository.response = response
    grantAndLoad(viewModel)
    assertEquals(old, viewModel.uiState.value)

    response.complete(listOf(game("new", 1.0)))
    runCurrent()

    assertEquals(listOf("new"), viewModel.ids())
  }
}
