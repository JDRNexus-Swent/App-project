// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.sessions

import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.StateFlow

/** The dialogs of the session planning screen; at most one is open at a time. */
enum class PlanSessionDialog {
  DATE,
  TIME,
  CANCEL_CONFIRMATION,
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
  GAME_SYSTEM_BLANK,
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
 * @property placeName the place as typed; it is looked up when saving.
 * @property gameSystem the game system as typed.
 * @property freeSeats number of free seats, or null while the field is empty.
 * @property showOnMap whether the session is also listed publicly on the Map.
 * @property openDialog the dialog currently shown, or null.
 * @property isSaving true while a save or a cancel is in flight.
 * @property fieldErrors the field errors found by the last save attempt.
 * @property requestError the error of the last load, save or cancel, or null.
 * @property isDone true once the session was saved or cancelled; the screen then closes.
 */
data class PlanSessionUiState(
    val isLoading: Boolean = true,
    val hasExistingSession: Boolean = false,
    val date: LocalDate? = null,
    val time: LocalTime? = null,
    val placeName: String = "",
    val gameSystem: String = "",
    val freeSeats: Int? = null,
    val showOnMap: Boolean = false,
    val openDialog: PlanSessionDialog? = null,
    val isSaving: Boolean = false,
    val fieldErrors: Set<PlanSessionFieldError> = emptySet(),
    val requestError: PlanSessionRequestError? = null,
    val isDone: Boolean = false,
)

/**
 * UI-facing contract of the session planning screen, so screen tests can pass a fake. Edits are
 * ignored until the session has loaded and while a request runs.
 */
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

  /** Stores the game system as typed. */
  fun onGameSystemChange(text: String)

  /** Keeps the digits of [text] as the number of free seats. */
  fun onFreeSeatsChange(text: String)

  /** Sets whether the session is listed publicly on the Map. */
  fun onShowOnMapChange(show: Boolean)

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
}
