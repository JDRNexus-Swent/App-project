// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.github.se.jdrnexus.model.connectivity.ConnectivityRepository
import com.github.se.jdrnexus.model.map.MapLocationRepository
import com.github.se.jdrnexus.model.map.MapRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** One open adventure shown in Home's Near you section. */
data class NearYouAdventure(
    val id: String,
    val title: String,
    val gameMasterName: String,
    val distanceKm: Double,
)

/** Why Near you could not show its adventures. */
enum class NearYouError {
  LOCATION_FAILED,
  LOAD_FAILED,
}

/** What Home's Near you section shows. */
sealed interface NearYouState {
  data object Loading : NearYouState

  data object LocationOff : NearYouState

  data object Offline : NearYouState

  data class Error(val error: NearYouError) : NearYouState

  data class Loaded(val adventures: List<NearYouAdventure>) : NearYouState
}

/** Stub. */
class NearYouViewModel(
    private val mapRepository: MapRepository,
    private val locationRepository: MapLocationRepository,
    private val connectivityRepository: ConnectivityRepository,
) : ViewModel() {
  private val _uiState = MutableStateFlow<NearYouState>(NearYouState.Loading)
  val uiState: StateFlow<NearYouState> = _uiState

  fun onLocationPermissionChecked(granted: Boolean) = Unit

  fun retry() = Unit

  companion object {
    fun factory(connectivityRepository: ConnectivityRepository): ViewModelProvider.Factory =
        viewModelFactory { initializer { error("stub") } }
  }
}
