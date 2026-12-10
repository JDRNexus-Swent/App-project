// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.game.gm

import com.github.se.jdrnexus.model.game.GameCombatNPC
import com.github.se.jdrnexus.model.game.GamePlayerCombatant
import com.github.se.jdrnexus.model.game.GameSessionError
import com.github.se.jdrnexus.model.game.GameSessionSnapshot
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.sheet.CharacterFile
import com.github.se.jdrnexus.model.sheet.CharacterHealthPoints
import com.github.se.jdrnexus.utils.FakeConnectivityRepository
import com.github.se.jdrnexus.utils.FakeGameSessionRepository
import com.github.se.jdrnexus.utils.GroupFilesWorkspaceRepository
import com.github.se.jdrnexus.utils.MainDispatcherRule
import com.github.se.jdrnexus.utils.NavigationGroupRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The combat of the GM ViewModel: combatants in turn order, initiative and turns. */
@OptIn(ExperimentalCoroutinesApi::class)
class GameGMViewModelCombatTest {
  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  private val goblin =
      CharacterFile("Goblin", emptyList(), emptyList(), CharacterHealthPoints(7, 7))
  // The example of #304, in the order the GM added them.
  private val aria = player("aria", "Aria", 17)
  private val goblin1 = enemy("goblin-1", 14)
  private val borin = player("borin", "Borin", 12)
  private val goblin2 = enemy("goblin-2", 14)

  private val sessions = FakeGameSessionRepository()

  @Test
  fun theExampleCombatIsShownInTurnOrderAndTurnsFollowIt() = runTest {
    sessions.session.value = GameSessionSnapshot(combatants = listOf(aria, goblin1, borin, goblin2))
    val viewModel = createViewModel()
    advanceUntilIdle()

    viewModel.startCombat()
    advanceUntilIdle()
    val turns = mutableListOf(currentTurn(viewModel))
    repeat(4) {
      viewModel.nextTurn()
      advanceUntilIdle()
      turns += currentTurn(viewModel)
    }

    assertEquals(
        listOf("aria", "goblin-1", "goblin-2", "borin"),
        viewModel.uiState.value.combatants.map { it.id },
    )
    assertEquals(
        listOf("aria" to 1, "goblin-1" to 1, "goblin-2" to 1, "borin" to 1, "aria" to 2),
        turns,
    )
  }

  @Test
  fun playerCharactersAndEnemiesAreShownWithTheirOwnFields() = runTest {
    sessions.session.value = GameSessionSnapshot(combatants = listOf(aria, goblin1))

    val viewModel = createViewModel()
    advanceUntilIdle()

    assertEquals(
        listOf(
            PlayerCombatant("aria", "aria-sheet", "aria-owner", "Aria", 17),
            CombatNPC("goblin-1", goblin, 14, sourceSheetId = "goblin-sheet"),
        ),
        viewModel.uiState.value.combatants,
    )
  }

  @Test
  fun eachEnemyCopyHasItsOwnHp() = runTest {
    sessions.session.value = GameSessionSnapshot(combatants = listOf(goblin1, goblin2))
    val viewModel = createViewModel()
    advanceUntilIdle()

    viewModel.updateEnemyHP("goblin-1", -5)
    advanceUntilIdle()

    assertEquals(
        listOf(2, 7),
        viewModel.uiState.value.combatants.filterIsInstance<CombatNPC>().map { it.hp },
    )
  }

  @Test
  fun changingAnInitiativeDuringACombatSortsAgainAndKeepsTheTurn() = runTest {
    val viewModel = combatOfAriaAndBorin()

    viewModel.updateInitiative("borin", 20)
    advanceUntilIdle()

    assertEquals(listOf("borin", "aria"), viewModel.uiState.value.combatants.map { it.id })
    assertEquals("aria" to 1, currentTurn(viewModel))
  }

  @Test
  fun aTieGoesBackToTheOrderAddedAfterAnInitiativeChangeIsUndone() = runTest {
    sessions.session.value = GameSessionSnapshot(combatants = listOf(goblin1, goblin2))
    val viewModel = createViewModel()
    advanceUntilIdle()

    // Goblin 1 drops behind Goblin 2, then ties with it again.
    viewModel.updateInitiative("goblin-1", 10)
    viewModel.updateInitiative("goblin-1", 14)
    advanceUntilIdle()

    assertEquals(listOf("goblin-1", "goblin-2"), viewModel.uiState.value.combatants.map { it.id })
    assertEquals(listOf("goblin-1", "goblin-2"), sessions.session.value.combatants.map { it.id })
  }

  @Test
  fun changingTheInitiativeOfAnUnknownCombatantIsReportedAndNotSaved() = runTest {
    val viewModel = combatOfAriaAndBorin()
    val savesBefore = sessions.savedSessions.size

    viewModel.updateInitiative("ghost", 20)
    advanceUntilIdle()

    assertEquals(GameSessionError.COMBATANT_NOT_FOUND, viewModel.uiState.value.error)
    assertEquals(savesBefore, sessions.savedSessions.size)
  }

  @Test
  fun removingTheCurrentCombatantPassesTheTurnToTheNextOne() = runTest {
    val viewModel = combatOfAriaAndBorin()

    viewModel.removeCombatant("aria")
    advanceUntilIdle()

    assertEquals(listOf("borin"), viewModel.uiState.value.combatants.map { it.id })
    assertEquals("borin" to 1, currentTurn(viewModel))
  }

  @Test
  fun endingTheCombatClearsTheTurnAndKeepsTheCombatants() = runTest {
    val viewModel = combatOfAriaAndBorin()

    viewModel.endCombat()
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertFalse(state.isCombatActive)
    assertNull(state.currentCombatantId)
    assertEquals(listOf("aria", "borin"), state.combatants.map { it.id })
  }

  @Test
  fun aDoubleNextTurnAdvancesOnlyOneTurn() = runTest {
    val viewModel = combatOfAriaAndBorin()
    val attemptsBefore = sessions.sessionWriteAttempts
    val saveGate = CompletableDeferred<Unit>()
    sessions.sessionWriteGate = saveGate

    viewModel.nextTurn()
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isAdvancingTurn)
    viewModel.nextTurn()
    saveGate.complete(Unit)
    advanceUntilIdle()

    assertEquals(1, sessions.sessionWriteAttempts - attemptsBefore)
    assertEquals("borin" to 1, currentTurn(viewModel))
    assertFalse(viewModel.uiState.value.isAdvancingTurn)
  }

  @Test
  fun aFailedNextTurnKeepsTheTurnReportsTheErrorAndCanBeRetried() = runTest {
    val viewModel = combatOfAriaAndBorin()
    sessions.sessionWriteFailure = IllegalStateException("Permission denied")

    viewModel.nextTurn()
    advanceUntilIdle()

    assertEquals("aria" to 1, currentTurn(viewModel))
    assertEquals(GameSessionError.SESSION_SAVE_ERROR, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isAdvancingTurn)

    sessions.sessionWriteFailure = null
    viewModel.nextTurn()
    advanceUntilIdle()

    assertEquals("borin" to 1, currentTurn(viewModel))
  }

  @Test
  fun aDoubleStartCombatStartsTheCombatOnceWithoutAnError() = runTest {
    sessions.session.value = GameSessionSnapshot(combatants = listOf(aria, borin))
    val viewModel = createViewModel()
    advanceUntilIdle()
    val attemptsBefore = sessions.sessionWriteAttempts
    val saveGate = CompletableDeferred<Unit>()
    sessions.sessionWriteGate = saveGate

    viewModel.startCombat()
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isChangingCombat)
    viewModel.startCombat()
    saveGate.complete(Unit)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(1, sessions.sessionWriteAttempts - attemptsBefore)
    assertTrue(state.isCombatActive)
    assertEquals("aria" to 1, currentTurn(viewModel))
    assertEquals(null, state.error)
    assertFalse(state.isChangingCombat)
  }

  @Test
  fun startCombatIsIgnoredWhileTheEndOfCombatIsSaved() = runTest {
    val viewModel = combatOfAriaAndBorin()
    val attemptsBefore = sessions.sessionWriteAttempts
    val saveGate = CompletableDeferred<Unit>()
    sessions.sessionWriteGate = saveGate

    viewModel.endCombat()
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isChangingCombat)
    viewModel.startCombat()
    saveGate.complete(Unit)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(1, sessions.sessionWriteAttempts - attemptsBefore)
    assertFalse(state.isCombatActive)
    assertEquals(null, state.error)
    assertFalse(state.isChangingCombat)
  }

  @Test
  fun aFailedStartCombatReportsTheErrorAndCanBeRetried() = runTest {
    sessions.session.value = GameSessionSnapshot(combatants = listOf(aria, borin))
    val viewModel = createViewModel()
    advanceUntilIdle()
    sessions.sessionWriteFailure = IllegalStateException("Permission denied")

    viewModel.startCombat()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isCombatActive)
    assertEquals(GameSessionError.SESSION_SAVE_ERROR, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isChangingCombat)

    sessions.sessionWriteFailure = null
    viewModel.startCombat()
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isCombatActive)
  }

  @Test
  fun aCombatSavedBeforeTurnsExistedGivesTheTurnToTheFirstCombatant() = runTest {
    // An old session: enemies typed by hand, an active combat and no turn marker.
    val typedGoblin = GameCombatNPC("typed-goblin", goblin, 0)
    val typedOrc = GameCombatNPC("typed-orc", goblin.copy(name = "Orc"), 0)
    sessions.session.value =
        GameSessionSnapshot(
            combatants = listOf(typedGoblin, typedOrc),
            isCombatActive = true,
            currentRound = 3,
        )
    val viewModel = createViewModel()
    advanceUntilIdle()

    viewModel.nextTurn()
    advanceUntilIdle()

    assertEquals("typed-goblin" to 3, currentTurn(viewModel))
  }

  @Test
  fun startingTheCombatAgainKeepsTheRoundAndTheTurn() = runTest {
    val viewModel = combatOfAriaAndBorin()
    // Borin's turn in round 2: a restarted combat would be back on Aria in round 1.
    repeat(3) {
      viewModel.nextTurn()
      advanceUntilIdle()
    }
    val savesBefore = sessions.savedSessions.size

    viewModel.startCombat()
    advanceUntilIdle()

    assertEquals("borin" to 2, currentTurn(viewModel))
    assertEquals(GameSessionError.COMBAT_ACTIVE, viewModel.uiState.value.error)
    assertEquals(savesBefore, sessions.savedSessions.size)
  }

  /** A started combat of Aria (17) then Borin (12), on Aria's turn. */
  private fun TestScope.combatOfAriaAndBorin(): GameViewModelGMViewModel {
    sessions.session.value = GameSessionSnapshot(combatants = listOf(aria, borin))
    val viewModel = createViewModel()
    advanceUntilIdle()
    viewModel.startCombat()
    advanceUntilIdle()
    return viewModel
  }

  /** The id of the combatant whose turn it is, with the round. */
  private fun currentTurn(viewModel: GameViewModelGMViewModel): Pair<String?, Int> =
      viewModel.uiState.value.let { it.currentCombatantId to it.currentRound }

  private fun createViewModel() =
      GameViewModelGMViewModel(
          sessions,
          GroupFilesWorkspaceRepository(),
          NavigationGroupRepository(CampaignGroup(id = GROUP_ID, gameMasterId = "gm")),
          GROUP_ID,
          FakeConnectivityRepository(),
      )

  private fun player(id: String, name: String, initiative: Int) =
      GamePlayerCombatant(
          id = id,
          sheetId = "$id-sheet",
          ownerId = "$id-owner",
          name = name,
          initiative = initiative,
      )

  private fun enemy(id: String, initiative: Int) =
      GameCombatNPC(id, goblin, initiative, sourceSheetId = "goblin-sheet")

  private companion object {
    const val GROUP_ID = "group"
  }
}
