// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.game.player

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.sheet.CharacterAction
import com.github.se.jdrnexus.model.sheet.CharacterFile
import com.github.se.jdrnexus.model.sheet.CharacterHealthPoints
import com.github.se.jdrnexus.model.sheet.CharacterStat
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.LocalIsOnline
import com.github.se.jdrnexus.ui.dice.formatModifier
import com.github.se.jdrnexus.ui.game.ActivityItem
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.textLayout
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
class GameScreenPlayerTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun turnBannerAppearsWithTheRoundAndDisappearsWhenTheTurnClears() {
    val initial = initialGameState()
    val viewModel = FakeGamePlayerViewModel(initial)
    setContent(viewModel)
    val banner = composeTestRule.onNodeWithTag(C.Tag.game_player_turn_banner)
    banner.assertDoesNotExist()

    composeTestRule.runOnIdle { viewModel.setState(initial.copy(yourTurnRound = 3)) }

    banner.assertIsDisplayed()
    composeTestRule.onNodeWithText("It's your turn").assertIsDisplayed()
    composeTestRule.onNodeWithText("Round 3").assertIsDisplayed()

    composeTestRule.runOnIdle { viewModel.setState(initial) }

    banner.assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.game_player_character_name).assertTextEquals("Ilyra Vane")
    composeTestRule.onNodeWithTag(C.Tag.game_player_hp_decrease).performClick()
    assertEquals(listOf(17), viewModel.hpUpdates)
  }

  @Test
  fun headerShowsCampaignNameWhenItBecomesAvailable() {
    val initial = initialGameState()
    val viewModel = FakeGamePlayerViewModel(initial)
    setContent(viewModel)
    val title = composeTestRule.onNodeWithTag(C.Tag.game_player_title)
    title.assertIsDisplayed().assertTextEquals("Game session")

    composeTestRule.runOnIdle { viewModel.setState(initial.copy(groupName = "The Sunken Crown")) }

    title.assertIsDisplayed().assertTextEquals("The Sunken Crown")
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun aLongCampaignNameStaysOnOneLineAndIsCut() {
    val longName = "The Sunken Crown of the Northern Kingdoms ".repeat(4).trim()
    setContent(FakeGamePlayerViewModel(initialGameState().copy(groupName = longName)))

    val layout =
        composeTestRule.onNodeWithTag(C.Tag.game_player_title, useUnmergedTree = true).textLayout()
    assertEquals(1, layout.lineCount)
    assertTrue(layout.isLineEllipsized(0))
  }

  @Test
  fun rendersDynamicCharacterDataAndRoutesDiceWorkspaceAndTabs() {
    val viewModel = FakeGamePlayerViewModel()
    var diceModifier: Int? = null
    var workspaceGroup: String? = null
    var selectedTab: String? = null
    setContent(
        viewModel = viewModel,
        onOpenDice = { diceModifier = it },
        onOpenGroupWorkspace = { workspaceGroup = it },
        onTabSelected = { selectedTab = it },
    )

    composeTestRule.onNodeWithText("Ilyra Vane").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.game_player_hp_decrease)
        .assertIsDisplayed()
        .assertTextEquals("− Take damage")
    composeTestRule
        .onNodeWithTag(C.Tag.game_player_hp_increase)
        .assertIsDisplayed()
        .assertTextEquals("+ Heal")
    val roll = scrollToPlayerItem(C.Tag.gamePlayerStatRoll("stat-agility"))
    composeTestRule.onNodeWithText("Agility").assertIsDisplayed()
    composeTestRule.onNodeWithText("13.0").assertIsDisplayed()
    roll.performClick()

    composeTestRule.onNodeWithTag(C.Tag.game_player_list).performScrollToNode(hasText("Quickstep"))
    composeTestRule.onNodeWithText("Quickstep").assertIsDisplayed()
    composeTestRule.onNodeWithText("Move with sudden speed.").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.game_player_workspace)
        .assertIsDisplayed()
        .assertTextEquals("Workspace")
        .performClick()
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()

    composeTestRule.waitForIdle()
    assertEquals(AGILITY_MODIFIER, diceModifier)
    assertEquals("group-1", workspaceGroup)
    assertEquals("Files", selectedTab)
    assertEquals(listOf("group-1"), viewModel.loadedGroups)
    assertEquals(0, viewModel.saveCalls)
  }

  @Test
  @Config(qualifiers = "w400dp-h900dp-port-xhdpi")
  fun portraitFitsThreeStatRollsAcrossTheSameRow() {
    val (first, second, third) = showThreeStatRollsAndReadTheirBounds()

    assertEquals(first.top, second.top)
    assertEquals(first.top, third.top)
    assertTrue("Adjacent roll buttons should have separate hit targets", first.right <= second.left)
    assertTrue("Adjacent roll buttons should have separate hit targets", second.right <= third.left)
  }

  @Test
  @Config(qualifiers = "w320dp-h900dp-port-xhdpi")
  fun narrowPortraitWrapsTheThirdStatRollBelowTheFirstTwo() {
    val (first, second, third) = showThreeStatRollsAndReadTheirBounds()

    assertEquals(first.top, second.top)
    assertTrue("The third roll button should wrap to the next row", first.bottom <= third.top)
  }

  @Test
  @Config(qualifiers = "land")
  fun landscapeKeepsNavigationVisibleWhileTheSheetScrollsToSave() {
    val viewModel = FakeGamePlayerViewModel(stateWithStats(STAT_MODIFIERS.map { it.first }))
    setContent(viewModel)

    scrollToPlayerItem(C.Tag.game_player_save).assertIsDisplayed()

    composeTestRule.onNodeWithTag(C.Tag.game_player_back).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.game_player_workspace).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.bottomTab("campaigns"))
        .assertIsDisplayed()
        .assertIsSelected()
  }

  @Test
  fun offlineBannerShowsAboveTheSessionOnlyWhileOffline() {
    var isOnline by mutableStateOf(false)
    val viewModel = FakeGamePlayerViewModel()
    composeTestRule.setContent {
      SampleAppTheme {
        CompositionLocalProvider(LocalIsOnline provides isOnline) {
          GameScreenPlayer(
              groupId = "group-1",
              viewModel = viewModel,
              onBack = {},
              onOpenDice = {},
              onOpenGroupWorkspace = {},
              onTabSelected = {},
          )
        }
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.offline_banner, useUnmergedTree = true).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.game_player_character_name)
        .assertIsDisplayed()
        .assertTextEquals("Ilyra Vane")

    composeTestRule.runOnIdle { isOnline = true }
    composeTestRule.onNodeWithTag(C.Tag.offline_banner, useUnmergedTree = true).assertDoesNotExist()
  }

  @Test
  fun hpButtonsUpdateViewModelAndInvalidInputIsExplained() {
    val viewModel = FakeGamePlayerViewModel()
    setContent(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.game_player_hp_decrease).performClick()
    assertEquals(17, viewModel.selectedCharacter().character.hp.current)
    composeTestRule.onNodeWithTag(C.Tag.game_player_hp_increase).performClick()
    assertEquals(18, viewModel.selectedCharacter().character.hp.current)
    assertEquals(listOf(17, 18), viewModel.hpUpdates)

    val hpInput = composeTestRule.onNodeWithTag(C.Tag.game_player_current_hp)
    hpInput.performTextClearance()
    hpInput.performTextInput("not-a-number")
    composeTestRule.onNodeWithText("Enter a whole number.").assertIsDisplayed()
    assertEquals(listOf(17, 18), viewModel.hpUpdates)
    assertEquals(18, viewModel.selectedCharacter().character.hp.current)
  }

  @Test
  fun healthBarFollowsCommittedHpAndIgnoresInvalidInput() {
    val viewModel = FakeGamePlayerViewModel()
    setContent(viewModel)
    val healthBar = composeTestRule.onNodeWithTag(C.Tag.game_player_hp_progress)
    healthBar.assert(hasProgressBarRangeInfo(ProgressBarRangeInfo(0.75f, 0f..1f)))

    composeTestRule.onNodeWithTag(C.Tag.game_player_hp_decrease).performClick()

    val damagedHealth = hasProgressBarRangeInfo(ProgressBarRangeInfo(17f / 24f, 0f..1f))
    healthBar.assert(damagedHealth)

    val hpInput = composeTestRule.onNodeWithTag(C.Tag.game_player_current_hp)
    hpInput.performTextClearance()
    hpInput.performTextInput("25")

    healthBar.assert(damagedHealth)
  }

  @Test
  fun healthBarShowsEmptyWhenMaximumHpIsZero() {
    setContent(FakeGamePlayerViewModel(stateWithHp(current = 0, max = 0)))

    composeTestRule
        .onNodeWithTag(C.Tag.game_player_hp_progress)
        .assert(hasProgressBarRangeInfo(ProgressBarRangeInfo(0f, 0f..1f)))
    composeTestRule.onNodeWithTag(C.Tag.game_player_hp_decrease).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.game_player_hp_increase).assertIsNotEnabled()
  }

  @Test
  fun hpMinimumDisablesDamageAndDisplaysValidationErrorOnce() {
    val state = stateWithHp(current = 0, max = 24).copy(hpError = GamePlayerError.CURRENT_HP)
    setContent(FakeGamePlayerViewModel(state))

    composeTestRule.onNodeWithTag(C.Tag.game_player_hp_decrease).assertIsNotEnabled()
    composeTestRule
        .onAllNodesWithText("Current HP must be a non-negative number.")
        .assertCountEquals(1) // not very relevant, just show an hp error is displayed
  }

  @Test
  fun hpRangeErrorIsShownOnceAndClearsAfterValidInput() {
    val viewModel = FakeGamePlayerViewModel()
    setContent(viewModel)

    val hpInput = composeTestRule.onNodeWithTag(C.Tag.game_player_current_hp)
    hpInput.performTextClearance()
    hpInput.performTextInput("25")

    composeTestRule
        .onAllNodesWithText("Current HP must be a non-negative number.")
        .assertCountEquals(1)
    assertEquals(18, viewModel.selectedCharacter().character.hp.current)

    hpInput.performTextClearance()
    hpInput.performTextInput("24")

    composeTestRule
        .onAllNodesWithText("Current HP must be a non-negative number.")
        .assertCountEquals(0)
    assertEquals(24, viewModel.selectedCharacter().character.hp.current)
  }

  @Test
  fun fullHealthDisablesHealing() {
    val viewModel = FakeGamePlayerViewModel()
    viewModel.updateCharacterHp(24)
    setContent(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.game_player_hp_increase).assertIsNotEnabled()
  }

  @Test
  fun focusedHpFieldPreservesLeadingZero() {
    val viewModel = FakeGamePlayerViewModel()
    setContent(viewModel)
    val hpInput = composeTestRule.onNodeWithTag(C.Tag.game_player_current_hp)

    hpInput.performTextClearance()
    hpInput.performTextInput("05")

    hpInput.assert(hasText("05"))
    assertEquals(listOf(5), viewModel.hpUpdates)
  }

  @Test
  fun focusedHpFieldUpdatesAfterTakingDamage() {
    val viewModel = FakeGamePlayerViewModel()
    setContent(viewModel)
    val hpInput = composeTestRule.onNodeWithTag(C.Tag.game_player_current_hp)
    val damage = composeTestRule.onNodeWithTag(C.Tag.game_player_hp_decrease)

    hpInput.performClick()
    repeat(3) { damage.performClick() }

    hpInput.assertIsFocused().assert(hasText("15"))
    assertEquals(listOf(17, 16, 15), viewModel.hpUpdates)
  }

  @Test
  fun maximumHpDisablesHealingWithoutOverflow() {
    setContent(FakeGamePlayerViewModel(stateWithHp(current = Int.MAX_VALUE, max = Int.MAX_VALUE)))

    composeTestRule.onNodeWithTag(C.Tag.game_player_hp_increase).assertIsNotEnabled()
    composeTestRule.onNodeWithText("/ ${Int.MAX_VALUE} HP").assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "w320dp-h900dp-port-xhdpi")
  fun largeMaximumHpLeavesRoomToEditCurrentHpAtLargeFontScale() {
    val viewModel = FakeGamePlayerViewModel(stateWithHp(current = INITIAL_HP, max = Int.MAX_VALUE))
    setContent(viewModel, fontScale = 2f)
    val hpInput = scrollToPlayerItem(C.Tag.game_player_current_hp)

    hpInput.performTextClearance()
    hpInput.performTextInput("42")

    val editorWidth = hpInput.assertIsDisplayed().getUnclippedBoundsInRoot().width
    assertTrue("The HP editor should have room for its enlarged label", editorWidth >= 144.dp)
    hpInput.assert(hasText("42"))
    assertEquals(listOf(42), viewModel.hpUpdates)
  }

  @Test
  fun savingDisplaysProgressErrorAndSuccessWithoutDiscardingEdits() {
    val viewModel = FakeGamePlayerViewModel()
    setContent(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.game_player_hp_decrease).performClick()
    scrollToPlayerItem(C.Tag.game_player_save).performClick()
    assertEquals(1, viewModel.saveCalls)

    scrollToPlayerItem(C.Tag.game_player_saving).assertIsDisplayed()
    composeTestRule.onNodeWithText("Saving changes…").assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.game_player_save).assertCountEquals(0)

    viewModel.setState(viewModel.uiState.value.copy(isSaving = false, error = GamePlayerError.SAVE))
    scrollToPlayerItem(C.Tag.game_player_error)
        .assertIsDisplayed()
        .assertTextEquals("Unable to save this character.")
    assertEquals(17, viewModel.selectedCharacter().character.hp.current)

    scrollToPlayerItem(C.Tag.game_player_save).performClick()
    assertEquals(2, viewModel.saveCalls)
    composeTestRule.waitForIdle()
    viewModel.completeSave()
    scrollToPlayerItem(C.Tag.game_player_save_success).assertIsDisplayed()
  }

  @Test
  fun newHpEditClearsSaveConfirmation() {
    val viewModel = FakeGamePlayerViewModel(initialGameState().copy(activityFeed = emptyList()))
    setContent(viewModel)
    composeTestRule.onNodeWithTag(C.Tag.game_player_hp_decrease).performClick()
    scrollToPlayerItem(C.Tag.game_player_save).performClick()
    composeTestRule.waitForIdle()
    viewModel.completeSave()
    scrollToPlayerItem(C.Tag.game_player_save_success).assertIsDisplayed()

    scrollToPlayerItem(C.Tag.game_player_hp_decrease).performClick()

    scrollToPlayerItem(C.Tag.game_activity_empty).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.game_player_save).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.game_player_save_success).assertCountEquals(0)
  }

  @Test
  fun leavingScreenWaitsForSuccessfulSave() {
    val pendingSave = CompletableDeferred<Result<Unit>>()
    val viewModel = FakeGamePlayerViewModel(pendingSave = pendingSave)
    var backs = 0
    setContent(viewModel, onBack = { backs++ })

    composeTestRule.onNodeWithTag(C.Tag.game_player_back).performClick()

    composeTestRule.waitForIdle()
    assertEquals(0, backs)
    pendingSave.complete(Result.success(Unit))
    composeTestRule.waitForIdle()
    assertEquals(1, backs)
  }

  @Test
  fun selectingFilesWaitsForSuccessfulSave() {
    val pendingSave = CompletableDeferred<Result<Unit>>()
    val viewModel = FakeGamePlayerViewModel(pendingSave = pendingSave)
    var selectedTab: String? = null
    setContent(viewModel, onTabSelected = { selectedTab = it })
    composeTestRule.onNodeWithTag(C.Tag.game_player_hp_decrease).performClick()

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()
    composeTestRule.waitForIdle()
    assertEquals(null, selectedTab)

    pendingSave.complete(Result.success(Unit))
    composeTestRule.waitForIdle()
    assertEquals("Files", selectedTab)
  }

  @Test
  fun stayingAfterFailedTabSaveKeepsCampaignsSelected() {
    val pendingSave = CompletableDeferred<Result<Unit>>()
    val viewModel = FakeGamePlayerViewModel(pendingSave = pendingSave)
    var selectedTab: String? = null
    setContent(viewModel, onTabSelected = { selectedTab = it })
    composeTestRule.onNodeWithTag(C.Tag.game_player_hp_decrease).performClick()

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).performClick()
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).assertIsSelected()
    pendingSave.complete(Result.failure(IllegalStateException("raw repository failure")))
    composeTestRule
        .onNodeWithTag(C.Tag.game_player_leave_error)
        .assertTextEquals("Unable to save this character.")
    composeTestRule.onAllNodesWithText("raw repository failure").assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.game_player_stay).performClick()

    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).assertIsSelected()
    assertEquals(null, selectedTab)
  }

  @Test
  fun recreatedScreenShowsFailedSaveAndCanOpenWorkspace() {
    val pendingSave = CompletableDeferred<Result<Unit>>()
    val viewModel = FakeGamePlayerViewModel(pendingSave = pendingSave)
    var workspaceGroup: String? = null
    val screenInstance = mutableStateOf(0)
    setContent(
        viewModel,
        onOpenGroupWorkspace = { workspaceGroup = it },
        screenInstance = { screenInstance.value },
    )
    composeTestRule.onNodeWithTag(C.Tag.game_player_hp_decrease).performClick()

    composeTestRule.onNodeWithTag(C.Tag.game_player_workspace).performClick()
    assertEquals(null, workspaceGroup)
    composeTestRule.onNodeWithTag(C.Tag.game_player_leave_error).assertDoesNotExist()
    pendingSave.complete(Result.failure(IllegalStateException("raw repository failure")))
    composeTestRule
        .onNodeWithTag(C.Tag.game_player_leave_error)
        .assertTextEquals("Unable to save this character.")
    composeTestRule.onAllNodesWithText("raw repository failure").assertCountEquals(0)
    assertEquals(null, workspaceGroup)
    composeTestRule.runOnIdle { screenInstance.value++ }
    composeTestRule
        .onNodeWithTag(C.Tag.game_player_leave_error)
        .assertTextEquals("Unable to save this character.")

    composeTestRule.onNodeWithTag(C.Tag.game_player_leave_anyway).performClick()
    composeTestRule.waitForIdle()
    assertEquals("group-1", workspaceGroup)
  }

  @Test
  fun recreatedScreenOpensDiceAfterSuccessfulSave() {
    val pendingSave = CompletableDeferred<Result<Unit>>()
    val viewModel = FakeGamePlayerViewModel(pendingSave = pendingSave)
    val screenInstance = mutableStateOf(0)
    val openedDice = mutableListOf<Pair<Int, Int>>()
    setContent(
        viewModel,
        onOpenDiceForInstance = { instance, modifier -> openedDice += instance to modifier },
        screenInstance = { screenInstance.value },
    )
    composeTestRule.onNodeWithTag(C.Tag.game_player_hp_decrease).performClick()

    scrollToPlayerItem(C.Tag.gamePlayerStatRoll("stat-agility")).performClick()
    composeTestRule.waitForIdle()
    assertEquals(emptyList<Pair<Int, Int>>(), openedDice)
    composeTestRule.runOnIdle { screenInstance.value++ }
    composeTestRule.waitForIdle()

    pendingSave.complete(Result.success(Unit))
    composeTestRule.waitForIdle()
    assertEquals(listOf(1 to AGILITY_MODIFIER), openedDice)
  }

  @Test
  fun eachStatRollsWithItsValueRoundedDownWithinTheDiceLimits() {
    val viewModel = FakeGamePlayerViewModel(stateWithStats(STAT_MODIFIERS.map { it.first }))
    val openedModifiers = mutableListOf<Int>()
    setContent(viewModel, onOpenDice = { openedModifiers += it })
    val context = ApplicationProvider.getApplicationContext<Context>()

    STAT_MODIFIERS.forEach { (stat, modifier) ->
      scrollToPlayerItem(C.Tag.gamePlayerStatRoll(stat.statID))
          .assertTextEquals(context.getString(R.string.game_player_roll, formatModifier(modifier)))
          .performClick()
      composeTestRule.waitForIdle()
    }

    assertEquals(STAT_MODIFIERS.map { it.second }, openedModifiers)
  }

  @Test
  fun stayingAfterFailedAutoSavePreservesUnsavedHp() {
    val pendingSave = CompletableDeferred<Result<Unit>>()
    val viewModel = FakeGamePlayerViewModel(pendingSave = pendingSave)
    var backs = 0
    setContent(viewModel, onBack = { backs++ })
    composeTestRule.onNodeWithTag(C.Tag.game_player_hp_decrease).performClick()
    failSaveOnBack(pendingSave)

    composeTestRule.onNodeWithTag(C.Tag.game_player_stay).performClick()

    composeTestRule.onAllNodesWithTag(C.Tag.game_player_leave_error).assertCountEquals(0)
    assertEquals(null, viewModel.uiState.value.navigation)
    assertEquals(0, backs)
    assertEquals(17, viewModel.selectedCharacter().character.hp.current)
    assertEquals(true, viewModel.selectedCharacter().hasUnsavedChanges)
  }

  @Test
  fun confirmingLeaveAfterFailedAutoSaveNavigatesBack() {
    val pendingSave = CompletableDeferred<Result<Unit>>()
    val viewModel = FakeGamePlayerViewModel(pendingSave = pendingSave)
    var backs = 0
    setContent(viewModel, onBack = { backs++ })
    failSaveOnBack(pendingSave)
    assertEquals(0, backs)

    composeTestRule.onNodeWithTag(C.Tag.game_player_leave_anyway).performClick()

    composeTestRule.waitForIdle()
    assertEquals(1, backs)
  }

  @Test
  fun loadingStateShowsProgress() {
    val loadingViewModel =
        FakeGamePlayerViewModel(GamePlayerUiState(groupId = "group-1", isLoading = true))
    setContent(loadingViewModel)
    composeTestRule.onNodeWithTag(C.Tag.game_player_loading).assertIsDisplayed()
  }

  @Test
  fun emptyStateShowsMessage() {
    val emptyViewModel = FakeGamePlayerViewModel(GamePlayerUiState(groupId = "group-1"))
    setContent(emptyViewModel)
    composeTestRule.onNodeWithTag(C.Tag.game_player_empty).assertIsDisplayed()
  }

  @Test
  fun errorWithoutCharacterDisablesWorkspaceAndBackDoesNotSave() {
    val viewModel = FakeGamePlayerViewModel(GamePlayerUiState(error = GamePlayerError.LOAD))
    var backs = 0
    setContent(viewModel, onBack = { backs++ })

    composeTestRule.onNodeWithTag(C.Tag.game_player_error).assertIsDisplayed()
    composeTestRule.onNodeWithText("Unable to load this session.").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.game_player_workspace).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.game_player_back).performClick()

    composeTestRule.waitForIdle()
    assertEquals(0, viewModel.saveCalls)
    assertEquals(1, backs)
  }

  @Test
  fun activitySectionShowsTheGroupFeedBelowTheCharacterSheet() {
    val feed = listOf(ActivityItem("roll", "Mira", "Rolled D20 with modifier 3", "17"))
    setContent(FakeGamePlayerViewModel(initialGameState().copy(activityFeed = feed)))

    composeTestRule.onNodeWithText("Ilyra Vane").assertIsDisplayed()
    scrollToPlayerItem(C.Tag.gameActivity("roll"))
    composeTestRule.onNodeWithText("Mira · Rolled D20 with modifier 3 (17)").assertIsDisplayed()
  }

  @Test
  fun activityFeedErrorKeepsTheCharacterSheetUsable() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val viewModel = FakeGamePlayerViewModel(initialGameState().copy(activityFeedFailed = true))
    setContent(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.game_player_hp_decrease).performClick()
    scrollToPlayerItem(C.Tag.game_activity_error)
        .assertTextEquals(context.getString(R.string.game_activity_error))
    assertEquals(listOf(INITIAL_HP - 1), viewModel.hpUpdates)
  }

  @Test
  fun groupChangeReloadsSession() {
    val viewModel = FakeGamePlayerViewModel()
    val groupId = mutableStateOf("group-1")
    composeTestRule.setContent {
      SampleAppTheme {
        GameScreenPlayer(
            groupId = groupId.value,
            viewModel = viewModel,
            onBack = {},
            onOpenDice = {},
            onOpenGroupWorkspace = {},
            onTabSelected = {},
        )
      }
    }

    assertEquals(listOf("group-1"), viewModel.loadedGroups)
    composeTestRule.runOnIdle { groupId.value = "group-2" }
    composeTestRule.waitForIdle()
    composeTestRule.runOnIdle { groupId.value = "group-3" }
    composeTestRule.waitForIdle()

    assertEquals(listOf("group-1", "group-2", "group-3"), viewModel.loadedGroups)
  }

  private fun failSaveOnBack(pendingSave: CompletableDeferred<Result<Unit>>) {
    composeTestRule.onNodeWithTag(C.Tag.game_player_back).performClick()
    pendingSave.complete(Result.failure(IllegalStateException("raw repository failure")))
    composeTestRule
        .onNodeWithTag(C.Tag.game_player_leave_error)
        .assertIsDisplayed()
        .assertTextEquals("Unable to save this character.")
    composeTestRule.onAllNodesWithText("raw repository failure").assertCountEquals(0)
  }

  /** Scrolls the player sheet to a tagged node, including items outside the composed viewport. */
  private fun scrollToPlayerItem(tag: String): SemanticsNodeInteraction {
    composeTestRule.onNodeWithTag(C.Tag.game_player_list).performScrollToNode(hasTestTag(tag))
    return composeTestRule.onNodeWithTag(tag)
  }

  /** Shows a character with three stats and returns the bounds of their roll buttons, in order. */
  private fun showThreeStatRollsAndReadTheirBounds(): List<DpRect> {
    val stats = STAT_MODIFIERS.take(3).map { it.first }
    setContent(FakeGamePlayerViewModel(stateWithStats(stats)))
    scrollToPlayerItem(C.Tag.gamePlayerStatRoll(stats.first().statID)).assertIsDisplayed()
    return stats.map {
      composeTestRule
          .onNodeWithTag(C.Tag.gamePlayerStatRoll(it.statID))
          .assertIsDisplayed()
          .getUnclippedBoundsInRoot()
    }
  }

  private fun setContent(
      viewModel: FakeGamePlayerViewModel,
      onOpenDice: (Int) -> Unit = {},
      onOpenGroupWorkspace: (String) -> Unit = {},
      onTabSelected: (String) -> Unit = {},
      onBack: () -> Unit = {},
      screenInstance: () -> Int = { 0 },
      onOpenDiceForInstance: (Int, Int) -> Unit = { _, modifier -> onOpenDice(modifier) },
      fontScale: Float? = null,
  ) {
    composeTestRule.setContent {
      val density = LocalDensity.current
      CompositionLocalProvider(
          LocalDensity provides (fontScale?.let { Density(density.density, it) } ?: density)
      ) {
        SampleAppTheme {
          val instance = screenInstance()
          key(instance) {
            GameScreenPlayer(
                groupId = "group-1",
                viewModel = viewModel,
                onBack = onBack,
                onOpenDice = { onOpenDiceForInstance(instance, it) },
                onOpenGroupWorkspace = onOpenGroupWorkspace,
                onTabSelected = onTabSelected,
            )
          }
        }
      }
    }
  }

  private class FakeGamePlayerViewModel(
      initialState: GamePlayerUiState = initialGameState(),
      private val pendingSave: CompletableDeferred<Result<Unit>>? = null,
  ) : ViewModel(), GamePlayerInterfaceVM {
    override val uiState = MutableStateFlow(initialState)
    val loadedGroups = mutableListOf<String>()
    val hpUpdates = mutableListOf<Int>()
    var saveCalls = 0
      private set

    override fun loadSession(groupId: String) {
      loadedGroups += groupId
    }

    override fun updateCharacterHp(current: Int) {
      hpUpdates += current
      val selected = selectedCharacter()
      if (current < 0 || current > selected.character.hp.max) {
        uiState.value = uiState.value.copy(hpError = GamePlayerError.CURRENT_HP)
      } else {
        val updatedCharacter =
            selected.copy(
                character =
                    selected.character.copy(
                        hp = selected.character.hp.copy(current = current),
                    ),
                hasUnsavedChanges = true,
            )
        uiState.value =
            uiState.value.copy(
                character = updatedCharacter,
                hpError = null,
            )
      }
    }

    override fun saveCharacter() {
      saveCalls++
      uiState.value = uiState.value.copy(isSaving = true, error = null)
    }

    override fun requestNavigation(destination: GamePlayerDestination) {
      if (uiState.value.navigation != null) return
      uiState.value = uiState.value.copy(navigation = GamePlayerNavigation.Saving(destination))
      viewModelScope.launch {
        val failure = pendingSave?.await()?.exceptionOrNull()
        val navigation =
            if (failure == null) GamePlayerNavigation.Ready(destination)
            else GamePlayerNavigation.SaveFailed(destination, GamePlayerError.SAVE)
        uiState.value = uiState.value.copy(navigation = navigation)
      }
    }

    override fun stayOnScreen() {
      uiState.value = uiState.value.copy(navigation = null)
    }

    override fun leaveAnyway() {
      val failed = uiState.value.navigation as GamePlayerNavigation.SaveFailed
      uiState.value =
          uiState.value.copy(navigation = GamePlayerNavigation.Ready(failed.destination))
    }

    override fun consumeNavigation(): GamePlayerDestination? {
      val ready = uiState.value.navigation as? GamePlayerNavigation.Ready ?: return null
      uiState.value = uiState.value.copy(navigation = null)
      return ready.destination
    }

    override fun dismissError() {
      uiState.value = uiState.value.copy(error = null, hpError = null)
    }

    fun selectedCharacter() = requireNotNull(uiState.value.character)

    fun completeSave() {
      uiState.value =
          uiState.value.copy(
              isSaving = false,
              character = selectedCharacter().copy(hasUnsavedChanges = false),
          )
    }

    fun setState(state: GamePlayerUiState) {
      uiState.value = state
    }
  }

  companion object {
    /** Modifier of the Agility stat of [initialGameState], worth 13.0. */
    private const val AGILITY_MODIFIER = 13

    /** Current HP of the character of [initialGameState]. */
    private const val INITIAL_HP = 18

    /**
     * Stats of the issue's examples (positive, negative, decimal, above the dice limit), plus a
     * negative decimal and one below the limit, each with the modifier its roll button must show
     * and open the dice with.
     */
    private val STAT_MODIFIERS =
        listOf(
            CharacterStat("stat-positive", "Strength", 3.0) to 3,
            CharacterStat("stat-negative", "Charisma", -4.0) to -4,
            CharacterStat("stat-decimal", "Agility", 13.7) to 13,
            CharacterStat("stat-negative-decimal", "Wisdom", -4.5) to -5,
            CharacterStat("stat-above-limit", "Luck", 25.0) to 20,
            CharacterStat("stat-below-limit", "Charm", -25.0) to -20,
        )

    /** [initialGameState] whose character file is changed by [transform]. */
    private fun stateWithCharacter(transform: (CharacterFile) -> CharacterFile): GamePlayerUiState {
      val state = initialGameState()
      val character = requireNotNull(state.character)
      return state.copy(character = character.copy(character = transform(character.character)))
    }

    /** [initialGameState] whose character has [stats] instead of its own. */
    private fun stateWithStats(stats: List<CharacterStat>) = stateWithCharacter {
      it.copy(stats = stats)
    }

    /** [initialGameState] whose character has [current] out of [max] HP. */
    private fun stateWithHp(current: Int, max: Int) = stateWithCharacter {
      it.copy(hp = CharacterHealthPoints(current, max))
    }

    private fun initialGameState(): GamePlayerUiState {
      val character =
          SessionCharacter(
              file = JDRFile(id = "character-1", name = "Ilyra Vane"),
              character =
                  CharacterFile(
                      name = "Ilyra Vane",
                      stats = listOf(CharacterStat("stat-agility", "Agility", 13.0)),
                      actions =
                          listOf(
                              CharacterAction(
                                  "action-quickstep",
                                  "Quickstep",
                                  "Move with sudden speed.",
                              )
                          ),
                      hp = CharacterHealthPoints(current = INITIAL_HP, max = 24),
                  ),
          )
      return GamePlayerUiState(
          groupId = "group-1",
          character = character,
      )
    }
  }
}
