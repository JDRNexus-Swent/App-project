// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.game.gm

import com.github.se.jdrnexus.model.connectivity.NEEDS_CONNECTION
import com.github.se.jdrnexus.model.game.GamePlayerCombatant
import com.github.se.jdrnexus.model.game.GameSessionSnapshot
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.utils.FakeConnectivityRepository
import com.github.se.jdrnexus.utils.FakeGameSessionRepository
import com.github.se.jdrnexus.utils.GroupFilesWorkspaceRepository
import com.github.se.jdrnexus.utils.MainDispatcherRule
import com.github.se.jdrnexus.utils.NavigationGroupRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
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
    assertEquals(NEEDS_CONNECTION, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isCombatActive)
  }

  @Test
  fun offlineStartingTheGameSendsNothingAndDoesNotStayInProgress() = runTest {
    val viewModel = createViewModel(FakeConnectivityRepository(isOnline = false))
    advanceUntilIdle()

    viewModel.startGame()
    advanceUntilIdle()

    assertEquals(0, sessions.sessionWriteAttempts)
    assertFalse(viewModel.uiState.value.isStartingGame)
    assertFalse(viewModel.uiState.value.isGameStarted)
    assertEquals(NEEDS_CONNECTION, viewModel.uiState.value.error)
  }

  @Test
  fun offlineNextTurnSendsNothingAndDoesNotStayInProgress() = runTest {
    sessions.session.value = sessions.session.value.copy(isCombatActive = true)
    val viewModel = createViewModel(FakeConnectivityRepository(isOnline = false))
    advanceUntilIdle()

    viewModel.nextTurn()
    advanceUntilIdle()

    assertEquals(0, sessions.sessionWriteAttempts)
    assertFalse(viewModel.uiState.value.isAdvancingTurn)
    assertEquals(NEEDS_CONNECTION, viewModel.uiState.value.error)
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
    assertEquals(NEEDS_CONNECTION, viewModel.uiState.value.error)
    assertEquals(emptyList<GameSessionSnapshot>(), sessions.savedSessions)

    connectivity.online.value = true
    sessions.sessionWriteGate = null
    viewModel.startCombat()
    advanceUntilIdle()

    assertEquals(listOf(true), sessions.savedSessions.map { it.isCombatActive })
    assertTrue(viewModel.uiState.value.isCombatActive)
    assertEquals("", viewModel.uiState.value.error)
  }

  @Test
  fun isOnlineFollowsTheConnection() = runTest {
    val connectivity = FakeConnectivityRepository(isOnline = true)
    val viewModel = createViewModel(connectivity)
    backgroundScope.launch { viewModel.isOnline.collect {} }
    runCurrent()
    assertTrue(viewModel.isOnline.value)

    connectivity.online.value = false
    runCurrent()

    assertFalse(viewModel.isOnline.value)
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
