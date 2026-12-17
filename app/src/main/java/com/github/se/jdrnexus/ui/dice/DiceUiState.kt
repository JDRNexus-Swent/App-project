// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.dice

import com.github.se.jdrnexus.model.dice.DiceRollResult
import com.github.se.jdrnexus.model.dice.DiceType
import com.github.se.jdrnexus.model.dice.RollMode

/**
 * Represents the current state of the Dice UI. The UI layer should observe this state to update its
 * visual components accordingly.
 *
 * @property selectedDice The currently selected dice type. Defaults to D20.
 * @property modifier The current modifier to be applied on the next roll.
 * @property currentResult The result of the last roll, or null if no roll has been made yet.
 * @property isRolling A boolean indicating if a roll animation/calculation is currently in
 *   progress. The UI should disable the "Roll" button when this is true.
 * @property syncError Why the last group roll could not be synced. Null if there are no errors.
 * @property diceCount How many dice of [selectedDice] the next roll throws; always 1 with advantage
 *   or disadvantage.
 * @property rollMode Whether the next roll keeps every die, or the higher or lower of two.
 */
data class DiceUiState(
    val selectedDice: DiceType = DiceType.D20,
    val modifier: Int = 0,
    val currentResult: DiceRollResult? = null,
    val isRolling: Boolean = false,
    val syncError: DiceSyncError? = null,
    val diceCount: Int = 1,
    val rollMode: RollMode = RollMode.NORMAL,
)
