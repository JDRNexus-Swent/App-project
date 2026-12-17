// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: AI Agent
package com.github.se.jdrnexus.model.dice

import com.github.se.jdrnexus.utils.ScriptedRandom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DiceLogicTest {

  private val diceLogic = DiceLogic()

  @Test
  fun `roll generates value within bounds and applies modifier`() {
    val diceType = DiceType.D20
    val modifier = 5

    // Since we use Random internally, we can run this multiple times
    // to ensure it stays within bounds.
    repeat(100) {
      val result = diceLogic.roll(diceType, modifier)

      assertEquals("Dice type should be D20", diceType, result.diceType)
      assertEquals("Modifier should be $modifier", modifier, result.modifier)

      assertTrue(
          "Raw value ${result.rawValue} should be >= 1",
          result.rawValue >= 1,
      )
      assertTrue(
          "Raw value ${result.rawValue} should be <= ${diceType.maxValue}",
          result.rawValue <= diceType.maxValue,
      )

      assertEquals(
          "Total value should be rawValue + modifier",
          result.rawValue + modifier,
          result.totalValue,
      )
    }
  }

  @Test
  fun `roll works correctly for all dice types`() {
    for (diceType in DiceType.entries) {
      val result = diceLogic.roll(diceType, 0)
      assertTrue(
          "Raw value ${result.rawValue} should be between 1 and ${diceType.maxValue}",
          result.rawValue in 1..diceType.maxValue,
      )
      assertEquals(
          "With modifier 0, totalValue should equal rawValue",
          result.rawValue,
          result.totalValue,
      )
    }
  }

  @Test
  fun `roll with negative modifier calculates total value correctly`() {
    val result = diceLogic.roll(DiceType.D10, -3)
    assertEquals(-3, result.modifier)
    assertEquals(result.rawValue - 3, result.totalValue)
  }

  @Test
  fun severalDiceSumTheirFacesAndAddTheModifier() {
    val random = ScriptedRandom(3, 5, 2)

    val result = DiceLogic(random).roll(DiceType.D6, modifier = 4, diceCount = 3)

    assertEquals(
        DiceRollResult(
            diceType = DiceType.D6,
            rawValue = 10,
            modifier = 4,
            totalValue = 14,
            dieValues = listOf(3, 5, 2),
            rollMode = RollMode.NORMAL,
        ),
        result,
    )
    assertEquals(List(3) { 1..6 }, random.requestedRanges)
  }

  @Test
  fun tenDiceAllStayWithinTheirFaces() {
    repeat(100) {
      val result = diceLogic.roll(DiceType.D4, modifier = 0, diceCount = 10)

      assertEquals(10, result.dieValues.size)
      assertTrue("${result.dieValues} has a face outside 1..4", result.dieValues.all { it in 1..4 })
      assertEquals(result.dieValues.sum(), result.totalValue)
    }
  }

  @Test
  fun advantageRollsTwoDiceAndKeepsTheHigher() {
    val random = ScriptedRandom(7, 15)

    val result = DiceLogic(random).roll(DiceType.D20, modifier = 2, rollMode = RollMode.ADVANTAGE)

    assertEquals(listOf(7, 15), result.dieValues)
    assertEquals(15, result.rawValue)
    assertEquals(17, result.totalValue)
    assertEquals(RollMode.ADVANTAGE, result.rollMode)
    assertEquals(List(2) { 1..20 }, random.requestedRanges)
  }

  @Test
  fun disadvantageRollsTwoDiceAndKeepsTheLower() {
    val random = ScriptedRandom(3, 1)

    val result =
        DiceLogic(random).roll(DiceType.D4, modifier = -1, rollMode = RollMode.DISADVANTAGE)

    assertEquals(listOf(3, 1), result.dieValues)
    assertEquals(1, result.rawValue)
    assertEquals(0, result.totalValue)
    assertEquals(RollMode.DISADVANTAGE, result.rollMode)
  }

  @Test
  fun rollRejectsADiceCountOutsideOneToTen() {
    assertThrows(IllegalArgumentException::class.java) {
      diceLogic.roll(DiceType.D6, modifier = 0, diceCount = 0)
    }
    assertThrows(IllegalArgumentException::class.java) {
      diceLogic.roll(DiceType.D6, modifier = 0, diceCount = 11)
    }
  }

  @Test
  fun advantageRejectsSeveralDice() {
    assertThrows(IllegalArgumentException::class.java) {
      diceLogic.roll(DiceType.D20, modifier = 0, diceCount = 2, rollMode = RollMode.ADVANTAGE)
    }
  }

  @Test
  fun totalRangeGoesFromAllOnesToAllMaximumsPlusTheModifier() {
    assertEquals(5..15, DiceType.D6.totalRange(diceCount = 2, modifier = 3))
    assertEquals(-1..18, DiceType.D20.totalRange(diceCount = 1, modifier = -2))
    assertEquals(10..100, DiceType.D10.totalRange(diceCount = 10, modifier = 0))
  }
}
