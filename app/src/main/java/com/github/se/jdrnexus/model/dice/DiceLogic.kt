// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.dice

import kotlin.random.Random

/** Fewest dice of one type a roll can throw. */
const val MIN_DICE_COUNT = 1

/** Most dice of one type a roll can throw. */
const val MAX_DICE_COUNT = 10

/**
 * Handles the mathematical generation of dice rolls.
 *
 * @param random Source of the faces; the default one in the app, a scripted one in tests.
 */
class DiceLogic(private val random: Random = Random.Default) {

  /**
   * Rolls [diceCount] dice of [diceType] and adds [modifier] to their sum. With
   * [RollMode.ADVANTAGE] or [RollMode.DISADVANTAGE] it rolls two dice instead and keeps the higher
   * or the lower one; [diceCount] must then be 1.
   */
  fun roll(
      diceType: DiceType,
      modifier: Int,
      diceCount: Int = MIN_DICE_COUNT,
      rollMode: RollMode = RollMode.NORMAL,
  ): DiceRollResult {
    require(diceCount in MIN_DICE_COUNT..MAX_DICE_COUNT) { "Cannot roll $diceCount dice." }
    require(rollMode == RollMode.NORMAL || diceCount == 1) {
      "Advantage and disadvantage roll a single die."
    }
    val dieValues = List(if (rollMode == RollMode.NORMAL) diceCount else 2) { rollOneDie(diceType) }
    val rawValue =
        when (rollMode) {
          RollMode.NORMAL -> dieValues.sum()
          RollMode.ADVANTAGE -> dieValues.max()
          RollMode.DISADVANTAGE -> dieValues.min()
        }

    return DiceRollResult(
        diceType = diceType,
        rawValue = rawValue,
        modifier = modifier,
        totalValue = rawValue + modifier,
        dieValues = dieValues,
        rollMode = rollMode,
    )
  }

  /** A random face of [diceType], between 1 and its maximum value (inclusive). */
  private fun rollOneDie(diceType: DiceType): Int = random.nextInt(1, diceType.maxValue + 1)
}

/** Lowest and highest totals of [diceCount] dice of this type plus [modifier]. */
fun DiceType.totalRange(diceCount: Int, modifier: Int): IntRange =
    (diceCount + modifier)..(diceCount * maxValue + modifier)
