// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.sessions

import androidx.compose.runtime.Stable
import com.github.se.jdrnexus.model.map.MapLocation
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.StateFlow

/** The dialogs of the session planning screen; at most one is open at a time. */
enum class PlanSessionDialog {
  DATE,
  TIME,
  CANCEL_CONFIRMATION,
  /** The map picker that sets [PlanSessionUiState.pickedLocation]. */
  LOCATION,
  /** Asks before leaving changes that were not saved: see [PlanSessionVM.requestLeave]. */
  DISCARD_CHANGES,
}

/** What went wrong on the session planning screen. The screen picks the text from `strings.xml`. */
sealed interface PlanSessionError

/** A form value to fix, shown under its field in [PlanSessionUiState.fieldErrors]. */
enum class PlanSessionFieldError : PlanSessionError {
  DATE_MISSING,
  TIME_MISSING,
  DATE_IN_PAST,
  PLACE_BLANK,
  PLACE_NOT_FOUND,
  /** The device cannot search addresses: the place must be picked on the map. */
  PLACE_SEARCH_UNAVAILABLE,
  SEATS_MISSING,
}

/** A load, save or cancel that failed, shown above Save in [PlanSessionUiState.requestError]. */
enum class PlanSessionRequestError : PlanSessionError {
  LOAD_FAILED,
  PLACE_SEARCH_FAILED,
  PERMISSION_DENIED,
  NEEDS_CONNECTION,
  SAVE_FAILED,
  CANCEL_FAILED,
}

/**
 * State of the session planning screen of one group.
 *
 * @property isLoading true until the group's current session has been read.
 * @property hasExistingSession whether a session is already planned: the screen then edits it and
 *   offers to cancel it.
 * @property date day of the session, picked in the date dialog.
 * @property time start time of the session, picked in the time dialog.
 * @property placeName the place as typed: the label players see. It is looked up when saving,
 *   unless [pickedLocation] is set.
 * @property pickedLocation the point picked on the map, or the saved point of the session being
 *   edited; saving uses it instead of looking up [placeName]. Typing a different name drops it.
 * @property deviceLocation where the device is, fetched when the map picker opens with no
 *   [pickedLocation] and the location permission granted; the picker starts there.
 * @property freeSeats number of free seats, or null while the field is empty.
 * @property showOnMap whether the session is also listed publicly on the Map.
 * @property openDialog the dialog currently shown, or null.
 * @property isSaving true while a save or a cancel is in flight.
 * @property fieldErrors the field errors found by the last save attempt.
 * @property requestError the error of the last load, save or cancel, or null.
 * @property isDone true once the session was saved or cancelled; the screen then closes.
 * @property leaveTab the bottom bar tab the Game Master is leaving to, or null to go back.
 * @property isDiscarded true once the Game Master left without saving; the screen then goes back,
 *   or to [leaveTab].
 */
data class PlanSessionUiState(
    val isLoading: Boolean = true,
    val hasExistingSession: Boolean = false,
    val date: LocalDate? = null,
    val time: LocalTime? = null,
    val placeName: String = "",
    val pickedLocation: MapLocation? = null,
    val deviceLocation: MapLocation? = null,
    val freeSeats: Int? = null,
    val showOnMap: Boolean = false,
    val openDialog: PlanSessionDialog? = null,
    val isSaving: Boolean = false,
    val fieldErrors: Set<PlanSessionFieldError> = emptySet(),
    val requestError: PlanSessionRequestError? = null,
    val isDone: Boolean = false,
    val leaveTab: String? = null,
    val isDiscarded: Boolean = false,
)

/**
 * UI-facing contract of the session planning screen, so screen tests can pass a fake. Edits are
 * ignored until the session has loaded and while a request runs.
 *
 * [Stable]: an implementation shows its changes only through [uiState] and [isOnline], and two view
 * models are equal only when they are the same instance. Compose can then compare the screen's view
 * model argument directly, instead of also generating a check for an argument it cannot compare.
 */
@Stable
interface PlanSessionVM {
  /** The current state of the screen. */
  val uiState: StateFlow<PlanSessionUiState>

  /** Whether the device is online; saving and cancelling need the server. */
  val isOnline: StateFlow<Boolean>

  /** Reads the group's current session again after [PlanSessionRequestError.LOAD_FAILED]. */
  fun retryLoad()

  /** Sets the day of the session and closes the date dialog. */
  fun onDateChange(date: LocalDate)

  /** Sets the start time of the session and closes the time dialog. */
  fun onTimeChange(time: LocalTime)

  /** Stores the place as typed. */
  fun onPlaceNameChange(text: String)

  /** Keeps the digits of [text] as the number of free seats. */
  fun onFreeSeatsChange(text: String)

  /** Sets whether the session is listed publicly on the Map. */
  fun onShowOnMapChange(show: Boolean)

  /**
   * Opens the map picker; ignored while [PlanSessionUiState.placeName] is blank. With no
   * [PlanSessionUiState.pickedLocation] and [canUseDeviceLocation] (the location permission is
   * granted), also fetches the device location for the picker to start at; a failure leaves the
   * picker on its default view.
   */
  fun openLocationPicker(canUseDeviceLocation: Boolean)

  /** Sets the session's place to [location], picked on the map, and closes the picker. */
  fun onLocationPicked(location: MapLocation)

  /** Shows [dialog]. */
  fun openDialog(dialog: PlanSessionDialog)

  /** Closes the open dialog. */
  fun closeDialog()

  /**
   * Checks the form, looks up the place and saves the session. Ignored until the session has
   * loaded, while a request runs, and once the session was saved or cancelled.
   */
  fun save()

  /**
   * Cancels the planned session. Ignored until the session has loaded, while a request runs, and
   * once it is done.
   */
  fun cancelSession()

  /**
   * Leaves the screen, to the bottom bar's [tab] or back when it is null. When the form differs
   * from the loaded session, first asks with [PlanSessionDialog.DISCARD_CHANGES]; otherwise sets
   * [PlanSessionUiState.isDiscarded]. Ignored while a request runs, which leaving would drop, and
   * once the session was saved or cancelled.
   */
  fun requestLeave(tab: String? = null)

  /** Leaves without saving, from the discard dialog: sets [PlanSessionUiState.isDiscarded]. */
  fun discard()
}
