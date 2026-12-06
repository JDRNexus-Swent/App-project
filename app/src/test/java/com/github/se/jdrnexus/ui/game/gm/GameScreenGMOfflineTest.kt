// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.game.gm

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.connectivity.NEEDS_CONNECTION
import com.github.se.jdrnexus.model.filerepresentation.CharacterFile
import com.github.se.jdrnexus.model.filerepresentation.CharacterHealthPoints
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.FakeConnectivityRepository
import com.github.se.jdrnexus.utils.FakeGameSessionRepository
import com.github.se.jdrnexus.utils.GroupFilesWorkspaceRepository
import com.github.se.jdrnexus.utils.NavigationGroupRepository
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The Game Master screen without a connection: every change of the session is disabled. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h1600dp")
class GameScreenGMOfflineTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val calls = mutableListOf<String>()

  private companion object {
    val ARIA = PlayerCombatant("aria", "aria-sheet", "aria-player", "Aria", 17)
    val GOBLIN =
        CombatNPC(
            "goblin-1",
            CharacterFile("Goblin", emptyList(), emptyList(), CharacterHealthPoints(5, 7)),
            14,
            "goblin-sheet",
        )
    val ACTIVE_COMBAT =
        GameViewModelGMUiState(
            combatants = listOf(ARIA, GOBLIN),
            currentCombatantId = "aria",
            isCombatActive = true,
            isGameStarted = true,
        )
  }

  @Test
  fun offlineEveryControlOfAnActiveCombatIsDisabledAndTheCombatSaysWhy() {
    setContent(ACTIVE_COMBAT, isOnline = false)

    listOf(
            C.Tag.game_gm_next_turn,
            C.Tag.game_gm_end_combat,
            C.Tag.game_gm_add_combatant,
            C.Tag.gameGmCombatantEditInitiative("aria"),
            C.Tag.gameGmCombatantRemove("aria"),
            C.Tag.gameGmCombatantRemove("goblin-1"),
            C.Tag.gameGmEnemyDecrease("goblin-1"),
            C.Tag.gameGmEnemyIncrease("goblin-1"),
        )
        .forEach { tag -> composeTestRule.onNodeWithTag(tag).assertIsNotEnabled() }
    composeTestRule.onNodeWithTag(C.Tag.game_gm_combat_needs_connection).assertIsDisplayed()
    composeTestRule
        .onNode(
            hasText("Needs a connection") and
                hasAnyAncestor(hasTestTag(C.Tag.game_gm_combat_needs_connection))
        )
        .assertIsDisplayed()
  }

  @Test
  fun offlineTappingTheDisabledControlsChangesNothing() {
    setContent(ACTIVE_COMBAT, isOnline = false)

    composeTestRule.onNodeWithTag(C.Tag.game_gm_next_turn).performClick()
    composeTestRule.onNodeWithTag(C.Tag.gameGmEnemyDecrease("goblin-1")).performClick()
    composeTestRule.onNodeWithTag(C.Tag.gameGmCombatantRemove("aria")).performClick()

    assertEquals(emptyList<String>(), calls)
  }

  @Test
  fun onlineTheSameControlsAreEnabledAndNoHintIsShown() {
    setContent(ACTIVE_COMBAT, isOnline = true)

    composeTestRule.onNodeWithTag(C.Tag.game_gm_next_turn).assertIsEnabled()
    composeTestRule.onNodeWithTag(C.Tag.gameGmEnemyDecrease("goblin-1")).assertIsEnabled()
    composeTestRule.onNodeWithTag(C.Tag.gameGmCombatantRemove("aria")).assertIsEnabled()
    composeTestRule.onAllNodesWithTag(C.Tag.game_gm_combat_needs_connection).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.game_gm_needs_connection).assertCountEquals(0)
  }

  @Test
  fun offlineStartGameAndStartCombatAreDisabledAndTheHeaderSaysWhy() {
    setContent(GameViewModelGMUiState(), isOnline = false)

    composeTestRule.onNodeWithTag(C.Tag.game_gm_start_game).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.game_gm_start_combat).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.game_gm_needs_connection).assertIsDisplayed()
  }

  @Test
  fun offlineAStartedGameShowsTheHintOnlyInTheCombat() {
    setContent(ACTIVE_COMBAT, isOnline = false)

    composeTestRule.onAllNodesWithTag(C.Tag.game_gm_needs_connection).assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.game_gm_combat_needs_connection).assertIsDisplayed()
  }

  @Test
  fun theConnectionErrorIsLeftToTheHintOffline() {
    setContent(ACTIVE_COMBAT.copy(error = NEEDS_CONNECTION), isOnline = false)

    composeTestRule.onAllNodesWithTag(C.Tag.game_gm_error).assertCountEquals(0)
  }

  @Test
  fun theConnectionErrorIsShownOnceBackOnline() {
    setContent(ACTIVE_COMBAT.copy(error = NEEDS_CONNECTION), isOnline = true)

    composeTestRule.onNodeWithTag(C.Tag.game_gm_error).assertIsDisplayed()
    composeTestRule.onNodeWithText(NEEDS_CONNECTION).assertIsDisplayed()
  }

  @Test
  fun otherErrorsStayShownOffline() {
    setContent(ACTIVE_COMBAT.copy(error = "Failed to load the activity feed."), isOnline = false)

    composeTestRule.onNodeWithTag(C.Tag.game_gm_error).assertIsDisplayed()
    composeTestRule.onNodeWithText("Failed to load the activity feed.").assertIsDisplayed()
  }

  @Test
  fun theScreenTakesTheConnectionFromItsViewModel() {
    val viewModel =
        GameViewModelGMViewModel(
            FakeGameSessionRepository(),
            GroupFilesWorkspaceRepository(),
            NavigationGroupRepository(CampaignGroup(id = "group-1", gameMasterId = "gm")),
            "group-1",
            FakeConnectivityRepository(isOnline = false),
        )
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false) { GameScreenGM(viewModel = viewModel) }
    }

    composeTestRule.onNodeWithTag(C.Tag.game_gm_combat_needs_connection).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.game_gm_start_combat).assertIsNotEnabled()
  }

  private fun setContent(uiState: GameViewModelGMUiState, isOnline: Boolean) {
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false) {
        GameScreenGMContent(
            uiState = uiState,
            isOnline = isOnline,
            onUpdateInitiative = { id, initiative -> calls += "initiative($id, $initiative)" },
            onRemoveCombatant = { calls += "remove($it)" },
            onUpdateEnemyHp = { id, change -> calls += "hp($id, $change)" },
            onStartCombat = { calls += "startCombat" },
            onNextTurn = { calls += "nextTurn" },
            onEndCombat = { calls += "endCombat" },
            onStartGame = { calls += "startGame" },
            renderDialogsAsWindow = false,
        )
      }
    }
  }
}
