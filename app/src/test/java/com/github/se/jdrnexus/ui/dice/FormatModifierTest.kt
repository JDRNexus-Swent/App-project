// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.dice

import com.github.se.jdrnexus.model.dice.DiceType
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatModifierTest {

  @Test
  fun formatModifierAddsExplicitSign() {
    assertEquals("+0", formatModifier(0))
    assertEquals("+4", formatModifier(4))
    assertEquals("-3", formatModifier(-3))
  }

  @Test
  fun rollFormulaShowsTheCountAndANonZeroModifier() {
    assertEquals("1D20", rollFormula(1, DiceType.D20, 0))
    assertEquals("2D6+3", rollFormula(2, DiceType.D6, 3))
    assertEquals("10D8-1", rollFormula(10, DiceType.D8, -1))
  }

  @Test
  fun diceNotationNamesOneDieAloneAndCountsSeveral() {
    assertEquals("D20", diceNotation(1, DiceType.D20))
    assertEquals("2D6", diceNotation(2, DiceType.D6))
  }
}
