// Co-authored-by: OpenAI Codex
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.map

import com.github.se.jdrnexus.model.group.MapJoinError
import java.time.LocalDateTime
import kotlinx.coroutines.flow.StateFlow

/** Coordinates and an optional label for a map location. */
data class MapCoordinates(
    val latitude: Double,
    val longitude: Double,
    val label: String? = null,
)

/** A campaign session, ready for display as a map marker or selected-game detail. */
data class MapGameUiModel(
    val id: String,
    val coordinates: MapCoordinates,
    val title: String,
    /** The Game Master's name; blank when they have none, and the Map then shows its own text. */
    val gameMasterName: String,
    val dateTime: LocalDateTime,
    val availableSeats: Int,
    val distanceKm: Double? = null,
    /**
     * Whether this is the next session of one of the user's groups rather than a public listing.
     */
    val isOwnGroup: Boolean = false,
    /** The group's description; "" when it has none. */
    val description: String = "",
    /** The name of the session's place; "" when it is not known. */
    val placeName: String = "",
)

/**
 * Filters selected in the map screen; [MapVM.onFiltersChange] applies them to the visible games at
 * once.
 */
data class MapFilters(
    val onlyGamesWithAvailableSeats: Boolean = false,
)

/** Camera target and zoom selected by the ViewModel. */
data class MapCamera(val target: MapCoordinates, val zoom: Float)

/** The operation associated with a map status or active request. */
enum class MapOperation {
  GAMES,
  CITY_SEARCH,
  DEVICE_LOCATION,
}

/** Kind of message shown over the map. */
enum class MapStatusType {
  EMPTY,
  ERROR,
  PERMISSION_DENIED,
}

/** Which message the map screen shows in its status banner; the screen chooses the wording. */
enum class MapMessage {
  /** The city search was submitted blank. */
  CITY_NAME_REQUIRED,
  /** The city search found no match. */
  CITY_NOT_FOUND,
  /** No game was loaded around the shown place. */
  NO_GAMES,
  /** Games were loaded but none passes the filters. */
  NO_GAMES_MATCH_FILTERS,
  /** The location permission was refused or revoked. */
  PERMISSION_DENIED,
  /** The city search failed for any reason other than finding no match. */
  CITY_SEARCH_FAILED,
  /** The device has no address search service: searching again cannot help. */
  CITY_SEARCH_UNAVAILABLE,
  /** Loading the games failed. */
  GAMES_LOAD_FAILED,
  /** Getting the device location failed for a reason other than the two below. */
  DEVICE_LOCATION_FAILED,
  /** `DeviceLocationError.PROVIDERS_DISABLED`: location is switched off on the device. */
  LOCATION_PROVIDERS_DISABLED,
  /** `DeviceLocationError.NO_FIX`: location is on but returned no position. */
  LOCATION_UNAVAILABLE,
}

/**
 * A typed message shown over the map, with retry support when appropriate.
 *
 * @property message which sentence to show; the screen resolves it with `mapMessageRes`.
 * @property canRetry whether the screen should offer a retry. [MapVM] has no generic retry: the
 *   screen repeats the action of [operation]. [MapOperation.GAMES] calls [MapVM.loadNearbyGames],
 *   [MapOperation.CITY_SEARCH] calls [MapVM.searchCity], and [MapOperation.DEVICE_LOCATION]
 *   launches the permission request again. That request returns at once when the permission is
 *   already granted, so [MapVM.onLocationPermissionResult] always receives the real permission.
 */
data class MapStatus(
    val operation: MapOperation,
    val type: MapStatusType,
    val message: MapMessage,
    val canRetry: Boolean = false,
)

/** Joining the group of [MapUiState.selectedGame] from its details popup. */
data class MapJoinUiState(
    /** Whether a join request runs. While it does, the details popup stays open. */
    val isJoining: Boolean = false,
    /** Why the last join of the selected game failed, or null; cleared when the popup closes. */
    val error: MapJoinError? = null,
    /** Games refused as no longer available: their Join button stays disabled. */
    val unavailableGameIds: Set<String> = emptySet(),
    /** The game just joined, shown in the "Group joined" popup, or null when it is closed. */
    val joinedGame: MapGameUiModel? = null,
)

/** Immutable state consumed by the map screen. */
data class MapUiState(
    /** Games loaded for the map that match [filters]. */
    val games: List<MapGameUiModel> = emptyList(),
    /**
     * Id of the selected game in [games], or null if none is selected. Cleared when the game stops
     * matching [appliedFilters] or a reload no longer returns it.
     */
    val selectedGameId: String? = null,
    /**
     * Coordinates of the last successful city search; cleared when the device location is fetched.
     */
    val searchedCity: MapCoordinates? = null,
    /** Last device location fetched, or null if none yet. */
    val userLocation: MapCoordinates? = null,
    /**
     * Camera target and zoom; null until a search, device location, selection or loaded game sets
     * it.
     */
    val camera: MapCamera? = null,
    /** Text currently typed in the city search field. */
    val cityQuery: String = "",
    /** Filters applied to [games] and shown in the filter controls. */
    val filters: MapFilters = MapFilters(),
    /** Whether the filter controls are shown below the city search. */
    val filtersExpanded: Boolean = false,
    /** Operations currently in progress. */
    val loadingOperations: Set<MapOperation> = emptySet(),
    /** Message shown over the map, or null when there is none. */
    val status: MapStatus? = null,
    /** Whether the details popup of [selectedGame] is open; never true without a selected game. */
    val isDetailsOpen: Boolean = false,
    /** The join of [selectedGame] from its details popup. */
    val join: MapJoinUiState = MapJoinUiState(),
) {
  /** Whether any map request is active. */
  val isLoading: Boolean
    get() = loadingOperations.isNotEmpty()

  /**
   * The game in [games] whose id is [selectedGameId], or null if none is selected. Read from
   * [games] each time, so it always shows the latest loaded details of that game.
   */
  val selectedGame: MapGameUiModel?
    get() = games.firstOrNull { it.id == selectedGameId }

  /**
   * Whether [MapVM.joinSelectedGame] sends a join for [selectedGame]: a game is selected, it is not
   * one of the user's groups, it has a seat, it was not refused as no longer available, and no join
   * runs. Being offline is not part of it: the join then fails with the retry message.
   */
  val canJoinSelectedGame: Boolean
    get() =
        selectedGame?.let {
          !it.isOwnGroup &&
              it.availableSeats > 0 &&
              it.id !in join.unavailableGameIds &&
              !join.isJoining
        } ?: false
}

/** UI-facing contract for discovering and selecting nearby campaign sessions. */
interface MapVM {
  /** The current state of the map screen. */
  val uiState: StateFlow<MapUiState>

  /** Whether the device is online; joining a group needs a connection. */
  val isOnline: StateFlow<Boolean>

  /**
   * Loads games around the searched city, otherwise around the device location, otherwise without a
   * center, replacing any games request in progress.
   */
  fun loadNearbyGames()

  /** Stores [query] as the city text and clears a pending city search status message. */
  fun onCityQueryChange(query: String)

  /**
   * Searches the city currently stored in [MapUiState.cityQuery]. On a device that cannot search
   * addresses, says so and loads every session instead, so moving the map finds games anywhere.
   */
  fun searchCity()

  /**
   * Selects the visible game with [gameId] and moves the camera to it. A null or unknown id clears
   * the selection and leaves the camera where it is.
   */
  fun selectGame(gameId: String?)

  /** Fetches the device location when granted, otherwise reports permission denial. */
  fun onLocationPermissionResult(granted: Boolean)

  /** Shows or hides the filter controls; does not change the filters themselves. */
  fun onFiltersExpandedChange(expanded: Boolean)

  /** Stores [filters] and applies them to the loaded games at once. */
  fun onFiltersChange(filters: MapFilters)

  /**
   * Opens or closes the details popup of the selected game. Opening is ignored when no game is
   * selected.
   */
  fun onDetailsOpenChange(open: Boolean)

  /**
   * Joins the group of the selected game, taking one of its seats. Ignored while a join runs and
   * for a game of the user's own groups, without seats or no longer available. On success the
   * details popup closes and [MapJoinUiState.joinedGame] opens the "Group joined" popup; on failure
   * [MapJoinUiState.error] says why. Offline, or if the connection drops during the request, it
   * fails with [MapJoinError.NETWORK].
   */
  fun joinSelectedGame()

  /** Closes the "Group joined" popup. */
  fun dismissJoined()
}
