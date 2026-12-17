// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.sessions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.jdrnexus.model.connectivity.ConnectivityRepository
import com.github.se.jdrnexus.model.connectivity.OfflineException
import com.github.se.jdrnexus.model.connectivity.failWhenOffline
import com.github.se.jdrnexus.model.connectivity.isOnlineIn
import com.github.se.jdrnexus.model.map.CitySearchUnavailableException
import com.github.se.jdrnexus.model.map.MapLocation
import com.github.se.jdrnexus.model.map.MapLocationRepository
import com.github.se.jdrnexus.model.plannedSession.PlannedSession
import com.github.se.jdrnexus.model.plannedSession.PlannedSessionError
import com.github.se.jdrnexus.model.plannedSession.PlannedSessionException
import com.github.se.jdrnexus.model.plannedSession.PlannedSessionRepository
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Plans, edits and cancels the next session of the group [groupId] for its Game Master.
 *
 * On creation it reads the group's current session once from [plannedSessionRepository] and fills
 * the form with it. [save] checks every field, takes the point picked on the map or else turns the
 * place into coordinates with [MapLocationRepository.searchCity], then saves; [cancelSession]
 * removes the session. Both need the server: they fail with
 * [PlanSessionRequestError.NEEDS_CONNECTION] while [connectivityRepository] reports the device
 * offline. Once one succeeds, [PlanSessionUiState.isDone] is set and the screen closes. Leaving
 * goes through [requestLeave], which asks first when the form differs from the loaded session.
 *
 * @param now the current time, which a session must start after.
 */
class PlanSessionViewModel(
    private val groupId: String,
    private val plannedSessionRepository: PlannedSessionRepository,
    private val locationRepository: MapLocationRepository,
    private val connectivityRepository: ConnectivityRepository,
    private val now: () -> LocalDateTime = LocalDateTime::now,
) : ViewModel(), PlanSessionVM {

  private val _uiState = MutableStateFlow(PlanSessionUiState())
  override val uiState: StateFlow<PlanSessionUiState> = _uiState.asStateFlow()

  override val isOnline: StateFlow<Boolean> = connectivityRepository.isOnlineIn(viewModelScope)

  /** The form as loaded, which [hasUnsavedChanges] compares the current form to. */
  private var loaded = PlanSessionUiState()

  init {
    load()
  }

  override fun retryLoad() = load()

  override fun onDateChange(date: LocalDate) = edit { copy(date = date, openDialog = null) }

  override fun onTimeChange(time: LocalTime) = edit { copy(time = time, openDialog = null) }

  override fun onPlaceNameChange(text: String) = edit {
    // A different name is a different place: drop the pin so that the new name is looked up.
    copy(
        placeName = text,
        pickedLocation = pickedLocation.takeIf { text.trim() == placeName.trim() },
    )
  }

  override fun onFreeSeatsChange(text: String) = edit {
    copy(freeSeats = text.filter(Char::isDigit).take(MAX_SEATS_DIGITS).toIntOrNull())
  }

  override fun onShowOnMapChange(show: Boolean) = edit { copy(showOnMap = show) }

  override fun openLocationPicker(canUseDeviceLocation: Boolean) {
    val state = _uiState.value
    // A pin belongs to the name typed before it, so the name comes first.
    if (!state.isFormUsable || state.placeName.isBlank()) return
    _uiState.update { it.copy(openDialog = PlanSessionDialog.LOCATION) }
    if (state.pickedLocation != null || !canUseDeviceLocation) return
    viewModelScope.launch {
      try {
        val device = locationRepository.getDeviceLocation()
        _uiState.update { it.copy(deviceLocation = device) }
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (failure: Exception) {
        // Only the picker's starting view depends on it: it stays on its default view.
      }
    }
  }

  override fun onLocationPicked(location: MapLocation) = edit {
    copy(pickedLocation = location, openDialog = null)
  }

  override fun openDialog(dialog: PlanSessionDialog) {
    _uiState.update { it.copy(openDialog = dialog) }
  }

  override fun closeDialog() {
    _uiState.update { it.copy(openDialog = null) }
  }

  override fun save() {
    val state = _uiState.value
    // Once done, the screen is closing: a tap that still arrives must not send the request again.
    if (!state.isFormUsable || state.isDone) return
    val errors = state.fieldErrors()
    if (errors.isNotEmpty()) {
      _uiState.update { it.copy(fieldErrors = errors, requestError = null) }
      return
    }
    runRequest(PlanSessionRequestError.SAVE_FAILED) {
      val location =
          state.pickedLocation
              ?: try {
                locationRepository.searchCity(state.placeName.trim())
              } catch (cancellation: CancellationException) {
                throw cancellation
              } catch (unavailable: CitySearchUnavailableException) {
                return@runRequest PlanSessionFieldError.PLACE_SEARCH_UNAVAILABLE
              } catch (failure: Exception) {
                return@runRequest PlanSessionRequestError.PLACE_SEARCH_FAILED
              }
              ?: return@runRequest PlanSessionFieldError.PLACE_NOT_FOUND
      plannedSessionRepository
          .saveNextSession(
              PlannedSession(
                  groupId = groupId,
                  dateTime = LocalDateTime.of(state.date, state.time),
                  placeName = state.placeName.trim(),
                  latitude = location.latitude,
                  longitude = location.longitude,
                  freeSeats = requireNotNull(state.freeSeats),
                  showOnMap = state.showOnMap,
              )
          )
          .getOrThrow()
      null
    }
  }

  override fun cancelSession() {
    if (_uiState.value.let { !it.isFormUsable || it.isDone }) return
    runRequest(PlanSessionRequestError.CANCEL_FAILED) {
      plannedSessionRepository.cancelNextSession(groupId).getOrThrow()
      null
    }
  }

  override fun requestLeave(tab: String?) {
    _uiState.update {
      when {
        // Leaving would drop the request; once done, the screen is already closing.
        it.isSaving || it.isDone -> it
        it.hasUnsavedChanges ->
            it.copy(openDialog = PlanSessionDialog.DISCARD_CHANGES, leaveTab = tab)
        else -> it.copy(leaveTab = tab, isDiscarded = true)
      }
    }
  }

  override fun discard() {
    _uiState.update { it.copy(openDialog = null, isDiscarded = true) }
  }

  /** Reads the group's current session once and fills the form with it. */
  private fun load() {
    _uiState.update { it.copy(isLoading = true, requestError = null) }
    viewModelScope.launch {
      try {
        val session = plannedSessionRepository.observeNextSession(groupId).first()
        _uiState.update { it.filledWith(session).copy(isLoading = false) }
        loaded = _uiState.value
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (failure: Exception) {
        _uiState.update {
          it.copy(isLoading = false, requestError = PlanSessionRequestError.LOAD_FAILED)
        }
      }
    }
  }

  /**
   * Applies a form edit; the errors of the last attempt no longer describe the form, so clear them.
   */
  private fun edit(change: PlanSessionUiState.() -> PlanSessionUiState) {
    _uiState.update {
      if (!it.isFormUsable) it else it.change().copy(fieldErrors = emptySet(), requestError = null)
    }
  }

  /**
   * Whether the GM can change the form: its session has loaded and no request is in flight. Edits,
   * save and cancel are ignored otherwise, so nothing replaces a session the GM never saw, and what
   * is saved is what is shown.
   */
  private val PlanSessionUiState.isFormUsable: Boolean
    get() = !isLoading && requestError != PlanSessionRequestError.LOAD_FAILED && !isSaving

  /**
   * Whether the form differs from the session it was loaded with. Spaces around the place name do
   * not count: the saved name is trimmed.
   */
  private val PlanSessionUiState.hasUnsavedChanges: Boolean
    get() =
        date != loaded.date ||
            time != loaded.time ||
            placeName.trim() != loaded.placeName.trim() ||
            pickedLocation != loaded.pickedLocation ||
            freeSeats != loaded.freeSeats ||
            showOnMap != loaded.showOnMap

  /**
   * Runs [request] while the device is online, with [PlanSessionUiState.isSaving] set. [request]
   * returns null on success, or the error to show. A repository failure becomes
   * [PlanSessionRequestError.PERMISSION_DENIED] or [failure], and losing the connection becomes
   * [PlanSessionRequestError.NEEDS_CONNECTION].
   */
  private fun runRequest(
      failure: PlanSessionRequestError,
      request: suspend () -> PlanSessionError?,
  ) {
    _uiState.update {
      it.copy(isSaving = true, fieldErrors = emptySet(), requestError = null, openDialog = null)
    }
    viewModelScope.launch {
      val error =
          try {
            connectivityRepository.isOnline.failWhenOffline { request() }
          } catch (cancellation: CancellationException) {
            throw cancellation
          } catch (offline: OfflineException) {
            PlanSessionRequestError.NEEDS_CONNECTION
          } catch (refused: PlannedSessionException) {
            if (refused.error == PlannedSessionError.PERMISSION_DENIED) {
              PlanSessionRequestError.PERMISSION_DENIED
            } else {
              failure
            }
          } catch (other: Exception) {
            failure
          }
      _uiState.update { state ->
        when (error) {
          null -> state.copy(isSaving = false, isDone = true)
          is PlanSessionFieldError -> state.copy(isSaving = false, fieldErrors = setOf(error))
          is PlanSessionRequestError -> state.copy(isSaving = false, requestError = error)
        }
      }
    }
  }

  /** The field errors of this form, all at once, checked against [now]. */
  private fun PlanSessionUiState.fieldErrors(): Set<PlanSessionFieldError> = buildSet {
    if (date == null) add(PlanSessionFieldError.DATE_MISSING)
    if (time == null) add(PlanSessionFieldError.TIME_MISSING)
    if (date != null && time != null && !LocalDateTime.of(date, time).isAfter(now())) {
      add(PlanSessionFieldError.DATE_IN_PAST)
    }
    if (placeName.isBlank()) add(PlanSessionFieldError.PLACE_BLANK)
    if (freeSeats == null) add(PlanSessionFieldError.SEATS_MISSING)
  }

  private fun PlanSessionUiState.filledWith(session: PlannedSession?): PlanSessionUiState =
      if (session == null) this
      else
          copy(
              hasExistingSession = true,
              date = session.dateTime.toLocalDate(),
              time = session.dateTime.toLocalTime(),
              placeName = session.placeName,
              pickedLocation = MapLocation(session.latitude, session.longitude),
              freeSeats = session.freeSeats,
              showOnMap = session.showOnMap,
          )

  private companion object {
    /** Two digits: at most 99 free seats. */
    const val MAX_SEATS_DIGITS = 2
  }
}
