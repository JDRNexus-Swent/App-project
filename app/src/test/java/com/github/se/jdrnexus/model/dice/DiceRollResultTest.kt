// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.dice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiceRollResultTest {

  @Test
  fun singleDieIsFeaturedAndDecidesTheRoll() {
    val result = DiceRollResult(DiceType.D20, rawValue = 20, modifier = 0, totalValue = 20)

    assertEquals(listOf(20), result.dieValues)
    assertEquals(20, result.featuredDieValue)
    assertTrue(result.isDecidedByOneDie)
  }

  @Test
  fun severalDiceFeatureTheFirstAndNoneDecidesTheRoll() {
    val result =
        DiceRollResult(
            DiceType.D6,
            rawValue = 9,
            modifier = 0,
            totalValue = 9,
            dieValues = listOf(6, 3),
        )

    assertEquals(6, result.featuredDieValue)
    assertFalse(result.isDecidedByOneDie)
  }

  @Test
  fun advantageAndDisadvantageFeatureTheKeptDie() {
    val advantage = DiceRollResult(DiceType.D20, 15, 0, 15, listOf(7, 15), RollMode.ADVANTAGE)
    val disadvantage = DiceRollResult(DiceType.D20, 7, 0, 7, listOf(15, 7), RollMode.DISADVANTAGE)

    assertEquals(15, advantage.featuredDieValue)
    assertEquals(7, disadvantage.featuredDieValue)
    assertTrue(advantage.isDecidedByOneDie)
    assertTrue(disadvantage.isDecidedByOneDie)
  }

  @Test
  fun diceCountIsEveryDieInNormalModeAndOneWithAdvantage() {
    val threeDice = DiceRollResult(DiceType.D6, 9, 0, 9, listOf(2, 3, 4))
    val disadvantage = DiceRollResult(DiceType.D20, 7, 0, 7, listOf(7, 15), RollMode.DISADVANTAGE)

    assertEquals(3, threeDice.diceCount)
    assertEquals(1, disadvantage.diceCount)
  }

  @Test
  fun diceNotationNamesOneDieAloneAndCountsSeveral() {
    assertEquals("D20", diceNotation(1, DiceType.D20))
    assertEquals("7D20", diceNotation(7, DiceType.D20))
    assertEquals("10D12", diceNotation(10, DiceType.D12))
  }
}
