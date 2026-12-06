// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.game.gm

import com.github.se.jdrnexus.model.filerepresentation.CharacterFile
import com.github.se.jdrnexus.model.filerepresentation.CharacterHealthPoints
import com.github.se.jdrnexus.model.game.GameCombatNPC
import com.github.se.jdrnexus.model.game.GameSessionSnapshot
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.Placement
import com.github.se.jdrnexus.ui.game.gm.GameViewModelGMViewModel.Companion.ENEMY_SHEET_NOT_FOUND_ERROR
import com.github.se.jdrnexus.ui.game.gm.GameViewModelGMViewModel.Companion.GROUP_NOT_FOUND_ERROR
import com.github.se.jdrnexus.ui.game.gm.GameViewModelGMViewModel.Companion.PLAYER_ALREADY_IN_COMBAT_ERROR
import com.github.se.jdrnexus.ui.game.gm.GameViewModelGMViewModel.Companion.PLAYER_SHEET_NOT_FOUND_ERROR
import com.github.se.jdrnexus.ui.game.gm.GameViewModelGMViewModel.Companion.UNREADABLE_SHEET_ERROR
import com.github.se.jdrnexus.utils.FakeConnectivityRepository
import com.github.se.jdrnexus.utils.FakeGameSessionRepository
import com.github.se.jdrnexus.utils.GroupFilesWorkspaceRepository
import com.github.se.jdrnexus.utils.MainDispatcherRule
import com.github.se.jdrnexus.utils.NavigationGroupRepository
import com.github.se.jdrnexus.utils.groupCharacterSheet
import com.github.se.jdrnexus.utils.groupFile
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The combat of the GM ViewModel built from the group's character sheets. */
// Robolectric provides the real org.json implementation used by JDRFileJsonCodec.
@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
class GameGMViewModelCombatSheetsTest {
  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  private val group =
      CampaignGroup(
          id = GROUP_ID,
          gameMasterId = GM_ID,
          participantIds = listOf(GM_ID, ARIA_PLAYER, BORIN_PLAYER),
      )
  private val goblin =
      CharacterFile("Goblin", emptyList(), emptyList(), CharacterHealthPoints(7, 7))
  private val ariaSheet =
      groupCharacterSheet("aria-sheet", GROUP_ID, ARIA_PLAYER, character("Aria"))
  private val borinSheet =
      groupCharacterSheet("borin-sheet", GROUP_ID, BORIN_PLAYER, character("Borin"))
  private val goblinSheet =
      groupCharacterSheet("goblin-sheet", GROUP_ID, GM_ID, goblin, isHidden = true)

  private val sessions = FakeGameSessionRepository()
  private val workspace = GroupFilesWorkspaceRepository(listOf(ariaSheet, borinSheet, goblinSheet))

  @Test
  fun theGroupSheetsAreSplitIntoPlayerCharactersAndEnemyTemplatesSortedByName() = runTest {
    workspace.files.value =
        listOf(
            borinSheet,
            ariaSheet,
            goblinSheet,
            // Lowercase: the order ignores case, so it still comes before "Goblin".
            groupCharacterSheet("bandit-sheet", GROUP_ID, GM_ID, character("bandit")),
            // A sheet of someone who left the group, and a text: neither can join the combat.
            groupCharacterSheet("former-sheet", GROUP_ID, "former-player", character("Former")),
            groupFile("lore", GROUP_ID, ownerId = GM_ID, type = DocumentType.TEXT),
        )

    val state = createViewModel().also { advanceUntilIdle() }.uiState.value

    assertEquals(
        listOf("aria-sheet" to ARIA_PLAYER, "borin-sheet" to BORIN_PLAYER),
        state.playerSheets.map { it.sheetId to it.ownerId },
    )
    assertEquals(listOf("bandit", "Goblin"), state.enemySheets.map { it.name })
    assertEquals(goblin, state.enemySheets.last().character)
    assertFalse(state.isLoading)
  }

  @Test
  fun sheetsInNestedAndHiddenFoldersAreListed() = runTest {
    workspace.files.value =
        listOf(
            groupFile("monsters", GROUP_ID, ownerId = GM_ID, type = DocumentType.FOLDER),
            groupFile(
                "secret",
                GROUP_ID,
                ownerId = GM_ID,
                folderId = "monsters",
                type = DocumentType.FOLDER,
                isHidden = true,
            ),
            goblinSheet.copy(
                placements = mapOf(GROUP_ID to Placement(folderId = "secret", isHidden = true))
            ),
            ariaSheet.copy(placements = mapOf(GROUP_ID to Placement(folderId = "monsters"))),
        )

    val state = createViewModel().also { advanceUntilIdle() }.uiState.value

    assertEquals(listOf("aria-sheet"), state.playerSheets.map { it.sheetId })
    assertEquals(listOf("goblin-sheet"), state.enemySheets.map { it.sheetId })
  }

  @Test
  fun anUnreadableSheetIsListedByItsFileNameWithoutContent() = runTest {
    workspace.files.value =
        listOf(
            groupFile(
                "broken",
                GROUP_ID,
                ownerId = GM_ID,
                type = DocumentType.CHARACTER,
                name = "Broken sheet",
                content = "not a sheet",
            )
        )

    val state = createViewModel().also { advanceUntilIdle() }.uiState.value

    assertEquals(listOf(CombatSheet("broken", GM_ID, "Broken sheet", null)), state.enemySheets)
  }

  @Test
  fun aSheetLoadFailureIsReportedAndLoadingFinishes() = runTest {
    workspace.failure = IllegalStateException("Workspace offline")

    val state = createViewModel().also { advanceUntilIdle() }.uiState.value

    assertEquals("Workspace offline", state.error)
    assertFalse(state.isLoading)
  }

  @Test
  fun theScreenKeepsLoadingUntilTheSheetsArrive() = runTest {
    workspace.files.value = null
    val viewModel = createViewModel()
    advanceUntilIdle()
    val loadingWithoutSheets = viewModel.uiState.value.isLoading

    workspace.files.value = listOf(ariaSheet)
    advanceUntilIdle()

    assertTrue(loadingWithoutSheets)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  @Test
  fun aSheetPlacedInTheGroupDuringTheSessionIsOffered() = runTest {
    val viewModel = createViewModel()
    advanceUntilIdle()

    val orcSheet = groupCharacterSheet("orc-sheet", GROUP_ID, GM_ID, character("Orc"))
    workspace.files.value = workspace.files.value.orEmpty() + orcSheet
    advanceUntilIdle()

    assertEquals(listOf("Goblin", "Orc"), viewModel.uiState.value.enemySheets.map { it.name })
  }

  @Test
  fun sheetNamesAreTrimmedAndABlankNameShowsTheFileName() = runTest {
    workspace.files.value =
        listOf(
            groupCharacterSheet("orc-sheet", GROUP_ID, GM_ID, character("  Orc  ")),
            groupCharacterSheet("unnamed", GROUP_ID, GM_ID, character("   ")),
        )

    val state = createViewModel().also { advanceUntilIdle() }.uiState.value

    assertEquals(listOf("Orc", "unnamed.sheet"), state.enemySheets.map { it.name })
  }

  @Test
  fun aMissingGroupIsReportedWithoutSheets() = runTest {
    val viewModel =
        GameViewModelGMViewModel(
            sessions,
            workspace,
            NavigationGroupRepository(group.copy(id = "other-group")),
            GROUP_ID,
            FakeConnectivityRepository(),
        )
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(GROUP_NOT_FOUND_ERROR, state.error)
    assertEquals(emptyList<CombatSheet>(), state.playerSheets + state.enemySheets)
  }

  @Test
  fun theExampleCombatBuiltFromSheetsIsInTurnOrder() = runTest {
    val viewModel = createViewModel()
    advanceUntilIdle()

    viewModel.addPlayerCombatant("aria-sheet", 17)
    viewModel.addEnemyFromSheet("goblin-sheet", 14)
    viewModel.addPlayerCombatant("borin-sheet", 12)
    viewModel.addEnemyFromSheet("goblin-sheet", 14)
    viewModel.startCombat()
    advanceUntilIdle()

    // How turns then follow this order is covered by GameGMViewModelCombatTest.
    val combatants = viewModel.uiState.value.combatants
    assertEquals(listOf("Aria", "Goblin", "Goblin", "Borin"), combatants.map { it.name })
    assertEquals(listOf(17, 14, 14, 12), combatants.map { it.initiative })
    // The first goblin added goes first: the session keeps the order of addition.
    val savedGoblins = sessions.session.value.combatants.filterIsInstance<GameCombatNPC>()
    assertEquals(savedGoblins.map { it.id }, combatants.filterIsInstance<CombatNPC>().map { it.id })
    assertEquals("Aria" to 1, currentName(viewModel) to viewModel.uiState.value.currentRound)
  }

  @Test
  fun aPlayerCharacterReferencesItsSheetAndOwner() = runTest {
    val viewModel = createViewModel()
    advanceUntilIdle()

    viewModel.addPlayerCombatant("aria-sheet", 17)
    advanceUntilIdle()

    val aria = viewModel.uiState.value.combatants.single() as PlayerCombatant
    assertEquals(
        PlayerCombatant(aria.id, "aria-sheet", ARIA_PLAYER, "Aria", 17),
        aria,
    )
  }

  @Test
  fun aPlayerCharacterAlreadyInTheCombatIsRejected() = runTest {
    val viewModel = createViewModel()
    advanceUntilIdle()

    viewModel.addPlayerCombatant("aria-sheet", 17)
    viewModel.addPlayerCombatant("aria-sheet", 5)
    advanceUntilIdle()

    assertEquals(PLAYER_ALREADY_IN_COMBAT_ERROR, viewModel.uiState.value.error)
    assertEquals(listOf(17), viewModel.uiState.value.combatants.map { it.initiative })
    assertEquals(1, sessions.savedSessions.size)
  }

  @Test
  fun sheetsOfTheWrongKindOrOutsideTheGroupAreRejected() = runTest {
    val viewModel = createViewModel()
    advanceUntilIdle()

    // The GM's goblin is not a player character, and Aria's sheet is not an enemy template.
    viewModel.addPlayerCombatant("goblin-sheet", 3)
    advanceUntilIdle()
    val asPlayer = viewModel.uiState.value.error
    viewModel.addEnemyFromSheet("aria-sheet", 3)
    advanceUntilIdle()
    val asEnemy = viewModel.uiState.value.error

    assertEquals(
        listOf(PLAYER_SHEET_NOT_FOUND_ERROR, ENEMY_SHEET_NOT_FOUND_ERROR),
        listOf(asPlayer, asEnemy),
    )
    assertEquals(0, sessions.sessionWriteAttempts)
  }

  @Test
  fun anUnreadableEnemySheetIsReportedAndNotAdded() = runTest {
    workspace.files.value =
        listOf(
            groupFile(
                "broken",
                GROUP_ID,
                ownerId = GM_ID,
                type = DocumentType.CHARACTER,
                content = "not a sheet",
            )
        )
    val viewModel = createViewModel()
    advanceUntilIdle()

    viewModel.addEnemyFromSheet("broken", 10)
    advanceUntilIdle()

    assertEquals(UNREADABLE_SHEET_ERROR, viewModel.uiState.value.error)
    assertEquals(emptyList<Combatant>(), viewModel.uiState.value.combatants)
  }

  @Test
  fun eachEnemyCopyOfTheSameSheetHasItsOwnHp() = runTest {
    val viewModel = createViewModel()
    advanceUntilIdle()
    viewModel.addEnemyFromSheet("goblin-sheet", 14)
    viewModel.addEnemyFromSheet("goblin-sheet", 9)
    advanceUntilIdle()
    val firstCopy = viewModel.uiState.value.combatants.first().id

    viewModel.updateEnemyHP(firstCopy, -5)
    advanceUntilIdle()

    val enemies = viewModel.uiState.value.combatants.filterIsInstance<CombatNPC>()
    assertEquals(listOf(2, 7), enemies.map { it.hp })
    assertEquals(listOf("goblin-sheet", "goblin-sheet"), enemies.map { it.sourceSheetId })
  }

  @Test
  fun aSessionSavedBeforeCombatantsShowsItsEnemiesAndAcceptsNewOnes() = runTest {
    sessions.session.value =
        GameSessionSnapshot(
            combatants = listOf(GameCombatNPC("typed-goblin", goblin, 0)),
            isCombatActive = true,
            currentRound = 3,
        )
    val viewModel = createViewModel()
    advanceUntilIdle()

    viewModel.addPlayerCombatant("aria-sheet", 17)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(listOf("Aria", "Goblin"), state.combatants.map { it.name })
    // The old combat had no turn marker: the first combatant of the new order takes the turn.
    assertEquals("Aria" to 3, currentName(viewModel) to state.currentRound)
  }

  private fun currentName(viewModel: GameViewModelGMViewModel): String? {
    val state = viewModel.uiState.value
    return state.combatants.find { it.id == state.currentCombatantId }?.name
  }

  private fun createViewModel() =
      GameViewModelGMViewModel(
          sessions,
          workspace,
          NavigationGroupRepository(group),
          GROUP_ID,
          FakeConnectivityRepository(),
      )

  private fun character(name: String) = goblin.copy(name = name)

  private companion object {
    const val GROUP_ID = "group"
    const val GM_ID = "gm"
    const val ARIA_PLAYER = "aria-player"
    const val BORIN_PLAYER = "borin-player"
  }
}
