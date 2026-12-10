// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.dice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.github.se.jdrnexus.model.connectivity.ConnectivityRepository
import com.github.se.jdrnexus.model.connectivity.OfflineException
import com.github.se.jdrnexus.model.connectivity.failWhenOffline
import com.github.se.jdrnexus.model.dice.DiceLogic
import com.github.se.jdrnexus.model.dice.DiceRepository
import com.github.se.jdrnexus.model.dice.DiceSignInRequiredException
import com.github.se.jdrnexus.model.dice.DiceType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Lowest modifier a roll can have; a lower one makes no sense for a single die. */
const val MIN_DICE_MODIFIER = -20

/** Highest modifier a roll can have; a higher one makes no sense for a single die. */
const val MAX_DICE_MODIFIER = 20

/** Brings [modifier] within [MIN_DICE_MODIFIER]..[MAX_DICE_MODIFIER]. */
fun limitDiceModifier(modifier: Int): Int = modifier.coerceIn(MIN_DICE_MODIFIER, MAX_DICE_MODIFIER)

/**
 * Factory responsible for instantiating the DiceViewModel with its required dependencies. This
 * class tells the Android framework exactly how to construct the ViewModel.
 */
class DiceViewModelFactory(
    private val diceLogic: DiceLogic,
    private val diceRepository: DiceRepository?,
    private val groupId: String? = null,
    private val connectivityRepository: ConnectivityRepository? = null,
    private val initialModifier: Int = 0,
) : ViewModelProvider.Factory {

  @Suppress("UNCHECKED_CAST")
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    // Verify that the requested ViewModel class matches our DiceViewModel
    if (modelClass.isAssignableFrom(DiceViewModel::class.java)) {
      // Construct and return the ViewModel with the provided parameters
      return DiceViewModel(
          diceLogic,
          diceRepository,
          groupId,
          connectivityRepository,
          initialModifier,
      )
          as T
    }
    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
  }
}

/**
 * ViewModel managing the state and logic of the Dice Screen.
 *
 * @property diceLogic The logic component responsible for math generation.
 * @property diceRepository Where the rolls of the group [groupId] are saved; may be null when
 *   [groupId] is null.
 * @property groupId The ID of the current campaign group. If null, the app operates in
 *   offline/local mode and skips database synchronization.
 * @property connectivityRepository Tells whether the device is online, for group rolls: saving one
 *   needs the server, so offline, or when the connection drops while it is saved, the save stops
 *   with an error instead of waiting forever. May be null when [groupId] is null.
 * @param initialModifier The modifier the dice start with, for example a stat of the player's
 *   character; brought within [MIN_DICE_MODIFIER]..[MAX_DICE_MODIFIER].
 */
class DiceViewModel(
    private val diceLogic: DiceLogic,
    private val diceRepository: DiceRepository?,
    private val groupId: String? = null,
    private val connectivityRepository: ConnectivityRepository? = null,
    initialModifier: Int = 0,
) : ViewModel(), DiceInterfaceVM {

  // Internal mutable state
  private val _uiState =
      MutableStateFlow(DiceUiState(modifier = limitDiceModifier(initialModifier)))
  // Public immutable state exposed to the UI
  val uiState: StateFlow<DiceUiState> = _uiState.asStateFlow()

  override fun selectDice(diceType: DiceType) {
    _uiState.update { currentState -> currentState.copy(selectedDice = diceType) }
  }

  override fun setModifier(modifier: Int) {
    _uiState.update { currentState -> currentState.copy(modifier = limitDiceModifier(modifier)) }
  }

  override fun increaseModifier(modifier: Int) {
    _uiState.update { currentState ->
      currentState.copy(modifier = limitDiceModifier(currentState.modifier + modifier))
    }
  }

  override fun rollDice() {
    val currentState = _uiState.value

    // Prevent starting a new roll if one is already in progress
    if (currentState.isRolling) return

    val repository = groupId?.let {
      checkNotNull(diceRepository) { "A dice repository is required for group rolls." }
    }
    val result = diceLogic.roll(currentState.selectedDice, currentState.modifier)

    _uiState.update {
      it.copy(
          isRolling = true,
          currentResult = result,
      )
    }

    if (groupId != null && repository != null) {
      // Launch a coroutine in the ViewModel's scope so it doesn't block the main thread
      viewModelScope.launch {
        val save = suspend { repository.saveRollResult(groupId, result) }
        val saveResult =
            try {
              connectivityRepository?.isOnline?.failWhenOffline(save) ?: save()
            } catch (offline: OfflineException) {
              Result.failure(offline)
            }

        // If saving fails (e.g., permission error or weird edge case), notify the UI
        if (saveResult.isFailure) {
          _uiState.update {
            it.copy(
                errorMessage =
                    when (saveResult.exceptionOrNull()) {
                      is OfflineException -> DiceSyncError.OFFLINE
                      is DiceSignInRequiredException -> DiceSyncError.SIGNED_OUT
                      else -> DiceSyncError.SYNC_FAILED
                    }
            )
          }
        }
      }
    }
  }

  override fun onRollAnimationFinished() {
    _uiState.update { it.copy(isRolling = false) }
  }

  override fun dismissError() {
    _uiState.update { currentState -> currentState.copy(errorMessage = null) }
  }
}
