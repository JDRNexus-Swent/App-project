// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.dice

import com.github.se.jdrnexus.model.dice.DiceRollResult
import com.github.se.jdrnexus.model.dice.DiceType

/**
 * Represents the current state of the Dice UI. The UI layer should observe this state to update its
 * visual components accordingly.
 *
 * @property selectedDice The currently selected dice type. Defaults to D20.
 * @property modifier The current modifier to be applied on the next roll.
 * @property currentResult The result of the last roll, or null if no roll has been made yet.
 * @property isRolling A boolean indicating if a roll animation/calculation is currently in
 *   progress. The UI should disable the "Roll" button when this is true.
 * @property errorMessage A group-roll sync error (e.g., if saving to the repository fails). Null if
 *   there are no errors.
 */
data class DiceUiState(
    val selectedDice: DiceType = DiceType.D20,
    val modifier: Int = 0,
    val currentResult: DiceRollResult? = null,
    val isRolling: Boolean = false,
    val errorMessage: DiceSyncError? = null,
)
