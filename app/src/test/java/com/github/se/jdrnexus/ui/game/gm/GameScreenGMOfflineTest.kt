// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.game.gm

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.connectivity.NEEDS_CONNECTION
import com.github.se.jdrnexus.model.game.GameSessionError
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.sheet.CharacterFile
import com.github.se.jdrnexus.model.sheet.CharacterHealthPoints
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

  /** The connection the screen sees; a test can change it once the content is set. */
  private val online = mutableStateOf(true)

  private companion object {
    /** What the screen shows, back online, for a change stopped by the lost connection. */
    const val CONNECTION_LOST = "The connection was lost. Try again."
    val BORIN_SHEET =
        CombatSheet(
            "borin-sheet",
            "borin-player",
            "Borin",
            CharacterFile("Borin", emptyList(), emptyList(), CharacterHealthPoints(7, 7)),
        )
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
    setContent(ACTIVE_COMBAT.copy(error = GameSessionError.OFFLINE), isOnline = false)

    composeTestRule.onAllNodesWithTag(C.Tag.game_gm_error).assertCountEquals(0)
  }

  @Test
  fun backOnlineTheConnectionErrorSaysTheChangeHasToBeMadeAgain() {
    setContent(ACTIVE_COMBAT.copy(error = GameSessionError.OFFLINE), isOnline = true)

    composeTestRule.onNodeWithTag(C.Tag.game_gm_error).assertIsDisplayed()
    composeTestRule.onNodeWithText(CONNECTION_LOST).assertIsDisplayed()
    composeTestRule.onAllNodesWithText(NEEDS_CONNECTION).assertCountEquals(0)
  }

  @Test
  fun losingTheConnectionWithTheInitiativeDialogOpenDisablesSave() {
    setContent(ACTIVE_COMBAT, isOnline = true)
    composeTestRule.onNodeWithTag(C.Tag.gameGmCombatantEditInitiative("aria")).performClick()
    composeTestRule.onNodeWithTag(C.Tag.game_gm_initiative_save).assertIsEnabled()

    online.value = false

    composeTestRule.onNodeWithTag(C.Tag.game_gm_initiative_save).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.game_gm_initiative_save).performClick()
    assertEquals(emptyList<String>(), calls)
  }

  @Test
  fun losingTheConnectionWithTheAddDialogOpenDisablesAdd() {
    setContent(ACTIVE_COMBAT.copy(playerSheets = listOf(BORIN_SHEET)), isOnline = true)
    composeTestRule.onNodeWithTag(C.Tag.game_gm_add_combatant).performClick()
    composeTestRule.onNodeWithTag(C.Tag.gameGmPlayerSheet(BORIN_SHEET.sheetId)).performClick()
    composeTestRule.onNodeWithTag(C.Tag.game_gm_initiative_field).performTextInput("12")
    composeTestRule.onNodeWithTag(C.Tag.game_gm_add_combatant_confirm).assertIsEnabled()

    online.value = false

    composeTestRule.onNodeWithTag(C.Tag.game_gm_add_combatant_confirm).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.game_gm_add_combatant_confirm).performClick()
    assertEquals(emptyList<String>(), calls)
  }

  @Test
  fun otherErrorsStayShownOffline() {
    setContent(ACTIVE_COMBAT.copy(error = GameSessionError.ACTIVITY_LOAD_ERROR), isOnline = false)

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
    online.value = isOnline
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false) {
        GameScreenGMContent(
            uiState = uiState,
            isOnline = online.value,
            onUpdateInitiative = { id, initiative -> calls += "initiative($id, $initiative)" },
            onRemoveCombatant = { calls += "remove($it)" },
            onUpdateEnemyHp = { id, change -> calls += "hp($id, $change)" },
            onStartCombat = { calls += "startCombat" },
            onNextTurn = { calls += "nextTurn" },
            onEndCombat = { calls += "endCombat" },
            onStartGame = { calls += "startGame" },
            onAddPlayerCombatant = { id, initiative -> calls += "addPlayer($id, $initiative)" },
            renderDialogsAsWindow = false,
        )
      }
    }
  }
}
