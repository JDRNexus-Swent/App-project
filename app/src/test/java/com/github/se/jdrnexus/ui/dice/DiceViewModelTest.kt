// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Gemini
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.dice

import com.github.se.jdrnexus.model.dice.DiceLogic
import com.github.se.jdrnexus.model.dice.DiceRollResult
import com.github.se.jdrnexus.model.dice.DiceSignInRequiredException
import com.github.se.jdrnexus.model.dice.DiceType
import com.github.se.jdrnexus.model.dice.RollMode
import com.github.se.jdrnexus.utils.FakeConnectivityRepository
import com.github.se.jdrnexus.utils.FakeDiceRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Group whose rolls the group dice save. */
private const val GROUP_ID = "group_1"

/** Modifier the dice receive from a stat, as when a player rolls a stat of 3. */
private const val STAT_MODIFIER = 3

/** Face the mocked die lands on. */
private const val ROLLED_VALUE = 12

/** Highest modifier the dice accept, as the issue specifies it (not read from production). */
private const val SPECIFIED_MAX_MODIFIER = 20

/** Lowest modifier the dice accept, as the issue specifies it (not read from production). */
private const val SPECIFIED_MIN_MODIFIER = -20

/** A modifier above the highest one the dice accept. */
private const val ABOVE_MAX_MODIFIER = SPECIFIED_MAX_MODIFIER + 5

/** A modifier below the lowest one the dice accept. */
private const val BELOW_MIN_MODIFIER = SPECIFIED_MIN_MODIFIER - 5

@OptIn(ExperimentalCoroutinesApi::class)
class DiceViewModelTest {

  private lateinit var diceLogic: DiceLogic
  private lateinit var diceRepository: FakeDiceRepository
  private val online = FakeConnectivityRepository()
  private val testDispatcher = StandardTestDispatcher()

  @Before
  fun setup() {
    Dispatchers.setMain(testDispatcher)
    diceLogic = mockk()
    diceRepository = FakeDiceRepository()
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `initial state is correct`() {
    val viewModel = DiceViewModel(diceLogic, diceRepository, online)
    val state = viewModel.uiState.value

    assertEquals(DiceType.D20, state.selectedDice)
    assertEquals(0, state.modifier)
    assertNull(state.currentResult)
    assertFalse(state.isRolling)
    assertNull(state.syncError)
    assertEquals(1, state.diceCount)
    assertEquals(RollMode.NORMAL, state.rollMode)
  }

  @Test
  fun startsWithTheGivenModifier() {
    val viewModel =
        DiceViewModel(diceLogic, diceRepository, online, initialModifier = STAT_MODIFIER)

    assertEquals(STAT_MODIFIER, viewModel.uiState.value.modifier)
  }

  @Test
  fun initialModifierOutOfTheLimitsStartsAtTheNearestLimit() {
    val tooHigh =
        DiceViewModel(diceLogic, diceRepository, online, initialModifier = ABOVE_MAX_MODIFIER)
    val tooLow =
        DiceViewModel(diceLogic, diceRepository, online, initialModifier = BELOW_MIN_MODIFIER)

    assertEquals(SPECIFIED_MAX_MODIFIER, tooHigh.uiState.value.modifier)
    assertEquals(SPECIFIED_MIN_MODIFIER, tooLow.uiState.value.modifier)
  }

  @Test
  fun groupRollWithTheInitialModifierIsSavedForTheGroup() = runTest {
    val viewModel =
        DiceViewModel(diceLogic, diceRepository, online, GROUP_ID, initialModifier = STAT_MODIFIER)
    val result =
        DiceRollResult(DiceType.D20, ROLLED_VALUE, STAT_MODIFIER, ROLLED_VALUE + STAT_MODIFIER)
    every { diceLogic.roll(DiceType.D20, STAT_MODIFIER) } returns result

    viewModel.rollDice()
    advanceUntilIdle()

    assertEquals(listOf(GROUP_ID to result), diceRepository.savedRolls)
  }

  @Test
  fun initialModifierCanStillBeChangedBeforeRolling() {
    val viewModel =
        DiceViewModel(diceLogic, diceRepository, online, initialModifier = STAT_MODIFIER)

    viewModel.increaseModifier(1)

    assertEquals(STAT_MODIFIER + 1, viewModel.uiState.value.modifier)
  }

  @Test
  fun `selectDice updates selected dice type`() {
    val viewModel = DiceViewModel(diceLogic, diceRepository, online)
    viewModel.selectDice(DiceType.D10)
    assertEquals(DiceType.D10, viewModel.uiState.value.selectedDice)
  }

  @Test
  fun `setModifier applies bounds between -20 and 20`() {
    val viewModel = DiceViewModel(diceLogic, diceRepository, online)

    // Normal assignment
    viewModel.setModifier(15)
    assertEquals(15, viewModel.uiState.value.modifier)

    // Exceed upper bound
    viewModel.setModifier(25)
    assertEquals(20, viewModel.uiState.value.modifier)

    // Drop below lower bound
    viewModel.setModifier(-25)
    assertEquals(-20, viewModel.uiState.value.modifier)
  }

  @Test
  fun `increaseModifier applies bounds between -20 and 20`() {
    val viewModel = DiceViewModel(diceLogic, diceRepository, online)

    // Normal addition
    viewModel.increaseModifier(5)
    assertEquals(5, viewModel.uiState.value.modifier)

    // Exceed upper bound
    viewModel.increaseModifier(20)
    assertEquals(20, viewModel.uiState.value.modifier)

    // Drop below lower bound
    viewModel.increaseModifier(-50)
    assertEquals(-20, viewModel.uiState.value.modifier)
  }

  @Test
  fun `rollDice in offline mode generates result without saving`() = runTest {
    val viewModel = DiceViewModel(diceLogic, diceRepository, online) // No groupId
    val result = DiceRollResult(DiceType.D20, 15, 0, 15)
    every { diceLogic.roll(any(), any()) } returns result

    viewModel.rollDice()

    val state = viewModel.uiState.value
    assertTrue(state.isRolling)
    assertEquals(result, state.currentResult)
  }

  @Test
  fun `rollDice in online mode saves result successfully`() = runTest {
    val viewModel = DiceViewModel(diceLogic, diceRepository, online, groupId = "group_1")
    val result = DiceRollResult(DiceType.D20, 15, 0, 15)
    every { diceLogic.roll(any(), any()) } returns result
    diceRepository.saveResult = Result.success(Unit)

    viewModel.rollDice()
    advanceUntilIdle() // Process coroutines

    assertEquals(listOf("group_1" to result), diceRepository.savedRolls)
    assertNull(viewModel.uiState.value.syncError)
  }

  @Test
  fun `rollDice handles repository save failure`() = runTest {
    val viewModel = DiceViewModel(diceLogic, diceRepository, online, groupId = "group_1")
    val result = DiceRollResult(DiceType.D20, 10, 0, 10)
    val errorMsg = "Permission error"

    every { diceLogic.roll(any(), any()) } returns result
    diceRepository.saveResult = Result.failure(Exception(errorMsg))

    viewModel.rollDice()
    advanceUntilIdle()

    assertEquals(DiceSyncError.SYNC_FAILED, viewModel.uiState.value.syncError)
  }

  @Test
  fun groupRollSyncFailsWithNeedsConnectionWithoutSavingWhileOffline() = runTest {
    val connectivity = FakeConnectivityRepository(isOnline = false)
    val viewModel = DiceViewModel(diceLogic, diceRepository, connectivity, "group_1")
    every { diceLogic.roll(any(), any()) } returns DiceRollResult(DiceType.D20, 12, 0, 12)

    viewModel.rollDice()
    runCurrent()

    assertEquals(DiceSyncError.OFFLINE, viewModel.uiState.value.syncError)
    assertEquals(emptyList<Pair<String, DiceRollResult>>(), diceRepository.savedRolls)
  }

  @Test
  fun groupRollSyncStopsWithNeedsConnectionWhenTheConnectionDrops() = runTest {
    val connectivity = FakeConnectivityRepository(isOnline = true)
    val viewModel = DiceViewModel(diceLogic, diceRepository, connectivity, "group_1")
    every { diceLogic.roll(any(), any()) } returns DiceRollResult(DiceType.D20, 12, 0, 12)
    diceRepository.saveGate = CompletableDeferred()
    viewModel.rollDice()
    runCurrent()
    assertNull(viewModel.uiState.value.syncError)

    connectivity.online.value = false
    runCurrent()

    assertEquals(DiceSyncError.OFFLINE, viewModel.uiState.value.syncError)
  }

  @Test
  fun groupRollIsSavedWhileOnline() = runTest {
    val connectivity = FakeConnectivityRepository(isOnline = true)
    val viewModel = DiceViewModel(diceLogic, diceRepository, connectivity, "group_1")
    val result = DiceRollResult(DiceType.D20, 12, 0, 12)
    every { diceLogic.roll(any(), any()) } returns result

    viewModel.rollDice()
    runCurrent()

    assertEquals(listOf("group_1" to result), diceRepository.savedRolls)
    assertNull(viewModel.uiState.value.syncError)
  }

  @Test
  fun `rollDice ignores request if already rolling`() {
    val viewModel = DiceViewModel(diceLogic, diceRepository, online)
    val result = DiceRollResult(DiceType.D20, 10, 0, 10)
    every { diceLogic.roll(any(), any()) } returns result

    viewModel.rollDice() // First call starts rolling
    viewModel.rollDice() // Second call should be ignored

    // Logic roll is only called once
    verify(exactly = 1) { diceLogic.roll(any(), any()) }
  }

  @Test
  fun `onRollAnimationFinished resets isRolling state`() {
    val viewModel = DiceViewModel(diceLogic, diceRepository, online)
    every { diceLogic.roll(any(), any()) } returns DiceRollResult(DiceType.D20, 10, 0, 10)

    viewModel.rollDice()
    assertTrue(viewModel.uiState.value.isRolling)

    viewModel.onRollAnimationFinished()
    assertFalse(viewModel.uiState.value.isRolling)
  }

  @Test
  fun `dismissError clears syncError`() = runTest {
    val viewModel = DiceViewModel(diceLogic, diceRepository, online, groupId = "group_1")
    every { diceLogic.roll(any(), any()) } returns DiceRollResult(DiceType.D20, 10, 0, 10)
    diceRepository.saveResult = Result.failure(Exception("Error"))

    viewModel.rollDice()
    advanceUntilIdle() // Ensure error state is reached

    viewModel.dismissError()
    assertNull(viewModel.uiState.value.syncError)
  }

  @Test
  fun groupRollReportsSignedOutWhenSyncRequiresSignIn() = runTest {
    val viewModel = DiceViewModel(diceLogic, diceRepository, online, groupId = "group_1")
    val result = DiceRollResult(DiceType.D20, 10, 0, 10)

    every { diceLogic.roll(any(), any()) } returns result
    diceRepository.saveResult = Result.failure(DiceSignInRequiredException())

    viewModel.rollDice()
    advanceUntilIdle()

    assertEquals(
        DiceSyncError.SIGNED_OUT,
        viewModel.uiState.value.syncError,
    )
  }

  @Test
  fun increaseDiceCountStaysBetweenOneAndTen() {
    val viewModel = DiceViewModel(diceLogic, diceRepository, online)

    viewModel.increaseDiceCount(1)
    assertEquals(2, viewModel.uiState.value.diceCount)

    viewModel.increaseDiceCount(20)
    assertEquals(10, viewModel.uiState.value.diceCount)

    viewModel.increaseDiceCount(-20)
    assertEquals(1, viewModel.uiState.value.diceCount)
  }

  @Test
  fun rollDiceRollsTheChosenCountOfDiceWithTheModifier() {
    val viewModel = DiceViewModel(diceLogic, diceRepository, online)
    val result = DiceRollResult(DiceType.D6, 7, 3, 10, listOf(4, 3))
    every { diceLogic.roll(DiceType.D6, 3, 2, RollMode.NORMAL) } returns result
    viewModel.selectDice(DiceType.D6)
    viewModel.increaseDiceCount(1)
    viewModel.setModifier(3)

    viewModel.rollDice()

    assertEquals(result, viewModel.uiState.value.currentResult)
    verify(exactly = 1) { diceLogic.roll(DiceType.D6, 3, 2, RollMode.NORMAL) }
  }

  @Test
  fun advantageAndDisadvantageBringTheCountBackToOneAndLockIt() {
    listOf(RollMode.ADVANTAGE, RollMode.DISADVANTAGE).forEach { mode ->
      val viewModel = DiceViewModel(diceLogic, diceRepository, online)
      viewModel.increaseDiceCount(3)

      viewModel.selectRollMode(mode)
      viewModel.increaseDiceCount(1)

      assertEquals(mode, viewModel.uiState.value.rollMode)
      assertEquals("$mode must lock the count to 1", 1, viewModel.uiState.value.diceCount)
    }
  }

  @Test
  fun backToNormalTheCountCanChangeAgain() {
    val viewModel = DiceViewModel(diceLogic, diceRepository, online)
    viewModel.selectRollMode(RollMode.ADVANTAGE)

    viewModel.selectRollMode(RollMode.NORMAL)
    viewModel.increaseDiceCount(2)

    assertEquals(RollMode.NORMAL, viewModel.uiState.value.rollMode)
    assertEquals(3, viewModel.uiState.value.diceCount)
  }

  @Test
  fun rollDiceRollsWithTheSelectedMode() {
    val viewModel = DiceViewModel(diceLogic, diceRepository, online)
    val result = DiceRollResult(DiceType.D20, 4, 0, 4, listOf(4, 18), RollMode.DISADVANTAGE)
    every { diceLogic.roll(DiceType.D20, 0, 1, RollMode.DISADVANTAGE) } returns result
    viewModel.selectRollMode(RollMode.DISADVANTAGE)

    viewModel.rollDice()

    assertEquals(result, viewModel.uiState.value.currentResult)
  }
}
