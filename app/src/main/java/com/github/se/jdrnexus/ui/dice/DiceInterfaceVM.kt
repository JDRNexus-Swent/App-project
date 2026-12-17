// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.dice

import com.github.se.jdrnexus.model.dice.DiceType
import com.github.se.jdrnexus.model.dice.RollMode

/**
 * The ViewModel contract defining the interactions the UI can perform. The implementation will
 * handle whether the roll is saved online (if a groupId exists) or kept locally (offline mode).
 */
interface DiceInterfaceVM {

  /**
   * Updates the currently selected dice type.
   *
   * @param diceType The new dice type selected by the user.
   */
  fun selectDice(diceType: DiceType)

  /**
   * Updates the modifier to be applied to future rolls between 20 and -20.
   *
   * @param modifier The new modifier value (can be positive, negative, or zero).
   */
  fun setModifier(modifier: Int)

  /**
   * Updates the current modifier to be applied to future rolls.
   *
   * @param modifier The increase (can be positive or negative).
   */
  fun increaseModifier(modifier: Int)

  /**
   * Adds [delta] dice (negative to remove some) to the next roll, within 1 to 10. Ignored with
   * advantage or disadvantage, which always roll one die.
   *
   * @param delta How many dice to add (can be positive or negative).
   */
  fun increaseDiceCount(delta: Int)

  /**
   * Chooses how the next roll uses its dice. Advantage and disadvantage bring the dice count back
   * to 1.
   *
   * @param rollMode The new roll mode.
   */
  fun selectRollMode(rollMode: RollMode)

  /** Initiates a dice roll. */
  fun rollDice()

  /**
   * Notifies the ViewModel that the UI has finished displaying the roll animation. This will reset
   * the isRolling state to false, allowing new rolls.
   */
  fun onRollAnimationFinished()

  /**
   * Clears the current error message. The UI must call this function after displaying the error to
   * the user (e.g., after dismissing a Snackbar/Toast) to prevent the error from showing again on
   * recomposition.
   */
  fun dismissError()
}
