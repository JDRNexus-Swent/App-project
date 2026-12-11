// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.game.gm

import com.github.se.jdrnexus.model.game.GamePlayerCombatant
import com.github.se.jdrnexus.model.game.GameSessionError
import com.github.se.jdrnexus.model.game.GameSessionSnapshot
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.utils.FakeConnectivityRepository
import com.github.se.jdrnexus.utils.FakeGameSessionRepository
import com.github.se.jdrnexus.utils.GroupFilesWorkspaceRepository
import com.github.se.jdrnexus.utils.MainDispatcherRule
import com.github.se.jdrnexus.utils.NavigationGroupRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The GM ViewModel without a connection: no change of the session is sent or left hanging. */
@OptIn(ExperimentalCoroutinesApi::class)
class GameGMViewModelOfflineTest {
  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  private val aria =
      GamePlayerCombatant(
          id = "aria",
          sheetId = "aria-sheet",
          ownerId = "aria-owner",
          name = "Aria",
          initiative = 17,
      )
  private val sessions =
      FakeGameSessionRepository().apply {
        session.value = GameSessionSnapshot(combatants = listOf(aria))
      }

  @Test
  fun offlineStartingTheCombatSendsNothingAndSaysItNeedsAConnection() = runTest {
    val viewModel = createViewModel(FakeConnectivityRepository(isOnline = false))
    advanceUntilIdle()

    viewModel.startCombat()
    advanceUntilIdle()

    assertEquals(0, sessions.sessionWriteAttempts)
    assertEquals(GameSessionError.OFFLINE, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isCombatActive)
  }

  @Test
  fun losingTheConnectionDuringASaveStopsItAndLetsTheNextChangeThrough() = runTest {
    val connectivity = FakeConnectivityRepository(isOnline = true)
    val viewModel = createViewModel(connectivity)
    advanceUntilIdle()
    // Offline, Firestore never answers: without the guard the save, and the mutex, never end.
    sessions.sessionWriteGate = CompletableDeferred()
    viewModel.startGame()
    runCurrent()
    assertTrue(viewModel.uiState.value.isStartingGame)

    connectivity.online.value = false
    runCurrent()

    assertFalse(viewModel.uiState.value.isStartingGame)
    assertEquals(GameSessionError.OFFLINE, viewModel.uiState.value.error)
    assertEquals(emptyList<GameSessionSnapshot>(), sessions.savedSessions)

    connectivity.online.value = true
    sessions.sessionWriteGate = null
    viewModel.startCombat()
    advanceUntilIdle()

    assertEquals(listOf(true), sessions.savedSessions.map { it.isCombatActive })
    assertTrue(viewModel.uiState.value.isCombatActive)
    assertEquals(null, viewModel.uiState.value.error)
  }

  private fun createViewModel(connectivity: FakeConnectivityRepository) =
      GameViewModelGMViewModel(
          sessions,
          GroupFilesWorkspaceRepository(),
          NavigationGroupRepository(CampaignGroup(id = GROUP_ID, gameMasterId = "gm")),
          GROUP_ID,
          connectivity,
      )

  private companion object {
    const val GROUP_ID = "group-1"
  }
}
