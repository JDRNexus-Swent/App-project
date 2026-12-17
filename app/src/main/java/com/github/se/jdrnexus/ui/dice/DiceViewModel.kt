// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.dice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.jdrnexus.model.connectivity.ConnectivityRepository
import com.github.se.jdrnexus.model.connectivity.OfflineException
import com.github.se.jdrnexus.model.connectivity.failWhenOffline
import com.github.se.jdrnexus.model.dice.DiceLogic
import com.github.se.jdrnexus.model.dice.DiceRepository
import com.github.se.jdrnexus.model.dice.DiceSignInRequiredException
import com.github.se.jdrnexus.model.dice.DiceType
import com.github.se.jdrnexus.model.dice.MAX_DICE_COUNT
import com.github.se.jdrnexus.model.dice.MIN_DICE_COUNT
import com.github.se.jdrnexus.model.dice.RollMode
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

/** Brings [diceCount] within [MIN_DICE_COUNT]..[MAX_DICE_COUNT]. */
fun limitDiceCount(diceCount: Int): Int = diceCount.coerceIn(MIN_DICE_COUNT, MAX_DICE_COUNT)

/**
 * ViewModel managing the state and logic of the Dice Screen.
 *
 * @property diceLogic The logic component responsible for math generation.
 * @property diceRepository Where the rolls of the group [groupId] are saved; never called when
 *   [groupId] is null.
 * @property connectivityRepository Tells whether the device is online, for group rolls: saving one
 *   needs the server, so offline, or when the connection drops while it is saved, the save stops
 *   with an error instead of waiting forever.
 * @property groupId The ID of the current campaign group. If null, the app operates in
 *   offline/local mode and skips database synchronization.
 * @param initialModifier The modifier the dice start with, for example a stat of the player's
 *   character; brought within [MIN_DICE_MODIFIER]..[MAX_DICE_MODIFIER].
 */
class DiceViewModel(
    private val diceLogic: DiceLogic,
    private val diceRepository: DiceRepository,
    private val connectivityRepository: ConnectivityRepository,
    private val groupId: String? = null,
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

  override fun increaseDiceCount(delta: Int) {
    _uiState.update { currentState ->
      if (currentState.rollMode != RollMode.NORMAL) currentState
      else currentState.copy(diceCount = limitDiceCount(currentState.diceCount + delta))
    }
  }

  override fun selectRollMode(rollMode: RollMode) {
    _uiState.update { currentState ->
      currentState.copy(
          rollMode = rollMode,
          diceCount = if (rollMode == RollMode.NORMAL) currentState.diceCount else MIN_DICE_COUNT,
      )
    }
  }

  override fun rollDice() {
    val currentState = _uiState.value

    // Prevent starting a new roll if one is already in progress
    if (currentState.isRolling) return

    val result =
        diceLogic.roll(
            currentState.selectedDice,
            currentState.modifier,
            currentState.diceCount,
            currentState.rollMode,
        )

    _uiState.update {
      it.copy(
          isRolling = true,
          currentResult = result,
      )
    }

    if (groupId != null) {
      // Launch a coroutine in the ViewModel's scope so it doesn't block the main thread
      viewModelScope.launch {
        val save = suspend { diceRepository.saveRollResult(groupId, result) }
        val saveResult =
            try {
              connectivityRepository.isOnline.failWhenOffline(save)
            } catch (offline: OfflineException) {
              Result.failure(offline)
            }

        // If saving fails (e.g., permission error or weird edge case), notify the UI
        if (saveResult.isFailure) {
          _uiState.update {
            it.copy(
                syncError =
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
    _uiState.update { currentState -> currentState.copy(syncError = null) }
  }
}
