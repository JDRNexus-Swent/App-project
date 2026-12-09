// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.github.se.jdrnexus.model.connectivity.ConnectivityRepository
import com.github.se.jdrnexus.model.connectivity.OfflineException
import com.github.se.jdrnexus.model.connectivity.failWhenOffline
import com.github.se.jdrnexus.model.map.MapGame
import com.github.se.jdrnexus.model.map.MapLocationRepository
import com.github.se.jdrnexus.model.map.MapRepository
import com.github.se.jdrnexus.model.map.MapRepositoryProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** One open adventure shown in Home's Near you section. */
data class NearYouAdventure(
    val id: String,
    val title: String,
    val gameMasterName: String,
    val distanceKm: Double,
)

/** Why Near you could not show its adventures. */
enum class NearYouError {
  /** The device location could not be read. */
  LOCATION_FAILED,
  /** The adventures could not be read from the server. */
  LOAD_FAILED,
}

/** What Home's Near you section shows. */
sealed interface NearYouState {
  /** Nothing is known yet; shown before the first permission check ends. */
  data object Loading : NearYouState

  /** The location permission is not granted. */
  data object LocationOff : NearYouState

  /** The adventures need a connection and the device has none. */
  data object Offline : NearYouState

  /** The load failed for [error]. */
  data class Error(val error: NearYouError) : NearYouState

  /** The open adventures near the user; an empty list means none is within the radius. */
  data class Loaded(val adventures: List<NearYouAdventure>) : NearYouState
}

/**
 * Holds what Home's Near you section shows: up to [MAX_ADVENTURES] open adventures within
 * [RADIUS_KM] of the device, closest first.
 *
 * An adventure is open when its listing still has at least one free seat; full sessions are hidden.
 * The user's own groups' listings are shown like any other. The screen reports whether the location
 * permission is granted each time Home resumes through [onLocationPermissionChecked]: granted
 * starts a load (a list already shown stays visible until it ends), not granted shows
 * [NearYouState.LocationOff]. The connection is watched: losing it shows [NearYouState.Offline],
 * and regaining it reloads when the permission is granted.
 */
class NearYouViewModel(
    private val mapRepository: MapRepository,
    private val locationRepository: MapLocationRepository,
    private val connectivityRepository: ConnectivityRepository,
) : ViewModel() {
  private val _uiState = MutableStateFlow<NearYouState>(NearYouState.Loading)

  /** What the section shows; [NearYouState.Loading] until the first permission check ends. */
  val uiState: StateFlow<NearYouState> = _uiState

  /** The last permission check, or null before the first one. */
  private var permissionGranted: Boolean? = null
  private var loadJob: Job? = null

  init {
    viewModelScope.launch {
      connectivityRepository.isOnline.collect { online ->
        if (online && permissionGranted == true && _uiState.value == NearYouState.Offline) load()
      }
    }
  }

  /**
   * Records whether the location permission (fine or coarse) is [granted]. Granted loads the
   * adventures, replacing any load still running; not granted cancels it and shows
   * [NearYouState.LocationOff].
   */
  fun onLocationPermissionChecked(granted: Boolean) {
    permissionGranted = granted
    if (granted) {
      load()
    } else {
      loadJob?.cancel()
      _uiState.value = NearYouState.LocationOff
    }
  }

  /** Loads again after an error; ignored in every other state, so a double tap loads once. */
  fun retry() {
    if (_uiState.value is NearYouState.Error) load()
  }

  private fun load() {
    loadJob?.cancel()
    // A shown list stays while it refreshes; every other state gives way to the placeholder.
    if (_uiState.value !is NearYouState.Loaded) _uiState.value = NearYouState.Loading
    loadJob = viewModelScope.launch {
      val result = fetch()
      ensureActive()
      _uiState.value = result
    }
  }

  /** The state a load ends in. Offline, no request starts (see [failWhenOffline]). */
  private suspend fun fetch(): NearYouState =
      try {
        connectivityRepository.isOnline.failWhenOffline { fetchWhileOnline() }
      } catch (e: OfflineException) {
        NearYouState.Offline
      }

  // Two separate try blocks: a SecurityException means "permission revoked" only when the device
  // location raised it, not when the Firestore read did.
  private suspend fun fetchWhileOnline(): NearYouState {
    val location =
        try {
          locationRepository.getDeviceLocation()
        } catch (e: CancellationException) {
          throw e
        } catch (e: SecurityException) {
          return NearYouState.LocationOff
        } catch (e: Exception) {
          return NearYouState.Error(NearYouError.LOCATION_FAILED)
        }
    return try {
      NearYouState.Loaded(mapRepository.loadGamesNear(location).toAdventures())
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      NearYouState.Error(NearYouError.LOAD_FAILED)
    }
  }

  /**
   * The open listings within [RADIUS_KM], closest first, at most [MAX_ADVENTURES]. A listing
   * without a distance, or with no free seat, is dropped. The repository returns a larger radius
   * and promises no order, so the filter and the sort happen here.
   */
  private fun List<MapGame>.toAdventures(): List<NearYouAdventure> = mapNotNull { game ->
    val distanceKm = game.distanceKm
    if (distanceKm == null || distanceKm > RADIUS_KM || game.availableSeats <= 0) null
    else NearYouAdventure(game.id, game.title, game.gameMasterName, distanceKm)
  }
      .sortedBy { it.distanceKm }
      .take(MAX_ADVENTURES)

  internal companion object {
    /** Farthest distance, in km, at which an adventure still counts as near. */
    const val RADIUS_KM = 10.0

    /** Most adventures Near you shows. */
    const val MAX_ADVENTURES = 3

    /** Builds a [NearYouViewModel] on the app's map repositories and [connectivityRepository]. */
    fun factory(connectivityRepository: ConnectivityRepository): ViewModelProvider.Factory =
        viewModelFactory {
          initializer {
            val application = checkNotNull(this[APPLICATION_KEY])
            NearYouViewModel(
                MapRepositoryProvider.mapRepository,
                MapRepositoryProvider.locationRepository(application),
                connectivityRepository,
            )
          }
        }
  }
}
