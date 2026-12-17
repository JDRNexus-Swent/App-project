// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.sessions

import com.github.se.jdrnexus.model.map.CitySearchUnavailableException
import com.github.se.jdrnexus.model.map.MapLocation
import com.github.se.jdrnexus.model.plannedSession.PlannedSession
import com.github.se.jdrnexus.model.plannedSession.PlannedSessionError
import com.github.se.jdrnexus.utils.FakeConnectivityRepository
import com.github.se.jdrnexus.utils.FakeMapLocationRepository
import com.github.se.jdrnexus.utils.FakePlannedSessionRepository
import com.github.se.jdrnexus.utils.MainDispatcherRule
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlanSessionViewModelTest {
  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  private val sessions = FakePlannedSessionRepository(now = { NOW })

  private fun createViewModel(
      locations: FakeMapLocationRepository = FakeMapLocationRepository(city = LAUSANNE),
      connectivity: FakeConnectivityRepository = FakeConnectivityRepository(),
  ) = PlanSessionViewModel(GROUP_ID, sessions, locations, connectivity, now = { NOW })

  /** A ViewModel whose first load has finished. */
  private fun TestScope.loadedViewModel(
      locations: FakeMapLocationRepository = FakeMapLocationRepository(city = LAUSANNE),
      connectivity: FakeConnectivityRepository = FakeConnectivityRepository(),
  ) = createViewModel(locations, connectivity).also { runCurrent() }

  private fun PlanSessionViewModel.fillValidForm() = apply {
    onDateChange(SESSION_DAY)
    onTimeChange(SESSION_TIME)
    onPlaceNameChange("Lausanne gare")
    onFreeSeatsChange("3")
    onShowOnMapChange(true)
  }

  private suspend fun storedSession(): PlannedSession? =
      sessions.observeNextSession(GROUP_ID).first()

  // ==========================================
  // LOADING
  // ==========================================

  @Test
  fun loadsAnEmptyFormWhenNoSessionIsPlanned() = runTest {
    val viewModel = createViewModel()
    assertTrue(viewModel.uiState.value.isLoading)

    runCurrent()

    assertEquals(PlanSessionUiState(isLoading = false), viewModel.uiState.value)
  }

  @Test
  fun prefillsTheFormFromTheExistingSession() = runTest {
    sessions.saveNextSession(EXISTING)

    val viewModel = loadedViewModel()

    val state = viewModel.uiState.value
    assertFalse(state.isLoading)
    assertTrue(state.hasExistingSession)
    assertEquals(EXISTING.dateTime.toLocalDate(), state.date)
    assertEquals(EXISTING.dateTime.toLocalTime(), state.time)
    assertEquals(EXISTING.placeName, state.placeName)
    assertEquals(EXISTING.freeSeats, state.freeSeats)
    assertEquals(EXISTING.showOnMap, state.showOnMap)
  }

  @Test
  fun loadFailureShowsAnErrorAndRetryLoadsAgain() = runTest {
    sessions.saveNextSession(EXISTING)
    sessions.observeFailure = PlannedSessionError.UNKNOWN
    val viewModel = loadedViewModel()
    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals(PlanSessionRequestError.LOAD_FAILED, viewModel.uiState.value.requestError)

    sessions.observeFailure = null
    viewModel.retryLoad()
    runCurrent()

    assertNull(viewModel.uiState.value.requestError)
    assertTrue(viewModel.uiState.value.hasExistingSession)
    assertEquals(EXISTING.placeName, viewModel.uiState.value.placeName)
  }

  // ==========================================
  // EDITING THE FORM
  // ==========================================

  @Test
  fun seatsKeepOnlyDigits() = runTest {
    val viewModel = loadedViewModel()

    viewModel.onFreeSeatsChange("1a2")
    assertEquals(12, viewModel.uiState.value.freeSeats)
    viewModel.onFreeSeatsChange("-3")
    assertEquals(3, viewModel.uiState.value.freeSeats)
    viewModel.onFreeSeatsChange("123")
    assertEquals(12, viewModel.uiState.value.freeSeats)
    viewModel.onFreeSeatsChange("")
    assertNull(viewModel.uiState.value.freeSeats)
  }

  @Test
  fun dialogsOpenAndClose() = runTest {
    val viewModel = loadedViewModel()

    viewModel.openDialog(PlanSessionDialog.DATE)
    assertEquals(PlanSessionDialog.DATE, viewModel.uiState.value.openDialog)
    viewModel.onDateChange(SESSION_DAY)
    assertNull(viewModel.uiState.value.openDialog)

    viewModel.openDialog(PlanSessionDialog.TIME)
    assertEquals(PlanSessionDialog.TIME, viewModel.uiState.value.openDialog)
    viewModel.onTimeChange(SESSION_TIME)
    assertNull(viewModel.uiState.value.openDialog)

    viewModel.openDialog(PlanSessionDialog.CANCEL_CONFIRMATION)
    viewModel.closeDialog()
    assertNull(viewModel.uiState.value.openDialog)
  }

  @Test
  fun editingAFieldClearsTheFieldErrors() = runTest {
    val viewModel = loadedViewModel()
    viewModel.save()
    runCurrent()
    assertTrue(viewModel.uiState.value.fieldErrors.isNotEmpty())

    viewModel.onPlaceNameChange("L")

    assertEquals(emptySet<PlanSessionFieldError>(), viewModel.uiState.value.fieldErrors)
  }

  @Test
  fun editingAFieldClearsTheRequestError() = runTest {
    val locations = FakeMapLocationRepository(cityFailure = IOException("Geocoder unavailable"))
    val viewModel = loadedViewModel(locations).fillValidForm()
    viewModel.save()
    runCurrent()
    assertEquals(PlanSessionRequestError.PLACE_SEARCH_FAILED, viewModel.uiState.value.requestError)

    viewModel.onPlaceNameChange("Lausanne")

    assertNull(viewModel.uiState.value.requestError)
  }

  // ==========================================
  // SAVING
  // ==========================================

  @Test
  fun validSaveStoresTheSessionWithTheFoundCoordinatesAndCloses() = runTest {
    val locations = FakeMapLocationRepository(city = LAUSANNE)
    val viewModel = loadedViewModel(locations).fillValidForm()

    viewModel.save()
    runCurrent()

    assertEquals(listOf("Lausanne gare"), locations.searchQueries)
    assertEquals(
        PlannedSession(
            groupId = GROUP_ID,
            dateTime = LocalDateTime.of(SESSION_DAY, SESSION_TIME),
            placeName = "Lausanne gare",
            latitude = LAUSANNE.latitude,
            longitude = LAUSANNE.longitude,
            freeSeats = 3,
            showOnMap = true,
        ),
        storedSession(),
    )
    assertTrue(viewModel.uiState.value.isDone)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  @Test
  fun editingSavesOverTheExistingSession() = runTest {
    sessions.saveNextSession(EXISTING)
    val locations = FakeMapLocationRepository(city = LAUSANNE)
    val viewModel = loadedViewModel(locations)

    viewModel.onFreeSeatsChange("0")
    viewModel.onShowOnMapChange(false)
    viewModel.save()
    runCurrent()

    // Same place name: the saved point is kept and nothing is looked up.
    assertEquals(emptyList<String>(), locations.searchQueries)
    assertEquals(EXISTING.copy(freeSeats = 0, showOnMap = false), storedSession())
    assertTrue(viewModel.uiState.value.isDone)
  }

  @Test
  fun allEmptyFieldsAreReportedAtOnce() = runTest {
    val locations = FakeMapLocationRepository(city = LAUSANNE)
    val viewModel = loadedViewModel(locations)
    viewModel.onPlaceNameChange("  ")

    viewModel.save()
    runCurrent()

    assertEquals(
        setOf(
            PlanSessionFieldError.DATE_MISSING,
            PlanSessionFieldError.TIME_MISSING,
            PlanSessionFieldError.PLACE_BLANK,
            PlanSessionFieldError.SEATS_MISSING,
        ),
        viewModel.uiState.value.fieldErrors,
    )
    assertEquals(emptyList<String>(), locations.searchQueries)
    assertEquals(0, sessions.saveCalls)
    assertFalse(viewModel.uiState.value.isDone)
  }

  @Test
  fun aDateWithoutATimeReportsOnlyTheMissingTime() = runTest {
    val viewModel = loadedViewModel()
    viewModel.onDateChange(SESSION_DAY)
    viewModel.onPlaceNameChange("Lausanne gare")
    viewModel.onFreeSeatsChange("3")

    viewModel.save()
    runCurrent()

    assertEquals(setOf(PlanSessionFieldError.TIME_MISSING), viewModel.uiState.value.fieldErrors)
    assertEquals(0, sessions.saveCalls)
  }

  @Test
  fun pastDateIsRefusedWithoutSearching() = runTest {
    val locations = FakeMapLocationRepository(city = LAUSANNE)
    val viewModel = loadedViewModel(locations).fillValidForm()
    viewModel.onDateChange(NOW.toLocalDate())
    viewModel.onTimeChange(NOW.toLocalTime())

    viewModel.save()
    runCurrent()

    assertEquals(setOf(PlanSessionFieldError.DATE_IN_PAST), viewModel.uiState.value.fieldErrors)
    assertEquals(emptyList<String>(), locations.searchQueries)
    assertEquals(0, sessions.saveCalls)
  }

  @Test
  fun placeNotFoundShowsAnErrorAndSavesNothing() = runTest {
    val viewModel = loadedViewModel(FakeMapLocationRepository(city = null)).fillValidForm()

    viewModel.save()
    runCurrent()

    assertEquals(setOf(PlanSessionFieldError.PLACE_NOT_FOUND), viewModel.uiState.value.fieldErrors)
    assertEquals(0, sessions.saveCalls)
    assertFalse(viewModel.uiState.value.isSaving)
    assertFalse(viewModel.uiState.value.isDone)
  }

  @Test
  fun aDeviceWithoutAddressSearchPointsToTheMapPicker() = runTest {
    val locations = FakeMapLocationRepository(cityFailure = CitySearchUnavailableException())
    val viewModel = loadedViewModel(locations).fillValidForm()

    viewModel.save()
    runCurrent()

    assertEquals(
        setOf(PlanSessionFieldError.PLACE_SEARCH_UNAVAILABLE),
        viewModel.uiState.value.fieldErrors,
    )
    assertNull(viewModel.uiState.value.requestError)
    assertNull(storedSession())

    // A picked point needs no search, so the session saves.
    viewModel.onLocationPicked(PICKED)
    viewModel.save()
    runCurrent()

    assertEquals(PICKED.latitude, storedSession()?.latitude)
  }

  @Test
  fun placeSearchFailureShowsItsOwnError() = runTest {
    val locations = FakeMapLocationRepository(cityFailure = IOException("Geocoder unavailable"))
    val viewModel = loadedViewModel(locations).fillValidForm()

    viewModel.save()
    runCurrent()

    assertEquals(PlanSessionRequestError.PLACE_SEARCH_FAILED, viewModel.uiState.value.requestError)
    assertEquals(0, sessions.saveCalls)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  @Test
  fun saveFailureKeepsTheTypedValuesAndAllowsRetry() = runTest {
    val viewModel = loadedViewModel().fillValidForm()
    sessions.failWith = PlannedSessionError.UNKNOWN

    viewModel.save()
    runCurrent()

    val failed = viewModel.uiState.value
    assertEquals(PlanSessionRequestError.SAVE_FAILED, failed.requestError)
    assertFalse(failed.isSaving)
    assertFalse(failed.isDone)
    assertEquals("Lausanne gare", failed.placeName)
    assertEquals(3, failed.freeSeats)
    assertNull(storedSession())

    viewModel.save()
    runCurrent()

    assertTrue(viewModel.uiState.value.isDone)
    assertEquals(2, sessions.saveCalls)
  }

  @Test
  fun permissionDeniedShowsItsOwnError() = runTest {
    val viewModel = loadedViewModel().fillValidForm()
    sessions.failWith = PlannedSessionError.PERMISSION_DENIED

    viewModel.save()
    runCurrent()

    assertEquals(PlanSessionRequestError.PERMISSION_DENIED, viewModel.uiState.value.requestError)
  }

  @Test
  fun isSavingWhileTheRequestRunsAndASecondTapIsIgnored() = runTest {
    val search = CompletableDeferred<MapLocation?>()
    val locations = FakeMapLocationRepository(cityResponse = search)
    val viewModel = loadedViewModel(locations).fillValidForm()

    viewModel.save()
    runCurrent()
    assertTrue(viewModel.uiState.value.isSaving)
    viewModel.save()
    viewModel.cancelSession()
    runCurrent()
    search.complete(LAUSANNE)
    runCurrent()

    assertEquals(1, locations.searchQueries.size)
    assertEquals(1, sessions.saveCalls)
    assertEquals(0, sessions.cancelCalls)
    assertTrue(viewModel.uiState.value.isDone)
  }

  @Test
  fun aTapAfterTheSessionIsSavedIsIgnored() = runTest {
    val locations = FakeMapLocationRepository(city = LAUSANNE)
    val viewModel = loadedViewModel(locations).fillValidForm()
    viewModel.save()
    runCurrent()
    assertTrue(viewModel.uiState.value.isDone)

    // The screen has not closed yet: a tap still reaches the ViewModel.
    viewModel.save()
    viewModel.cancelSession()
    runCurrent()

    assertEquals(1, locations.searchQueries.size)
    assertEquals(1, sessions.saveCalls)
    assertEquals(0, sessions.cancelCalls)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  @Test
  fun offlineSaveMakesNoRequest() = runTest {
    val locations = FakeMapLocationRepository(city = LAUSANNE)
    val viewModel =
        loadedViewModel(locations, FakeConnectivityRepository(isOnline = false)).fillValidForm()

    viewModel.save()
    runCurrent()

    assertEquals(PlanSessionRequestError.NEEDS_CONNECTION, viewModel.uiState.value.requestError)
    assertEquals(emptyList<String>(), locations.searchQueries)
    assertEquals(0, sessions.saveCalls)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  @Test
  fun connectionLostDuringTheSearchEndsWithNeedsConnection() = runTest {
    val search = CompletableDeferred<MapLocation?>()
    val connectivity = FakeConnectivityRepository(isOnline = true)
    val viewModel =
        loadedViewModel(FakeMapLocationRepository(cityResponse = search), connectivity)
            .fillValidForm()
    viewModel.save()
    runCurrent()

    connectivity.online.value = false
    runCurrent()

    assertEquals(PlanSessionRequestError.NEEDS_CONNECTION, viewModel.uiState.value.requestError)
    assertFalse(viewModel.uiState.value.isSaving)
    assertEquals(0, sessions.saveCalls)
  }

  // ==========================================
  // CANCELLING
  // ==========================================

  @Test
  fun cancelSessionCancelsAndCloses() = runTest {
    sessions.saveNextSession(EXISTING)
    val viewModel = loadedViewModel()
    viewModel.openDialog(PlanSessionDialog.CANCEL_CONFIRMATION)

    viewModel.cancelSession()
    runCurrent()

    assertEquals(1, sessions.cancelCalls)
    assertNull(storedSession())
    assertNull(viewModel.uiState.value.openDialog)
    assertTrue(viewModel.uiState.value.isDone)
  }

  @Test
  fun cancelFailureShowsAnErrorAndKeepsTheSession() = runTest {
    sessions.saveNextSession(EXISTING)
    val viewModel = loadedViewModel()
    sessions.failWith = PlannedSessionError.UNKNOWN

    viewModel.cancelSession()
    runCurrent()

    assertEquals(PlanSessionRequestError.CANCEL_FAILED, viewModel.uiState.value.requestError)
    assertFalse(viewModel.uiState.value.isSaving)
    assertFalse(viewModel.uiState.value.isDone)
    assertEquals(EXISTING, storedSession())
  }

  @Test
  fun offlineCancelMakesNoRequest() = runTest {
    sessions.saveNextSession(EXISTING)
    val viewModel = loadedViewModel(connectivity = FakeConnectivityRepository(isOnline = false))

    viewModel.cancelSession()
    runCurrent()

    assertEquals(PlanSessionRequestError.NEEDS_CONNECTION, viewModel.uiState.value.requestError)
    assertEquals(0, sessions.cancelCalls)
  }

  // ==========================================
  // LEAVING
  // ==========================================

  @Test
  fun aFormBackToTheLoadedSessionLeavesWithoutAsking() = runTest {
    sessions.saveNextSession(EXISTING)
    val viewModel = loadedViewModel()

    viewModel.onFreeSeatsChange((EXISTING.freeSeats + 1).toString())
    viewModel.onFreeSeatsChange(EXISTING.freeSeats.toString())
    // The saved name is trimmed, so spaces around it change nothing.
    viewModel.onPlaceNameChange(" ${EXISTING.placeName} ")
    viewModel.requestLeave("Map")

    assertNull(viewModel.uiState.value.openDialog)
    assertTrue(viewModel.uiState.value.isDiscarded)
    assertEquals("Map", viewModel.uiState.value.leaveTab)
  }

  @Test
  fun leavingAChangedFormAsksFirst() = runTest {
    val viewModel = loadedViewModel().apply { onPlaceNameChange("Bern") }

    viewModel.requestLeave("Map")
    assertEquals(PlanSessionDialog.DISCARD_CHANGES, viewModel.uiState.value.openDialog)
    assertFalse(viewModel.uiState.value.isDiscarded)

    viewModel.discard()
    assertNull(viewModel.uiState.value.openDialog)
    assertTrue(viewModel.uiState.value.isDiscarded)
    assertEquals("Map", viewModel.uiState.value.leaveTab)
  }

  @Test
  fun changingAnyFieldAsksBeforeLeaving() = runTest {
    sessions.saveNextSession(EXISTING)
    val edits: Map<String, PlanSessionViewModel.() -> Unit> =
        mapOf(
            "date" to { onDateChange(EXISTING.dateTime.toLocalDate().plusDays(1)) },
            "time" to { onTimeChange(EXISTING.dateTime.toLocalTime().plusHours(1)) },
            "pickedLocation" to { onLocationPicked(LAUSANNE) },
            "freeSeats" to { onFreeSeatsChange((EXISTING.freeSeats + 1).toString()) },
            "showOnMap" to { onShowOnMapChange(!EXISTING.showOnMap) },
        )

    // Each field changes alone, on its own screen, so the failure names every field not checked.
    val leftWithoutAsking = edits.filterValues { edit ->
      val viewModel = loadedViewModel().apply(edit)
      viewModel.requestLeave()
      viewModel.uiState.value.openDialog != PlanSessionDialog.DISCARD_CHANGES
    }
    assertEquals(emptySet<String>(), leftWithoutAsking.keys)
  }

  @Test
  fun leavingIsIgnoredWhileSavingAndOnceSaved() = runTest {
    val search = CompletableDeferred<MapLocation?>()
    val viewModel =
        loadedViewModel(FakeMapLocationRepository(cityResponse = search)).fillValidForm()
    viewModel.save()
    runCurrent()

    // Leaving now would drop the request.
    viewModel.requestLeave()
    assertNull(viewModel.uiState.value.openDialog)
    assertFalse(viewModel.uiState.value.isDiscarded)

    search.complete(LAUSANNE)
    runCurrent()
    // Saved: the screen closes through isDone, without asking about the saved changes.
    viewModel.requestLeave()

    assertTrue(viewModel.uiState.value.isDone)
    assertNull(viewModel.uiState.value.openDialog)
    assertFalse(viewModel.uiState.value.isDiscarded)
  }

  // ==========================================
  // IGNORED INPUT
  // ==========================================

  @Test
  fun inputIsIgnoredWhileLoading() = runTest {
    val locations = FakeMapLocationRepository(city = LAUSANNE)
    val viewModel = createViewModel(locations)
    viewModel.fillValidForm()
    viewModel.save()
    viewModel.cancelSession()
    runCurrent()

    assertEquals(PlanSessionUiState(isLoading = false), viewModel.uiState.value)
    assertEquals(emptyList<String>(), locations.searchQueries)
    assertEquals(0, sessions.saveCalls)
    assertEquals(0, sessions.cancelCalls)
  }

  @Test
  fun inputIsIgnoredAfterALoadFailure() = runTest {
    sessions.observeFailure = PlannedSessionError.UNKNOWN
    val viewModel = loadedViewModel().fillValidForm()
    viewModel.save()
    viewModel.cancelSession()
    runCurrent()

    assertEquals(PlanSessionRequestError.LOAD_FAILED, viewModel.uiState.value.requestError)
    assertEquals("", viewModel.uiState.value.placeName)
    assertEquals(0, sessions.saveCalls)
    assertEquals(0, sessions.cancelCalls)
  }

  @Test
  fun editsAreIgnoredWhileSaving() = runTest {
    val search = CompletableDeferred<MapLocation?>()
    val viewModel =
        loadedViewModel(FakeMapLocationRepository(cityResponse = search)).fillValidForm()
    viewModel.save()
    runCurrent()

    viewModel.onPlaceNameChange("Genève")
    search.complete(LAUSANNE)
    runCurrent()

    assertEquals("Lausanne gare", viewModel.uiState.value.placeName)
    assertEquals("Lausanne gare", storedSession()?.placeName)
  }

  // ==========================================
  // PLACE PICKED ON THE MAP
  // ==========================================

  @Test
  fun aPickedPlaceIsSavedWithoutSearching() = runTest {
    val locations = FakeMapLocationRepository(city = LAUSANNE)
    val viewModel = loadedViewModel(locations).fillValidForm()

    viewModel.onLocationPicked(PICKED)
    viewModel.save()
    runCurrent()

    assertEquals(emptyList<String>(), locations.searchQueries)
    assertEquals(PICKED.latitude, storedSession()?.latitude)
    assertEquals(PICKED.longitude, storedSession()?.longitude)
    assertEquals("Lausanne gare", storedSession()?.placeName)
    assertTrue(viewModel.uiState.value.isDone)
  }

  @Test
  fun aPickedPlaceAcceptsANameTheSearchDoesNotKnow() = runTest {
    val viewModel = loadedViewModel(FakeMapLocationRepository(city = null)).fillValidForm()
    viewModel.onPlaceNameChange("Cabane du lac")

    viewModel.onLocationPicked(PICKED)
    viewModel.save()
    runCurrent()

    assertEquals("Cabane du lac", storedSession()?.placeName)
    assertEquals(PICKED.latitude, storedSession()?.latitude)
    assertTrue(viewModel.uiState.value.fieldErrors.isEmpty())
  }

  @Test
  fun typingANewNameDropsThePickedPlace() = runTest {
    val locations = FakeMapLocationRepository(city = LAUSANNE)
    val viewModel = loadedViewModel(locations).fillValidForm()
    viewModel.onLocationPicked(PICKED)

    viewModel.onPlaceNameChange("Lausanne gare ouest")
    viewModel.save()
    runCurrent()

    assertNull(viewModel.uiState.value.pickedLocation)
    assertEquals(listOf("Lausanne gare ouest"), locations.searchQueries)
    assertEquals(LAUSANNE.latitude, storedSession()?.latitude)
  }

  @Test
  fun theSameNameKeepsThePickedPlace() = runTest {
    sessions.saveNextSession(EXISTING)
    val locations = FakeMapLocationRepository(city = LAUSANNE)
    val viewModel = loadedViewModel(locations)

    // The keyboard may add a space: still the same place.
    viewModel.onPlaceNameChange(EXISTING.placeName + " ")
    viewModel.save()
    runCurrent()

    assertEquals(emptyList<String>(), locations.searchQueries)
    assertEquals(EXISTING.latitude, storedSession()?.latitude)
  }

  @Test
  fun thePickerNeedsAPlaceNameFirst() = runTest {
    val locations = FakeMapLocationRepository(city = LAUSANNE)
    val viewModel = loadedViewModel(locations)

    viewModel.openLocationPicker(canUseDeviceLocation = true)
    viewModel.onPlaceNameChange("   ")
    viewModel.openLocationPicker(canUseDeviceLocation = true)
    runCurrent()

    assertNull(viewModel.uiState.value.openDialog)
    assertEquals(0, locations.deviceLocationRequests)
  }

  @Test
  fun theLoadedSessionKeepsItsPlace() = runTest {
    sessions.saveNextSession(EXISTING)

    val viewModel = loadedViewModel()

    assertEquals(
        MapLocation(EXISTING.latitude, EXISTING.longitude),
        viewModel.uiState.value.pickedLocation,
    )
  }

  @Test
  fun pickingAPlaceClosesThePickerAndCancellingKeepsThePreviousOne() = runTest {
    val locations = FakeMapLocationRepository(city = LAUSANNE)
    val viewModel = loadedViewModel(locations).apply { onPlaceNameChange("Lausanne gare") }

    viewModel.openLocationPicker(canUseDeviceLocation = false)
    assertEquals(PlanSessionDialog.LOCATION, viewModel.uiState.value.openDialog)
    viewModel.onLocationPicked(PICKED)
    assertEquals(PICKED, viewModel.uiState.value.pickedLocation)
    assertNull(viewModel.uiState.value.openDialog)

    viewModel.openLocationPicker(canUseDeviceLocation = false)
    viewModel.closeDialog()

    assertEquals(PICKED, viewModel.uiState.value.pickedLocation)
    assertNull(viewModel.uiState.value.openDialog)
  }

  @Test
  fun thePickerAsksForTheDeviceLocationOnlyWithPermissionAndNoSpot() = runTest {
    val device = MapLocation(46.2, 6.1)
    val locations = FakeMapLocationRepository(deviceLocation = device)
    val viewModel = loadedViewModel(locations).apply { onPlaceNameChange("Lausanne gare") }

    viewModel.openLocationPicker(canUseDeviceLocation = false)
    runCurrent()
    assertEquals(0, locations.deviceLocationRequests)

    viewModel.openLocationPicker(canUseDeviceLocation = true)
    runCurrent()
    assertEquals(1, locations.deviceLocationRequests)
    assertEquals(device, viewModel.uiState.value.deviceLocation)

    viewModel.onLocationPicked(PICKED)
    viewModel.openLocationPicker(canUseDeviceLocation = true)
    runCurrent()
    assertEquals(1, locations.deviceLocationRequests)
  }

  @Test
  fun aDeviceLocationFailureLeavesThePickerOnItsDefaultView() = runTest {
    val locations = FakeMapLocationRepository(deviceLocationFailure = IOException("No fix"))
    val viewModel = loadedViewModel(locations).apply { onPlaceNameChange("Lausanne gare") }

    viewModel.openLocationPicker(canUseDeviceLocation = true)
    runCurrent()

    assertEquals(1, locations.deviceLocationRequests)
    assertNull(viewModel.uiState.value.deviceLocation)
    assertNull(viewModel.uiState.value.requestError)
    assertEquals(PlanSessionDialog.LOCATION, viewModel.uiState.value.openDialog)
  }

  @Test
  fun pickingIsIgnoredWhileSaving() = runTest {
    val search = CompletableDeferred<MapLocation?>()
    val viewModel =
        loadedViewModel(FakeMapLocationRepository(cityResponse = search)).fillValidForm()
    viewModel.save()
    runCurrent()

    viewModel.onLocationPicked(PICKED)
    viewModel.openLocationPicker(canUseDeviceLocation = false)
    search.complete(LAUSANNE)
    runCurrent()

    assertNull(viewModel.uiState.value.openDialog)
    assertNull(viewModel.uiState.value.pickedLocation)
    assertEquals(LAUSANNE.latitude, storedSession()?.latitude)
  }

  private companion object {
    val PICKED = MapLocation(46.53, 6.58)
    const val GROUP_ID = "group-1"
    val NOW: LocalDateTime = LocalDateTime.of(2026, 12, 1, 12, 0)
    val SESSION_DAY: LocalDate = LocalDate.of(2026, 12, 5)
    val SESSION_TIME: LocalTime = LocalTime.of(20, 0)
    val LAUSANNE = MapLocation(46.52, 6.63, "Lausanne")
    val EXISTING =
        PlannedSession(
            groupId = GROUP_ID,
            dateTime = LocalDateTime.of(2026, 12, 10, 19, 30),
            placeName = "Le Barbare, Lausanne",
            latitude = 46.0,
            longitude = 6.0,
            freeSeats = 2,
            showOnMap = true,
        )
  }
}
