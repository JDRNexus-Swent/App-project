// Co-authored-by: OpenAI Codex
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.connectivity.ConnectivityRepository
import com.github.se.jdrnexus.model.connectivity.OfflineException
import com.github.se.jdrnexus.model.connectivity.failWhenOffline
import com.github.se.jdrnexus.model.connectivity.isOnlineIn
import com.github.se.jdrnexus.model.group.GroupRepository
import com.github.se.jdrnexus.model.group.MapJoinError
import com.github.se.jdrnexus.model.group.MapJoinException
import com.github.se.jdrnexus.model.map.DeviceLocationError
import com.github.se.jdrnexus.model.map.DeviceLocationException
import com.github.se.jdrnexus.model.map.MapGame
import com.github.se.jdrnexus.model.map.MapLocation
import com.github.se.jdrnexus.model.map.MapLocationRepository
import com.github.se.jdrnexus.model.map.MapRepository
import com.github.se.jdrnexus.model.map.MapRepositoryProvider
import com.github.se.jdrnexus.model.plannedSession.PlannedSession
import com.github.se.jdrnexus.model.plannedSession.PlannedSessionRepository
import java.time.LocalDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Coordinates map data requests and exposes map screen state: the public listings around a point,
 * from [mapRepository], and the next session of each of the signed-in user's groups, which is shown
 * whatever its distance and the filters. Sessions whose start has passed by [now] are hidden. The
 * screen obtains it with `viewModel<MapViewModel>(factory = MapViewModel.factory(...))`; tests pass
 * fake repositories.
 */
class MapViewModel(
    private val mapRepository: MapRepository,
    private val locationRepository: MapLocationRepository,
    private val plannedSessionRepository: PlannedSessionRepository,
    private val groupRepository: GroupRepository,
    private val authRepository: AuthRepository,
    private val connectivityRepository: ConnectivityRepository,
    private val now: () -> LocalDateTime = LocalDateTime::now,
) : ViewModel(), MapVM {

  private val _uiState = MutableStateFlow(MapUiState())
  override val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

  override val isOnline: StateFlow<Boolean> = connectivityRepository.isOnlineIn(viewModelScope)

  private var allGames: List<MapGameUiModel> = emptyList()
  /** The next sessions of the signed-in user's groups, as last emitted. */
  private var ownSessions: List<PlannedSession> = emptyList()
  /** The descriptions of the signed-in user's groups, by group id, as last emitted. */
  private var ownDescriptions: Map<String, String> = emptyMap()
  private var hasLoadedGames = false
  /** True once the own sessions have been emitted at least once. */
  private var hasReceivedOwnSessions = false
  /**
   * True while the camera follows the earliest visible session. It turns false once the own
   * sessions have emitted and a public load has succeeded (a failed load does not count, so Retry
   * still centres the Map), or as soon as a city is found, the device location arrives or a game is
   * selected.
   */
  private var cameraFollowsEarliestSession = true
  private var gamesJob: Job? = null
  private var citySearchJob: Job? = null
  private var deviceLocationJob: Job? = null

  init {
    viewModelScope.launch {
      observeOwnSessions().collect { sessions ->
        ownSessions = sessions
        hasReceivedOwnSessions = true
        _uiState.update { it.withAllGames() }
        centreOnEarliestGameIfAutomatic()
      }
    }
  }

  override fun loadNearbyGames() {
    val location = _uiState.value.searchedCity?.toModel() ?: _uiState.value.userLocation?.toModel()
    loadGamesNear(location)
  }

  override fun onCityQueryChange(query: String) {
    _uiState.update { state ->
      state.copy(
          cityQuery = query,
          status = if (state.status?.operation == MapOperation.CITY_SEARCH) null else state.status,
      )
    }
  }

  override fun searchCity() {
    val query = _uiState.value.cityQuery.trim()
    if (query.isEmpty()) {
      finishOperation(
          MapOperation.CITY_SEARCH,
          MapStatus(MapOperation.CITY_SEARCH, MapStatusType.ERROR, MapMessage.CITY_NAME_REQUIRED),
      )
      return
    }

    cancelLocationRequests()
    beginOperation(MapOperation.CITY_SEARCH)
    citySearchJob =
        launchOperation(MapOperation.CITY_SEARCH, MapMessage.CITY_SEARCH_FAILED) {
          val location = locationRepository.searchCity(query)
          currentCoroutineContext().ensureActive()
          if (location == null) {
            finishOperation(
                MapOperation.CITY_SEARCH,
                MapStatus(MapOperation.CITY_SEARCH, MapStatusType.ERROR, MapMessage.CITY_NOT_FOUND),
            )
            return@launchOperation
          }

          cameraFollowsEarliestSession = false
          _uiState.update {
            it.copy(
                searchedCity = location.toUi(),
                camera = MapCamera(location.toUi(), CITY_ZOOM),
            )
          }
          replaceOperation(MapOperation.CITY_SEARCH, MapOperation.GAMES)
          loadGamesNear(location, operationAlreadyStarted = true)
        }
  }

  override fun selectGame(gameId: String?) {
    val selected = gameId?.let { id -> _uiState.value.games.firstOrNull { it.id == id } }
    if (selected != null) cameraFollowsEarliestSession = false
    _uiState.update { state ->
      state.copy(
          selectedGameId = selected?.id,
          camera = selected?.let { MapCamera(it.coordinates, GAME_ZOOM) } ?: state.camera,
          isDetailsOpen = state.isDetailsOpen && selected != null,
          join = state.join.copy(error = null),
      )
    }
  }

  override fun onDetailsOpenChange(open: Boolean) {
    _uiState.update {
      // The popup stays open while a join runs, so its result is never missed.
      if (!open && it.join.isJoining) it
      else if (open) it.copy(isDetailsOpen = it.selectedGame != null)
      // Filtered again: a game that filled up while its popup was open now follows the filters.
      else it.copy(isDetailsOpen = false, join = it.join.copy(error = null)).withAllGames()
    }
  }

  override fun joinSelectedGame() {
    val state = _uiState.value
    val game = state.selectedGame ?: return
    if (!state.canJoinSelectedGame) return
    _uiState.update { it.copy(join = it.join.copy(isJoining = true, error = null)) }
    viewModelScope.launch {
      val error =
          try {
            connectivityRepository.isOnline.failWhenOffline {
              val userId = authRepository.authState.first()?.uid
              if (userId == null) MapJoinError.NOT_SIGNED_IN
              else
                  groupRepository.joinGroupFromMap(game.id, userId).exceptionOrNull()?.let {
                    (it as? MapJoinException)?.error ?: MapJoinError.NETWORK
                  }
            }
          } catch (offline: OfflineException) {
            MapJoinError.NETWORK
          }
      // The listing has no seat left: the game now shows "No seats left".
      if (error == MapJoinError.FULL) allGames = allGames.withoutSeatsFor(game.id)
      _uiState.update { current ->
        val join = current.join.copy(isJoining = false, error = error)
        when (error) {
          null -> current.copy(isDetailsOpen = false, join = join.copy(joinedGame = game))
          MapJoinError.UNAVAILABLE ->
              current.copy(join = join.copy(unavailableGameIds = join.unavailableGameIds + game.id))
          // Not filtered again yet: with "open seats" on, the game would vanish with its popup
          // and the message. The list is filtered again when the popup closes.
          MapJoinError.FULL ->
              current.copy(join = join, games = current.games.withoutSeatsFor(game.id))
          else -> current.copy(join = join)
        }
      }
    }
  }

  override fun dismissJoined() {
    _uiState.update { it.copy(join = it.join.copy(joinedGame = null)) }
  }

  override fun onLocationPermissionResult(granted: Boolean) {
    if (!granted) {
      // A denial is not a new location request: a games load or city search still in flight keeps
      // running, otherwise the map would stay empty behind the denial message.
      deviceLocationJob?.cancel()
      finishOperation(
          MapOperation.DEVICE_LOCATION,
          MapStatus(
              MapOperation.DEVICE_LOCATION,
              MapStatusType.PERMISSION_DENIED,
              MapMessage.PERMISSION_DENIED,
          ),
      )
      return
    }

    cancelLocationRequests()
    beginOperation(MapOperation.DEVICE_LOCATION)
    deviceLocationJob =
        launchOperation(MapOperation.DEVICE_LOCATION, MapMessage.DEVICE_LOCATION_FAILED) {
          val location = locationRepository.getDeviceLocation()
          currentCoroutineContext().ensureActive()
          cameraFollowsEarliestSession = false
          _uiState.update {
            it.copy(
                userLocation = location.toUi(),
                searchedCity = null,
                camera = MapCamera(location.toUi(), USER_LOCATION_ZOOM),
            )
          }
          replaceOperation(MapOperation.DEVICE_LOCATION, MapOperation.GAMES)
          loadGamesNear(location, operationAlreadyStarted = true)
        }
  }

  override fun onFiltersExpandedChange(expanded: Boolean) {
    _uiState.update { it.copy(filtersExpanded = expanded) }
  }

  override fun onFiltersChange(filters: MapFilters) {
    _uiState.update { state -> state.copy(filters = filters).withAllGames() }
  }

  private fun loadGamesNear(location: MapLocation?, operationAlreadyStarted: Boolean = false) {
    gamesJob?.cancel()
    if (!operationAlreadyStarted) beginOperation(MapOperation.GAMES)
    gamesJob =
        launchOperation(MapOperation.GAMES, MapMessage.GAMES_LOAD_FAILED) {
          val loaded = mapRepository.loadGamesNear(location)
          currentCoroutineContext().ensureActive()
          allGames = loaded.map { it.toUi() }
          hasLoadedGames = true
          _uiState.update { state -> state.finishLoading(MapOperation.GAMES).withAllGames() }
          centreOnEarliestGameIfAutomatic()
        }
  }

  /**
   * Points the camera at the visible game that starts first, while [cameraFollowsEarliestSession].
   * Called whenever the own sessions or the public listings arrive, so whichever source answers
   * first can be corrected by the other. Once the own sessions have emitted and a public load has
   * succeeded, a later change (a session planned, cancelled or started) no longer moves the camera
   * away from where the user looks. [MapUiState.games] holds no own session that has started, and
   * the loaded public listings held none when they loaded.
   */
  private fun centreOnEarliestGameIfAutomatic() {
    if (!cameraFollowsEarliestSession) return
    _uiState.value.games
        .minByOrNull { it.dateTime }
        ?.let { earliest ->
          _uiState.update { it.copy(camera = MapCamera(earliest.coordinates, CITY_ZOOM)) }
        }
    if (hasReceivedOwnSessions && hasLoadedGames) cameraFollowsEarliestSession = false
  }

  /**
   * The next sessions of the signed-in user's groups: [AuthRepository.authState] gives the user,
   * [GroupRepository.getUserGroups] their groups, and
   * [PlannedSessionRepository.observeNextSessions] the groups' sessions, each step following the
   * changes of the one before. The groups' descriptions are kept in [ownDescriptions] on the way. A
   * failure gives no own sessions and never ends the Map's public listings; a failed session read
   * is tried again when the user's group ids change (for example, the group the user was removed
   * from leaving the list).
   */
  @OptIn(ExperimentalCoroutinesApi::class)
  private fun observeOwnSessions(): Flow<List<PlannedSession>> =
      authRepository.authState
          .map { it?.uid }
          .distinctUntilChanged()
          .flatMapLatest { uid ->
            if (uid == null) flowOf(emptyList())
            else
                groupRepository
                    .getUserGroups(uid)
                    .onEach { groups ->
                      // A description edited while the Map is open shows at once, even though
                      // the group ids, and so the sessions, do not change.
                      ownDescriptions = groups.associate { it.id to it.description }
                      _uiState.update { it.withAllGames() }
                    }
                    .map { groups -> groups.map { it.id } }
                    .distinctUntilChanged()
                    .flatMapLatest { ids ->
                      plannedSessionRepository.observeNextSessions(ids).catch { emit(emptyList()) }
                    }
                    .catch { emit(emptyList()) }
          }
          .catch { emit(emptyList()) }

  /**
   * Runs [block] for [operation]. A revoked permission is shown as a permission denial, a
   * [DeviceLocationException] as the retryable error matching its [DeviceLocationError], and any
   * other failure as a retryable error with [errorMessage].
   */
  private fun launchOperation(
      operation: MapOperation,
      errorMessage: MapMessage,
      block: suspend () -> Unit,
  ): Job = viewModelScope.launch {
    try {
      block()
    } catch (cancellation: CancellationException) {
      // A cancelled Firebase task can throw while this coroutine is still active.
      if (currentCoroutineContext().isActive) finishOperation(operation)
      throw cancellation
    } catch (revoked: SecurityException) {
      finishOperation(
          operation,
          MapStatus(operation, MapStatusType.PERMISSION_DENIED, MapMessage.PERMISSION_DENIED),
      )
    } catch (failure: Exception) {
      // The failure's type, never its text, picks the message: only the device location says
      // which case happened, so every other failure (Firestore, Geocoder) gets the fixed message.
      val message =
          when ((failure as? DeviceLocationException)?.error) {
            DeviceLocationError.PROVIDERS_DISABLED -> MapMessage.LOCATION_PROVIDERS_DISABLED
            DeviceLocationError.NO_FIX -> MapMessage.LOCATION_UNAVAILABLE
            null -> errorMessage
          }
      finishOperation(
          operation,
          MapStatus(operation, MapStatusType.ERROR, message, canRetry = true),
      )
    }
  }

  private fun cancelLocationRequests() {
    citySearchJob?.cancel()
    deviceLocationJob?.cancel()
    gamesJob?.cancel()
    finishOperation(MapOperation.CITY_SEARCH)
    finishOperation(MapOperation.DEVICE_LOCATION)
    finishOperation(MapOperation.GAMES)
  }

  private fun beginOperation(operation: MapOperation) {
    _uiState.update {
      it.copy(
          loadingOperations = it.loadingOperations + operation,
          status = it.status?.takeUnless { status -> status.operation == operation },
      )
    }
  }

  /**
   * Hands loading over from [finished] to [next] in one state update, so the screen never sees a
   * state with neither operation loading (a spinner flicker).
   */
  private fun replaceOperation(finished: MapOperation, next: MapOperation) {
    _uiState.update { state ->
      state.copy(
          loadingOperations = state.loadingOperations - finished + next,
          status = state.status?.takeUnless { it.operation == finished || it.operation == next },
      )
    }
  }

  private fun finishOperation(operation: MapOperation, status: MapStatus? = null) {
    _uiState.update { state ->
      state
          .finishLoading(operation)
          .copy(status = status ?: state.status?.takeUnless { it.operation == operation })
    }
  }

  private fun MapUiState.finishLoading(operation: MapOperation) =
      copy(loadingOperations = loadingOperations - operation)

  /** These games, with the game [id] showing no seat left. */
  private fun List<MapGameUiModel>.withoutSeatsFor(id: String) = map {
    if (it.id == id) it.copy(availableSeats = 0) else it
  }

  /**
   * Shows the user's own group sessions and the loaded public listings. Own sessions come first,
   * once each (a public listing of an own group is shown as the own session, with the listing's
   * distance), are never filtered, and are dropped once started; public listings keep the filters.
   */
  private fun MapUiState.withAllGames(): MapUiState {
    val distances = allGames.associate { it.id to it.distanceKm }
    val start = now()
    val own =
        ownSessions.filter { it.dateTime.isAfter(start) }.map { it.toUi(distances[it.groupId]) }
    val ownIds = own.map { it.id }.toSet()
    val public = allGames.filter { it.id !in ownIds }
    return withVisibleGames(own, public).withEmptyStatus(public, hasLoadedGames)
  }

  private fun MapUiState.withVisibleGames(
      own: List<MapGameUiModel>,
      source: List<MapGameUiModel>,
  ): MapUiState {
    val visibleGames =
        own +
            source.filter { game ->
              !filters.onlyGamesWithAvailableSeats || game.availableSeats > 0
            }
    val selectedId = selectedGameId?.takeIf { id -> visibleGames.any { it.id == id } }
    // The details popup shows the selected game: it closes when that game is no longer shown.
    return copy(
        games = visibleGames,
        selectedGameId = selectedId,
        isDetailsOpen = isDetailsOpen && selectedId != null,
    )
  }

  private fun MapUiState.withEmptyStatus(
      loadedGames: List<MapGameUiModel>,
      hasLoaded: Boolean,
  ): MapUiState {
    // Never replace an error or permission message with an empty-state message, and say nothing
    // while a games load runs: its result decides.
    if (
        !hasLoaded ||
            MapOperation.GAMES in loadingOperations ||
            (status != null && status.type != MapStatusType.EMPTY)
    )
        return this
    val emptyMessage =
        when {
          loadedGames.isEmpty() -> MapMessage.NO_GAMES
          games.none { !it.isOwnGroup } -> MapMessage.NO_GAMES_MATCH_FILTERS
          else -> null
        }
    return copy(
        status = emptyMessage?.let { MapStatus(MapOperation.GAMES, MapStatusType.EMPTY, it) }
    )
  }

  private fun MapGame.toUi() =
      MapGameUiModel(
          id = id,
          coordinates = MapCoordinates(latitude, longitude),
          title = title,
          gameMasterName = gameMasterName,
          dateTime = dateTime,
          availableSeats = availableSeats,
          distanceKm = distanceKm,
          description = description,
          placeName = placeName,
      )

  private fun PlannedSession.toUi(distanceKm: Double?) =
      MapGameUiModel(
          id = groupId,
          coordinates = MapCoordinates(latitude, longitude),
          title = groupName,
          gameMasterName = gameMasterName,
          dateTime = dateTime,
          availableSeats = freeSeats,
          distanceKm = distanceKm,
          isOwnGroup = true,
          // The session does not copy the description: members read it from their group.
          description = ownDescriptions[groupId].orEmpty(),
          placeName = placeName,
      )

  private fun MapLocation.toUi() = MapCoordinates(latitude, longitude, label)

  private fun MapCoordinates.toModel() = MapLocation(latitude, longitude, label)

  internal companion object {
    /**
     * Builds a [MapViewModel] on the app's map repositories, with the user's groups from
     * [groupRepository], the signed-in user from [authRepository], the groups' sessions from
     * [plannedSessionRepository] and the connection from [connectivityRepository].
     */
    fun factory(
        groupRepository: GroupRepository,
        authRepository: AuthRepository,
        plannedSessionRepository: PlannedSessionRepository,
        connectivityRepository: ConnectivityRepository,
    ): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        val application = checkNotNull(this[APPLICATION_KEY])
        MapViewModel(
            MapRepositoryProvider.mapRepository,
            MapRepositoryProvider.locationRepository(application),
            plannedSessionRepository,
            groupRepository,
            authRepository,
            connectivityRepository,
        )
      }
    }

    const val CITY_ZOOM = 12f
    const val USER_LOCATION_ZOOM = 15f
    const val GAME_ZOOM = 16f
  }
}
