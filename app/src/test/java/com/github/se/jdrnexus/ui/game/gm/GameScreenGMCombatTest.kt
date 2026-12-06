// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.game.gm

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.filerepresentation.CharacterFile
import com.github.se.jdrnexus.model.filerepresentation.CharacterHealthPoints
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Covers the combat section of the Game Master screen and its dialogs. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h1600dp")
class GameScreenGMCombatTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val calls = mutableListOf<String>()

  private companion object {
    const val ARIA_PLAYER = "aria-player"
    const val BORIN_PLAYER = "borin-player"
    const val GM_ID = "gm"
    // The combat card follows the header in the dashboard list.
    const val COMBAT_ITEM = 1

    fun sheetCharacter(name: String, hp: Int = 7, maxHp: Int = 7) =
        CharacterFile(name, emptyList(), emptyList(), CharacterHealthPoints(hp, maxHp))

    // The example of #304: Aria 17, Goblin 1: 14, Goblin 2: 14, Borin 12, in turn order.
    val ARIA = PlayerCombatant("aria", "aria-sheet", ARIA_PLAYER, "Aria", 17)
    val GOBLIN_1 = CombatNPC("goblin-1", sheetCharacter("Goblin", 5, 7), 14, "goblin-sheet")
    val GOBLIN_2 = CombatNPC("goblin-2", sheetCharacter("Goblin", 7, 7), 14, "goblin-sheet")
    val BORIN = PlayerCombatant("borin", "borin-sheet", BORIN_PLAYER, "Borin", 12)

    val ARIA_SHEET = CombatSheet("aria-sheet", ARIA_PLAYER, "Aria", sheetCharacter("Aria"))
    val BORIN_SHEET = CombatSheet("borin-sheet", BORIN_PLAYER, "Borin", sheetCharacter("Borin"))
    val GOBLIN_SHEET = CombatSheet("goblin-sheet", GM_ID, "Goblin", sheetCharacter("Goblin"))
    val BROKEN_SHEET = CombatSheet("broken-sheet", GM_ID, "Broken sheet", null)

    val SHEETS =
        GameViewModelGMUiState(
            playerSheets = listOf(ARIA_SHEET, BORIN_SHEET),
            enemySheets = listOf(BROKEN_SHEET, GOBLIN_SHEET),
        )

    val EXAMPLE_COMBAT =
        SHEETS.copy(
            combatants = listOf(ARIA, GOBLIN_1, GOBLIN_2, BORIN),
            currentCombatantId = GOBLIN_1.id,
            isCombatActive = true,
            currentRound = 2,
        )
  }

  // ==================== Combat list ====================

  @Test
  fun combatantsAreShownInTurnOrderWithTheCurrentOneHighlighted() {
    setContent(EXAMPLE_COMBAT)

    val ids = listOf(ARIA, GOBLIN_1, GOBLIN_2, BORIN).map { it.id }
    val shownOrder = ids.sortedBy { row(it).getUnclippedBoundsInRoot().top.value }
    assertEquals(ids, shownOrder)
    initiative(ARIA.id).assertTextEquals("17")
    initiative(GOBLIN_1.id).assertTextEquals("14")
    initiative(BORIN.id).assertTextEquals("12")
    row(GOBLIN_1.id).assertIsSelected()
    listOf(ARIA, GOBLIN_2, BORIN).forEach { row(it.id).assertIsNotSelected() }
    composeTestRule
        .onNode(
            hasText("Current turn") and
                hasAnyAncestor(hasTestTag(C.Tag.gameGmCombatant(GOBLIN_1.id)))
        )
        .assertIsDisplayed()
    composeTestRule.onNodeWithText("Round 2").assertIsDisplayed()
  }

  @Test
  fun enemiesKeepTheirHpControlsAndPlayerCharactersShowOnlyNameAndInitiative() {
    setContent(EXAMPLE_COMBAT)

    tag(C.Tag.gameGmEnemyDecrease(GOBLIN_1.id)).performScrollTo().performClick()
    tag(C.Tag.gameGmEnemyIncrease(GOBLIN_1.id)).performClick()
    // Goblin 2 has full HP, so it cannot be healed.
    tag(C.Tag.gameGmEnemyIncrease(GOBLIN_2.id)).assertIsNotEnabled()

    assertEquals(listOf("hp(goblin-1, -1)", "hp(goblin-1, 1)"), calls)
    composeTestRule
        .onNode(
            hasText("Player character") and
                hasAnyAncestor(hasTestTag(C.Tag.gameGmCombatant(BORIN.id)))
        )
        .assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.gameGmEnemyIncrease(ARIA.id)).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.gameGmEnemyDecrease(BORIN.id)).assertCountEquals(0)
  }

  @Test
  fun removingTheCurrentCombatantSendsItsId() {
    setContent(EXAMPLE_COMBAT)

    tag(C.Tag.gameGmCombatantRemove(GOBLIN_1.id)).performScrollTo().performClick()

    assertEquals(listOf("remove(goblin-1)"), calls)
  }

  @Test
  fun anEmptyCombatSaysHowToAddCombatants() {
    setContent(SHEETS.copy(isCombatActive = true))

    tag(C.Tag.game_gm_empty_combat)
        .assertTextEquals("No combatants yet. Add them from the group's character sheets.")
  }

  // ==================== Next turn ====================

  @Test
  fun nextTurnPassesTheTurnOnce() {
    setContent(EXAMPLE_COMBAT)

    tag(C.Tag.game_gm_next_turn).assertTextEquals("Next turn").assertIsEnabled().performClick()

    assertEquals(listOf("nextTurn"), calls)
  }

  @Test
  fun nextTurnIsDisabledWhileThePreviousTurnChangeIsSaved() {
    setContent(EXAMPLE_COMBAT.copy(isAdvancingTurn = true))

    tag(C.Tag.game_gm_next_turn).assertIsNotEnabled().performClick()

    assertEquals(emptyList<String>(), calls)
  }

  @Test
  fun nextTurnIsDisabledInACombatWithoutCombatants() {
    setContent(SHEETS.copy(isCombatActive = true))

    tag(C.Tag.game_gm_next_turn).assertIsNotEnabled()
  }

  @Test
  fun anInactiveCombatOffersStartInsteadOfNextTurn() {
    setContent(EXAMPLE_COMBAT.copy(isCombatActive = false, currentCombatantId = null))

    tag(C.Tag.game_gm_start_combat).performClick()
    composeTestRule.onAllNodesWithTag(C.Tag.game_gm_next_turn).assertCountEquals(0)

    assertEquals(listOf("startCombat"), calls)
  }

  @Test
  fun startCombatIsDisabledWhileTheCombatChangeIsSaved() {
    setContent(
        EXAMPLE_COMBAT.copy(
            isCombatActive = false,
            currentCombatantId = null,
            isChangingCombat = true,
        )
    )

    tag(C.Tag.game_gm_start_combat).assertIsNotEnabled().performClick()

    assertEquals(emptyList<String>(), calls)
  }

  @Test
  fun endCombatEndsTheCombatOnce() {
    setContent(EXAMPLE_COMBAT)

    tag(C.Tag.game_gm_end_combat).assertIsEnabled().performClick()

    assertEquals(listOf("endCombat"), calls)
  }

  @Test
  fun endCombatIsDisabledWhileTheCombatChangeIsSaved() {
    setContent(EXAMPLE_COMBAT.copy(isChangingCombat = true))

    tag(C.Tag.game_gm_end_combat).assertIsNotEnabled().performClick()

    assertEquals(emptyList<String>(), calls)
  }

  // ==================== Add combatant ====================

  @Test
  fun addingAPlayerCharacterSendsItsSheetAndInitiative() {
    setContent(SHEETS)

    openAddDialog()
    sheet(C.Tag.gameGmPlayerSheet(ARIA_SHEET.sheetId)).performClick()
    tag(C.Tag.game_gm_initiative_field).performTextInput("17")
    tag(C.Tag.game_gm_add_combatant_confirm).performClick()

    assertEquals(listOf("addPlayer(aria-sheet, 17)"), calls)
    composeTestRule.onAllNodesWithTag(C.Tag.game_gm_add_combatant_dialog).assertCountEquals(0)
  }

  @Test
  fun addingAnEnemySendsTheGameMastersSheetAndInitiative() {
    setContent(SHEETS)

    openAddDialog()
    sheet(C.Tag.gameGmEnemySheet(GOBLIN_SHEET.sheetId)).performClick()
    tag(C.Tag.game_gm_initiative_field).performTextInput("-2")
    tag(C.Tag.game_gm_add_combatant_confirm).performClick()

    assertEquals(listOf("addEnemy(goblin-sheet, -2)"), calls)
  }

  @Test
  fun theSameEnemySheetCanBeAddedTwice() {
    setContent(SHEETS.copy(combatants = listOf(GOBLIN_1)))

    repeat(2) {
      openAddDialog()
      sheet(C.Tag.gameGmEnemySheet(GOBLIN_SHEET.sheetId)).assertIsEnabled().performClick()
      tag(C.Tag.game_gm_initiative_field).performTextInput("14")
      tag(C.Tag.game_gm_add_combatant_confirm).performClick()
    }

    assertEquals(listOf("addEnemy(goblin-sheet, 14)", "addEnemy(goblin-sheet, 14)"), calls)
  }

  @Test
  fun aPlayerAlreadyInTheCombatAndAnUnreadableSheetCannotBePicked() {
    setContent(SHEETS.copy(combatants = listOf(ARIA)))

    openAddDialog()

    sheet(C.Tag.gameGmPlayerSheet(ARIA_SHEET.sheetId))
        .assertIsNotEnabled()
        .assertTextContains("Already in the combat")
    sheet(C.Tag.gameGmPlayerSheet(BORIN_SHEET.sheetId)).assertIsEnabled()
    sheet(C.Tag.gameGmEnemySheet(BROKEN_SHEET.sheetId))
        .assertIsNotEnabled()
        .assertTextContains("This sheet cannot be read")
  }

  @Test
  fun addIsEnabledOnlyWithASheetAndAWholeNumberInitiative() {
    setContent(SHEETS)

    openAddDialog()
    confirmAdd().assertIsNotEnabled()
    tag(C.Tag.game_gm_initiative_field).performTextInput("12")
    confirmAdd().assertIsNotEnabled()
    sheet(C.Tag.gameGmPlayerSheet(BORIN_SHEET.sheetId)).performClick()
    confirmAdd().assertIsEnabled()
    tag(C.Tag.game_gm_initiative_field).performTextReplacement("1.5")

    confirmAdd().assertIsNotEnabled()
    composeTestRule
        .onNodeWithText("Type a whole number.", useUnmergedTree = true)
        .assertIsDisplayed()
    assertEquals(emptyList<String>(), calls)
  }

  @Test
  fun aGroupWithoutSheetsSaysToShareOrCreateSheets() {
    setContent(GameViewModelGMUiState())

    openAddDialog()

    tag(C.Tag.game_gm_no_sheets)
        .assertTextEquals(
            "This group has no character sheet yet. Share or create sheets in the group " +
                "workspace to add them to the combat."
        )
    composeTestRule.onAllNodesWithTag(C.Tag.game_gm_add_combatant_confirm).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.game_gm_initiative_field).assertCountEquals(0)
  }

  @Test
  fun addCombatantIsDisabledWhileTheSheetsAreLoading() {
    setContent(SHEETS.copy(isLoading = true))

    tag(C.Tag.game_gm_list).performScrollToIndex(COMBAT_ITEM)
    tag(C.Tag.game_gm_add_combatant).assertIsNotEnabled().performClick()

    composeTestRule.onAllNodesWithTag(C.Tag.game_gm_add_combatant_dialog).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.game_gm_no_sheets).assertCountEquals(0)
  }

  @Test
  fun cancellingTheAddDialogAddsNobody() {
    setContent(SHEETS)

    openAddDialog()
    sheet(C.Tag.gameGmPlayerSheet(ARIA_SHEET.sheetId)).performClick()
    tag(C.Tag.game_gm_initiative_field).performTextInput("17")
    composeTestRule.onNodeWithText("Cancel").performClick()

    composeTestRule.onAllNodesWithTag(C.Tag.game_gm_add_combatant_dialog).assertCountEquals(0)
    assertEquals(emptyList<String>(), calls)
  }

  // ==================== Change initiative ====================

  @Test
  fun changingAnInitiativeStartsFromTheCurrentOneAndSendsTheNewValue() {
    setContent(EXAMPLE_COMBAT)

    tag(C.Tag.gameGmCombatantEditInitiative(BORIN.id)).performScrollTo().performClick()
    tag(C.Tag.game_gm_initiative_field).assertTextContains("12")
    tag(C.Tag.game_gm_initiative_field).performTextReplacement("20")
    tag(C.Tag.game_gm_initiative_save).performClick()

    assertEquals(listOf("initiative(borin, 20)"), calls)
    composeTestRule.onAllNodesWithTag(C.Tag.game_gm_initiative_dialog).assertCountEquals(0)
  }

  @Test
  fun anInitiativeThatIsNotAWholeNumberCannotBeSaved() {
    setContent(EXAMPLE_COMBAT)

    tag(C.Tag.gameGmCombatantEditInitiative(ARIA.id)).performScrollTo().performClick()
    tag(C.Tag.game_gm_initiative_field).performTextReplacement("abc")

    tag(C.Tag.game_gm_initiative_save).assertIsNotEnabled()
    assertEquals(emptyList<String>(), calls)
  }

  // ==================== Rotation and landscape ====================

  @Test
  fun theAddDialogAndItsChoiceSurviveARotation() {
    val restorationTester = StateRestorationTester(composeTestRule)
    restorationTester.setContent { Screen(SHEETS) }
    openAddDialog()
    sheet(C.Tag.gameGmEnemySheet(GOBLIN_SHEET.sheetId)).performClick()
    tag(C.Tag.game_gm_initiative_field).performTextInput("14")

    restorationTester.emulateSavedInstanceStateRestore()

    sheet(C.Tag.gameGmEnemySheet(GOBLIN_SHEET.sheetId)).assertIsSelected()
    tag(C.Tag.game_gm_initiative_field).assertTextContains("14")
    confirmAdd().performClick()
    assertEquals(listOf("addEnemy(goblin-sheet, 14)"), calls)
  }

  @Test
  fun theInitiativeDialogAndItsTypedValueSurviveARotation() {
    val restorationTester = StateRestorationTester(composeTestRule)
    restorationTester.setContent { Screen(EXAMPLE_COMBAT) }
    tag(C.Tag.gameGmCombatantEditInitiative(BORIN.id)).performScrollTo().performClick()
    tag(C.Tag.game_gm_initiative_field).performTextReplacement("9")

    restorationTester.emulateSavedInstanceStateRestore()

    tag(C.Tag.game_gm_initiative_field).assertTextContains("9")
    tag(C.Tag.game_gm_initiative_save).performClick()
    assertEquals(listOf("initiative(borin, 9)"), calls)
  }

  @Test
  fun aLongListOfSheetsScrollsWhileTheInitiativeFieldAndActionsStayOnScreen() {
    pickTheLastOfManySheets(sheetCount = 40)
  }

  @Test
  fun aLongListOfSheetsStaysInABoxOfAtMost280dp() {
    setContent(SHEETS.copy(enemySheets = manyEnemySheets(40)))

    openAddDialog()

    tag(C.Tag.game_gm_sheet_list).assertHeightIsEqualTo(280.dp)
  }

  @Test
  fun aShortListOfSheetsTakesOnlyTheHeightItNeeds() {
    setContent(SHEETS.copy(playerSheets = emptyList(), enemySheets = manyEnemySheets(1)))

    openAddDialog()

    val height = tag(C.Tag.game_gm_sheet_list).getUnclippedBoundsInRoot().height
    assertTrue("The list is $height tall", height < 280.dp)
  }

  @Test
  @Config(qualifiers = "w891dp-h411dp")
  fun aLongListOfSheetsScrollsWhileTheInitiativeFieldAndActionsStayOnScreenInLandscape() {
    pickTheLastOfManySheets(sheetCount = 12)
  }

  // ==================== Helpers ====================

  private fun setContent(uiState: GameViewModelGMUiState) {
    composeTestRule.setContent { Screen(uiState) }
  }

  /** The GM screen with its dialogs inline, recording each combat action in [calls]. */
  @Composable
  private fun Screen(uiState: GameViewModelGMUiState) {
    SampleAppTheme(darkTheme = false) {
      GameScreenGMContent(
          uiState = uiState,
          onAddPlayerCombatant = { id, initiative -> calls += "addPlayer($id, $initiative)" },
          onAddEnemyFromSheet = { id, initiative -> calls += "addEnemy($id, $initiative)" },
          onUpdateInitiative = { id, initiative -> calls += "initiative($id, $initiative)" },
          onRemoveCombatant = { calls += "remove($it)" },
          onUpdateEnemyHp = { id, change -> calls += "hp($id, $change)" },
          onStartCombat = { calls += "startCombat" },
          onNextTurn = { calls += "nextTurn" },
          onEndCombat = { calls += "endCombat" },
          renderDialogsAsWindow = false,
      )
    }
  }

  /**
   * Opens the add dialog with [sheetCount] enemy sheets, scrolls the sheet list to the last one and
   * adds it, checking that the initiative field and the Add button never leave the screen.
   */
  private fun pickTheLastOfManySheets(sheetCount: Int) {
    setContent(SHEETS.copy(enemySheets = manyEnemySheets(sheetCount)))
    openAddDialog()
    tag(C.Tag.game_gm_initiative_field).assertIsDisplayed()

    sheet(C.Tag.gameGmEnemySheet("enemy-$sheetCount")).assertIsDisplayed().performClick()
    tag(C.Tag.game_gm_initiative_field).assertIsDisplayed().performTextInput("3")
    confirmAdd().assertIsDisplayed().performClick()

    assertEquals(listOf("addEnemy(enemy-$sheetCount, 3)"), calls)
  }

  /** [count] readable enemy sheets of the GM, "enemy-1" to "enemy-[count]". */
  private fun manyEnemySheets(count: Int) =
      (1..count).map { CombatSheet("enemy-$it", GM_ID, "Enemy $it", sheetCharacter("Enemy $it")) }

  private fun openAddDialog() {
    // Aligns the combat card to the top, so the button is clear of the dice FAB on any screen.
    tag(C.Tag.game_gm_list).performScrollToIndex(COMBAT_ITEM)
    tag(C.Tag.game_gm_add_combatant).performClick()
    tag(C.Tag.game_gm_add_combatant_dialog).assertIsDisplayed()
  }

  private fun tag(tag: String) = composeTestRule.onNodeWithTag(tag)

  /** Scrolls the lazy list of the add-combatant dialog to the sheet tagged [sheetTag]. */
  private fun sheet(sheetTag: String) =
      tag(C.Tag.game_gm_sheet_list).performScrollToNode(hasTestTag(sheetTag)).let { tag(sheetTag) }

  private fun row(id: String) = tag(C.Tag.gameGmCombatant(id))

  private fun initiative(id: String) = tag(C.Tag.gameGmCombatantInitiative(id))

  private fun confirmAdd() = tag(C.Tag.game_gm_add_combatant_confirm)
}
