// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.sessions

import androidx.lifecycle.ViewModel
import com.github.se.jdrnexus.model.connectivity.ConnectivityRepository
import com.github.se.jdrnexus.model.map.MapLocationRepository
import com.github.se.jdrnexus.model.session.PlannedSessionRepository
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Plans, edits and cancels the next session of the group [groupId]. */
class PlanSessionViewModel(
    private val groupId: String,
    private val plannedSessionRepository: PlannedSessionRepository,
    private val locationRepository: MapLocationRepository,
    private val connectivityRepository: ConnectivityRepository,
    private val now: () -> LocalDateTime = LocalDateTime::now,
) : ViewModel(), PlanSessionVM {

  private val _uiState = MutableStateFlow(PlanSessionUiState())
  override val uiState: StateFlow<PlanSessionUiState> = _uiState.asStateFlow()

  override val isOnline: StateFlow<Boolean> = MutableStateFlow(true)

  override fun retryLoad() {}

  override fun onDateChange(date: LocalDate) {}

  override fun onTimeChange(time: LocalTime) {}

  override fun onPlaceNameChange(text: String) {}

  override fun onGameSystemChange(text: String) {}

  override fun onFreeSeatsChange(text: String) {}

  override fun onShowOnMapChange(show: Boolean) {}

  override fun openDialog(dialog: PlanSessionDialog) {}

  override fun closeDialog() {}

  override fun save() {}

  override fun cancelSession() {}
}
