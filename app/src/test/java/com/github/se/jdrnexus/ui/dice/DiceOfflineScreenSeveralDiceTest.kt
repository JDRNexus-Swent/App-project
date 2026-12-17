// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.dice

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.dice.DiceLogic
import com.github.se.jdrnexus.model.dice.RollMode
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.FakeConnectivityRepository
import com.github.se.jdrnexus.utils.FakeDiceRepository
import com.github.se.jdrnexus.utils.ScriptedRandom
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Rolling several dice, and rolling with advantage or disadvantage, on [DiceOfflineScreen] around
 * the real ViewModel. The dice give scripted faces, so every value shown is known.
 */
@RunWith(AndroidJUnit4::class)
class DiceOfflineScreenSeveralDiceTest {
  @get:Rule val composeTestRule = createComposeRule()

  private fun setScreen(vararg faces: Int): DiceViewModel {
    val vm =
        DiceViewModel(
            DiceLogic(ScriptedRandom(*faces)),
            FakeDiceRepository(),
            FakeConnectivityRepository(),
        )
    composeTestRule.setContent {
      SampleAppTheme { DiceOfflineScreen(diceViewModel = vm, dieView = FlatDieView) }
    }
    return vm
  }

  private fun node(tag: String) = composeTestRule.onNodeWithTag(tag, useUnmergedTree = true)

  private fun click(tag: String) {
    node(tag).performScrollTo().performClick()
  }

  /** The text of the roll button, which merges its label into itself. */
  private fun rollButton(): SemanticsNodeInteraction =
      composeTestRule.onNodeWithTag(C.Tag.dice_offline_roll)

  /**
   * Taps Roll on a stopped clock, so the test sees the roll frame by frame. Scrolling to the button
   * is animated, so it runs before the clock stops.
   */
  private fun startRoll() {
    node(C.Tag.dice_offline_roll).performScrollTo()
    composeTestRule.mainClock.autoAdvance = false
    node(C.Tag.dice_offline_roll).performClick()
    composeTestRule.mainClock.advanceTimeByFrame()
  }

  /** Taps Roll and lets the die tumble and land, on a clock driven by hand. */
  private fun rollAndLand() {
    startRoll()
    composeTestRule.mainClock.advanceTimeBy(ROLL_ANIMATION_END_MILLIS)
  }

  @Test
  fun countAndModifierSetTheRangeAndTheRollButtonLabel() {
    val vm = setScreen()
    rollButton().assertTextEquals("ROLL 1D20")

    click(C.Tag.diceOfflineSelect("D6"))
    click(C.Tag.dice_offline_count_increase)
    repeat(3) { click(C.Tag.dice_offline_modifier_increase) }

    node(C.Tag.dice_offline_count_value).assertTextEquals("2")
    node(C.Tag.dice_offline_range).assertTextEquals("Range: 5 – 15")
    rollButton().assertTextEquals("ROLL 2D6+3")
    assertEquals(2, vm.uiState.value.diceCount)
  }

  @Test
  fun countButtonsStopAtOneAndTen() {
    val vm = setScreen()
    node(C.Tag.dice_offline_count_decrease).assertIsNotEnabled()

    repeat(9) { click(C.Tag.dice_offline_count_increase) }

    node(C.Tag.dice_offline_count_value).assertTextEquals("10")
    node(C.Tag.dice_offline_count_increase).assertIsNotEnabled()
    node(C.Tag.dice_offline_count_decrease).assertIsEnabled()
    node(C.Tag.dice_offline_range).assertTextEquals("Range: 10 – 200")
    assertEquals(10, vm.uiState.value.diceCount)
  }

  @Test
  fun severalDiceShowEachValueAndTheTotalOnlyOnceLanded() {
    setScreen(4, 6, 1)
    click(C.Tag.diceOfflineSelect("D6"))
    repeat(2) { click(C.Tag.dice_offline_count_increase) }
    repeat(3) { click(C.Tag.dice_offline_modifier_increase) }

    startRoll()
    node(C.Tag.dice_offline_die_values).assertDoesNotExist()
    node(C.Tag.dice_offline_result_detail).assertTextEquals("Rolling your 3D6…")
    composeTestRule.mainClock.advanceTimeBy(ROLL_ANIMATION_END_MILLIS)

    node(C.Tag.dice_offline_die_values).assertTextEquals("Dice: 4, 6, 1")
    node(C.Tag.dice_offline_result_detail).assertTextEquals("Total: 11 + 3 = 14")
    // The big die shows the first die.
    node(C.Tag.dice_offline_result).assertTextEquals("4")
  }

  @Test
  fun oneDieShowsNoListOfDice() {
    setScreen(12)

    rollAndLand()

    node(C.Tag.dice_offline_result_detail).assertTextEquals("Total: 12")
    node(C.Tag.dice_offline_die_values).assertDoesNotExist()
  }

  @Test
  fun advantageLocksTheCountToOneAndKeepsTheHigherOfTwoDice() {
    val vm = setScreen(7, 15)
    click(C.Tag.dice_offline_count_increase)

    click(C.Tag.diceOfflineMode(RollMode.ADVANTAGE.name))

    node(C.Tag.diceOfflineMode(RollMode.ADVANTAGE.name)).assertIsSelected()
    node(C.Tag.dice_offline_count_value).assertTextEquals("1")
    node(C.Tag.dice_offline_count_increase).assertIsNotEnabled()
    node(C.Tag.dice_offline_count_decrease).assertIsNotEnabled()
    node(C.Tag.dice_offline_range).assertTextEquals("Range: 1 – 20")
    rollButton().assertTextEquals("ROLL 1D20 ADV.")

    rollAndLand()

    node(C.Tag.dice_offline_die_values).assertTextEquals("Advantage: 7 and 15, keeps 15")
    node(C.Tag.dice_offline_result_detail).assertTextEquals("Total: 15")
    node(C.Tag.dice_offline_result).assertTextEquals("15")
    assertEquals(listOf(7, 15), vm.uiState.value.currentResult!!.dieValues)
  }

  @Test
  fun disadvantageWorksOnAnyDieAndKeepsTheLowerOfTwoDice() {
    setScreen(3, 2)
    click(C.Tag.diceOfflineSelect("D4"))
    click(C.Tag.dice_offline_modifier_increase)
    click(C.Tag.diceOfflineMode(RollMode.DISADVANTAGE.name))
    rollButton().assertTextEquals("ROLL 1D4+1 DIS.")

    rollAndLand()

    node(C.Tag.dice_offline_die_values).assertTextEquals("Disadvantage: 3 and 2, keeps 2")
    node(C.Tag.dice_offline_result_detail).assertTextEquals("Total: 2 + 1 = 3")
    node(C.Tag.dice_offline_result).assertTextEquals("2")
  }

  @Test
  fun backToNormalTheCountCanBeRaisedAgain() {
    val vm = setScreen()
    click(C.Tag.diceOfflineMode(RollMode.ADVANTAGE.name))

    click(C.Tag.diceOfflineMode(RollMode.NORMAL.name))
    click(C.Tag.dice_offline_count_increase)

    node(C.Tag.dice_offline_count_value).assertTextEquals("2")
    assertEquals(RollMode.NORMAL, vm.uiState.value.rollMode)
  }

  @Test
  fun countAndModeAreDisabledWhileRolling() {
    setScreen(5, 9)
    click(C.Tag.dice_offline_count_increase)

    startRoll()

    node(C.Tag.dice_offline_count_increase).assertIsNotEnabled()
    node(C.Tag.dice_offline_count_decrease).assertIsNotEnabled()
    RollMode.entries.forEach { node(C.Tag.diceOfflineMode(it.name)).assertIsNotEnabled() }
    rollButton().assertTextEquals("ROLLING…")

    composeTestRule.mainClock.advanceTimeBy(ROLL_ANIMATION_END_MILLIS)
    node(C.Tag.dice_offline_count_increase).assertIsEnabled()
    RollMode.entries.forEach { node(C.Tag.diceOfflineMode(it.name)).assertIsEnabled() }
  }

  private companion object {
    /** Just after the screen's roll animation, whatever its duration. */
    const val ROLL_ANIMATION_END_MILLIS = ROLL_ANIMATION_MILLIS + 100L
  }
}
