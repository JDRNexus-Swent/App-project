// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <noreply@openai.com>
package com.github.se.jdrnexus.ui.game

import com.github.se.jdrnexus.codec.JDRFileJsonCodec
import com.github.se.jdrnexus.model.filerepresentation.CharacterAction
import com.github.se.jdrnexus.model.filerepresentation.CharacterFile
import com.github.se.jdrnexus.model.filerepresentation.CharacterHealthPoints
import com.github.se.jdrnexus.model.filerepresentation.CharacterStat
import com.github.se.jdrnexus.model.gameManagement.GameCombatNPC
import com.github.se.jdrnexus.model.gameManagement.GameCombatant
import com.github.se.jdrnexus.model.gameManagement.GamePlayerCombatant
import com.github.se.jdrnexus.model.gameManagement.GameSessionRepository
import com.github.se.jdrnexus.model.gameManagement.GameSessionSnapshot
import com.github.se.jdrnexus.model.gameManagement.withCombatEnded
import com.github.se.jdrnexus.model.personalSpace.CampaignGroup
import com.github.se.jdrnexus.model.personalSpace.DocumentType
import com.github.se.jdrnexus.model.personalSpace.FileEdit
import com.github.se.jdrnexus.model.personalSpace.GroupRepository
import com.github.se.jdrnexus.model.personalSpace.JDRFile
import com.github.se.jdrnexus.model.personalSpace.Placement
import com.github.se.jdrnexus.model.personalSpace.WorkspaceRepository
import com.github.se.jdrnexus.model.repository.AuthError
import com.github.se.jdrnexus.model.repository.AuthRepository
import com.github.se.jdrnexus.model.repository.AuthResult
import com.github.se.jdrnexus.model.repository.AuthUser
import com.github.se.jdrnexus.ui.game.GamePlayerViewModel.Companion.CHARACTER_REQUIRED_ERROR
import com.github.se.jdrnexus.ui.game.GamePlayerViewModel.Companion.CURRENT_HP_ERROR
import com.github.se.jdrnexus.ui.game.GamePlayerViewModel.Companion.CURRENT_HP_EXCEEDS_MAX_ERROR
import com.github.se.jdrnexus.ui.game.GamePlayerViewModel.Companion.GROUP_NOT_FOUND_ERROR
import com.github.se.jdrnexus.ui.game.GamePlayerViewModel.Companion.LOAD_ERROR
import com.github.se.jdrnexus.ui.game.GamePlayerViewModel.Companion.SAVE_ERROR
import com.github.se.jdrnexus.ui.game.GamePlayerViewModel.Companion.SIGNED_OUT_ERROR
import com.github.se.jdrnexus.utils.MainDispatcherRule
import com.github.se.jdrnexus.utils.NavigationGameSessionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

// Robolectric provides the real org.json implementation used by JDRFileJsonCodec.
@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
class GamePlayerViewModelTest {
  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  private val player = AuthUser("player", null, null)
  private val group = CampaignGroup(id = "group", gameMasterId = "gm")

  private val hero =
      CharacterFile(
          name = "Hero",
          stats = listOf(CharacterStat("strength", "Strength", 16.0)),
          actions = listOf(CharacterAction("slash", "Slash", "Hit")),
          hp = CharacterHealthPoints(current = 10, max = 20),
      )
  private val villain = hero.copy(name = "Villain")

  private fun characterFile(
      id: String,
      ownerId: String,
      character: CharacterFile = hero,
      folderId: String = group.id,
      isHidden: Boolean = false,
  ) =
      JDRFile(
          id = id,
          ownerId = ownerId,
          type = DocumentType.CHARACTER,
          content = JDRFileJsonCodec.serializeCharacter(character),
          sharedGroupsIds = listOf(group.id),
          placements = mapOf(group.id to Placement(folderId, isHidden)),
      )

  private fun folder(id: String, isHidden: Boolean = false) =
      JDRFile(
          id = id,
          ownerId = group.gameMasterId,
          type = DocumentType.FOLDER,
          sharedGroupsIds = listOf(group.id),
          placements = mapOf(group.id to Placement(group.id, isHidden)),
      )

  private fun createViewModel(
      workspace: FakeWorkspaceRepository,
      groups: FakeGroupRepository = FakeGroupRepository(group),
      auth: FakeAuthRepository = FakeAuthRepository(player),
      session: GameSessionRepository = NavigationGameSessionRepository(),
  ) = GamePlayerViewModel(workspace, groups, auth, session)

  private fun ownSheetSession(
      session: GameSessionRepository = NavigationGameSessionRepository(),
  ): Pair<GamePlayerViewModel, FakeWorkspaceRepository> {
    val workspace = FakeWorkspaceRepository(group.id to listOf(characterFile("own", player.uid)))
    return createViewModel(workspace, session = session) to workspace
  }

  @Test
  fun liveCombatUpdatesExposeOnlyTheDisplayedCharacterTurn() = runTest {
    val session = NavigationGameSessionRepository()
    val (viewModel, _) = ownSheetSession(session)
    val own = ownCombatant()
    val otherPlayer = GamePlayerCombatant("other", "own", "other-user", "Other", 9)
    val otherSheet = GamePlayerCombatant("reserve", "reserve-sheet", player.uid, "Reserve", 8)
    val enemy = GameCombatNPC("enemy", villain, 7, sourceSheetId = "own")
    val combat = activeCombat(own, otherPlayer, otherSheet, enemy)
    viewModel.loadSession(group.id)
    runCurrent()
    assertNull(viewModel.uiState.value.yourTurnRound)

    session.session.value = combat.copy(currentCombatantId = own.id)
    runCurrent()

    assertEquals(3, viewModel.uiState.value.yourTurnRound)
    for (combatant in listOf(otherPlayer, otherSheet, enemy)) {
      session.session.value = combat.copy(currentCombatantId = combatant.id)
      runCurrent()
      assertEquals(combatant.name, null, viewModel.uiState.value.yourTurnRound)

      session.session.value = combat.copy(currentCombatantId = own.id, currentRound = 4)
      runCurrent()
      assertEquals(4, viewModel.uiState.value.yourTurnRound)
    }
  }

  @Test
  fun endingCombatClearsTheTurn() = runTest {
    val session = NavigationGameSessionRepository()
    val (viewModel, _) = ownSheetSession(session)
    val own = ownCombatant()
    val combat = activeCombat(own).copy(currentCombatantId = own.id)
    session.session.value = combat
    viewModel.loadSession(group.id)
    runCurrent()
    assertEquals(3, viewModel.uiState.value.yourTurnRound)

    session.session.value = combat.withCombatEnded()
    runCurrent()

    assertNull(viewModel.uiState.value.yourTurnRound)
  }

  @Test
  fun waitingForCombatDoesNotDelayCharacterLoading() = runTest {
    val session = sessionRepository { flow { awaitCancellation() } }
    val (viewModel, _) = ownSheetSession(session)

    viewModel.loadSession(group.id)
    runCurrent()

    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals(hero, viewModel.uiState.value.character?.character)
    assertNull(viewModel.uiState.value.yourTurnRound)
  }

  @Test
  fun sessionReadFailureClearsTheTurnUntilRetrySucceeds() = runTest {
    val own = ownCombatant()
    val combat = activeCombat(own).copy(currentCombatantId = own.id)
    val failure = CompletableDeferred<Exception>()
    var subscriptions = 0
    val session = sessionRepository {
      flow {
        if (++subscriptions == 1) {
          emit(combat)
          throw failure.await()
        }
        emit(combat.copy(currentRound = 4))
      }
    }
    val (viewModel, _) = ownSheetSession(session)
    viewModel.loadSession(group.id)
    runCurrent()
    assertEquals(3, viewModel.uiState.value.yourTurnRound)
    viewModel.updateCharacterHp(8)
    val beforeFailure = viewModel.uiState.value

    failure.complete(IllegalStateException("Combat unavailable"))
    runCurrent()

    assertEquals(beforeFailure.copy(yourTurnRound = null), viewModel.uiState.value)
    assertEquals(1, subscriptions)

    advanceTimeBy(1_000)
    runCurrent()

    assertEquals(2, subscriptions)
    assertEquals(beforeFailure.copy(yourTurnRound = 4), viewModel.uiState.value)
  }

  private fun ownCombatant() = GamePlayerCombatant("hero", "own", player.uid, "Hero", 10)

  private fun activeCombat(vararg combatants: GameCombatant) =
      GameSessionSnapshot(combatants = combatants.toList(), isCombatActive = true, currentRound = 3)

  private fun sessionRepository(
      snapshots: (String) -> Flow<GameSessionSnapshot>,
  ): GameSessionRepository =
      object : GameSessionRepository by NavigationGameSessionRepository() {
        override fun observeSession(groupId: String): Flow<GameSessionSnapshot> = snapshots(groupId)
      }

  @Test
  fun loadsOwnCharacterFromTheWholeGroupTree() = runTest {
    val workspace =
        FakeWorkspaceRepository(
            group.id to
                listOf(
                    characterFile("gm-sheet", group.gameMasterId, villain),
                    characterFile("other-player", "someone-else"),
                    characterFile("hidden", group.gameMasterId, isHidden = true),
                    folder("secret", isHidden = true),
                    folder("nested"),
                ),
            "secret" to listOf(characterFile("secret-own", player.uid, folderId = "secret")),
            "nested" to listOf(characterFile("own", player.uid, folderId = "nested")),
        )
    val viewModel = createViewModel(workspace)

    viewModel.loadSession(group.id)
    assertTrue(viewModel.uiState.value.isLoading)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertFalse(state.isLoading)
    assertNull(state.error)
    assertEquals(group.id, state.groupId)
    assertEquals("own", state.character!!.file.id)
    assertEquals(hero, state.character!!.character)
    assertFalse(state.character!!.hasUnsavedChanges)
  }

  @Test
  fun skipsBrokenCharacterSheetsWithoutFailingTheSession() = runTest {
    val broken = characterFile("broken", player.uid).copy(content = "not json")
    val viewModel =
        createViewModel(
            FakeWorkspaceRepository(group.id to listOf(broken, characterFile("own", player.uid)))
        )

    viewModel.loadSession(group.id)
    advanceUntilIdle()

    assertEquals("own", viewModel.uiState.value.character!!.file.id)
    assertNull(viewModel.uiState.value.error)
  }

  @Test
  fun reportsSignedOutMissingGroupAndRepositoryFailures() = runTest {
    val signedOut =
        createViewModel(FakeWorkspaceRepository(), auth = FakeAuthRepository(user = null))
    signedOut.loadSession(group.id)
    advanceUntilIdle()
    assertEquals(SIGNED_OUT_ERROR, signedOut.uiState.value.error)
    assertFalse(signedOut.uiState.value.isLoading)

    val missingGroup = createViewModel(FakeWorkspaceRepository(), FakeGroupRepository(null))
    missingGroup.loadSession(group.id)
    advanceUntilIdle()
    assertEquals(GROUP_NOT_FOUND_ERROR, missingGroup.uiState.value.error)

    val failing =
        createViewModel(FakeWorkspaceRepository(failure = IllegalStateException("Offline")))
    failing.loadSession(group.id)
    advanceUntilIdle()
    assertEquals("Offline", failing.uiState.value.error)
    assertFalse(failing.uiState.value.isLoading)
  }

  @Test
  fun loadFailureWithoutMessageShowsGenericLoadError() = runTest {
    val viewModel = createViewModel(FakeWorkspaceRepository(failure = IllegalStateException()))

    viewModel.loadSession(group.id)
    advanceUntilIdle()

    assertEquals(LOAD_ERROR, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  @Test
  fun signingBackInClearsTheSignedOutErrorAndLoadsTheCharacter() = runTest {
    val auth = FakeAuthRepository(user = null)
    val workspace = FakeWorkspaceRepository(group.id to listOf(characterFile("own", player.uid)))
    val viewModel = createViewModel(workspace, auth = auth)
    viewModel.loadSession(group.id)
    advanceUntilIdle()
    assertEquals(SIGNED_OUT_ERROR, viewModel.uiState.value.error)

    auth.authState.value = player
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.error)
    assertEquals("own", viewModel.uiState.value.character!!.file.id)
  }

  @Test
  fun playerTextFileIsNotTakenAsTheirCharacter() = runTest {
    val notes = characterFile("notes", player.uid).copy(type = DocumentType.TEXT)
    val viewModel = createViewModel(FakeWorkspaceRepository(group.id to listOf(notes)))

    viewModel.loadSession(group.id)
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.character)
    assertNull(viewModel.uiState.value.error)
  }

  @Test
  fun editsTheCharacterLocallyAndMarksItUnsaved() = runTest {
    val (viewModel, _) = ownSheetSession()
    viewModel.loadSession(group.id)
    advanceUntilIdle()

    viewModel.updateCharacterHp(20)

    val sheet = viewModel.uiState.value.character!!
    assertTrue(sheet.hasUnsavedChanges)
    assertEquals(hero.copy(hp = CharacterHealthPoints(current = 20, max = 20)), sheet.character)
    assertNull(viewModel.uiState.value.error)
  }

  @Test
  fun rejectsInvalidHpThroughHpErrorWithoutChangingTheCharacter() = runTest {
    val (viewModel, _) = ownSheetSession()
    viewModel.loadSession(group.id)
    advanceUntilIdle()

    viewModel.updateCharacterHp(-1)
    assertEquals(CURRENT_HP_ERROR, viewModel.uiState.value.hpError)
    viewModel.updateCharacterHp(21)
    assertEquals(CURRENT_HP_EXCEEDS_MAX_ERROR, viewModel.uiState.value.hpError)

    assertNull(viewModel.uiState.value.error)
    val sheet = viewModel.uiState.value.character!!
    assertEquals(hero, sheet.character)
    assertFalse(sheet.hasUnsavedChanges)

    viewModel.updateCharacterHp(5)
    assertNull(viewModel.uiState.value.hpError)
    assertEquals(5, viewModel.uiState.value.character!!.character.hp.current)
  }

  @Test
  fun editsAndSaveRequireTheirOwnCharacter() = runTest {
    // Only someone else's sheet is in the group, so the player has no character.
    val workspace =
        FakeWorkspaceRepository(group.id to listOf(characterFile("gm-sheet", group.gameMasterId)))
    val viewModel = createViewModel(workspace)
    viewModel.loadSession(group.id)
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.character)
    viewModel.updateCharacterHp(5)
    assertEquals(CHARACTER_REQUIRED_ERROR, viewModel.uiState.value.error)
    viewModel.saveCharacter()
    advanceUntilIdle()
    assertEquals(CHARACTER_REQUIRED_ERROR, viewModel.uiState.value.error)
    assertTrue(workspace.updatedFiles.isEmpty())

    viewModel.dismissError()
    assertNull(viewModel.uiState.value.error)
  }

  @Test
  fun savePersistsThePlayerCharacterAndClearsUnsavedChanges() = runTest {
    val saveGate = CompletableDeferred<Unit>()
    val workspace =
        FakeWorkspaceRepository(
            group.id to listOf(characterFile("own", player.uid)),
            updateGate = saveGate,
        )
    val viewModel = createViewModel(workspace)
    viewModel.loadSession(group.id)
    advanceUntilIdle()
    viewModel.updateCharacterHp(3)

    viewModel.saveCharacter()
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isSaving)
    viewModel.saveCharacter()

    saveGate.complete(Unit)
    advanceUntilIdle()

    val saved = workspace.updatedFiles.single()
    assertEquals("own", saved.id)
    assertEquals(
        hero.copy(hp = CharacterHealthPoints(3, 20)),
        JDRFileJsonCodec.deserializeCharacter(saved.content),
    )
    assertFalse(viewModel.uiState.value.isSaving)
    assertFalse(viewModel.uiState.value.character!!.hasUnsavedChanges)
    assertNull(viewModel.uiState.value.error)
  }

  @Test
  fun savingPendingChangesSkipsWritesForACleanSheet() = runTest {
    val (viewModel, workspace) = ownSheetSession()
    viewModel.loadSession(group.id)
    runCurrent()

    val result = viewModel.savePendingChanges()

    assertEquals(Result.success(Unit), result)
    assertEquals(emptyList<JDRFile>(), workspace.updatedFiles)
  }

  @Test
  fun savingPendingChangesWritesNewerHpAfterAnInFlightSave() = runTest {
    val saveGate = CompletableDeferred<Unit>()
    val workspace =
        FakeWorkspaceRepository(
            group.id to listOf(characterFile("own", player.uid)),
            updateGate = saveGate,
        )
    val viewModel = createViewModel(workspace)
    viewModel.loadSession(group.id)
    runCurrent()
    viewModel.updateCharacterHp(3)
    viewModel.saveCharacter()
    runCurrent()
    viewModel.updateCharacterHp(7)

    val save = async(start = CoroutineStart.UNDISPATCHED) { viewModel.savePendingChanges() }
    saveGate.complete(Unit)
    val result = save.await()

    assertTrue(result.isSuccess)
    assertFalse(requireNotNull(viewModel.uiState.value.character).hasUnsavedChanges)
    assertEquals(
        listOf(3, 7),
        workspace.updatedFiles.map { JDRFileJsonCodec.deserializeCharacter(it.content).hp.current },
    )
  }

  @Test
  fun navigationSurvivesReloadWhileSavingAndIsConsumedOnce() = runTest {
    val saveGate = CompletableDeferred<Unit>()
    val workspace =
        FakeWorkspaceRepository(
            group.id to listOf(characterFile("own", player.uid)),
            updateGate = saveGate,
        )
    val viewModel = createViewModel(workspace)
    viewModel.loadSession(group.id)
    runCurrent()
    viewModel.updateCharacterHp(7)
    val destination = GamePlayerDestination.Dice(0)

    viewModel.requestNavigation(destination)
    runCurrent()
    viewModel.loadSession(group.id)
    viewModel.requestNavigation(GamePlayerDestination.Back)
    assertEquals(GamePlayerNavigation.Saving(destination), viewModel.uiState.value.navigation)
    assertNull(viewModel.consumeNavigation())

    saveGate.complete(Unit)
    runCurrent()
    assertEquals(destination, viewModel.consumeNavigation())
    assertNull(viewModel.consumeNavigation())
  }

  @Test
  fun failedNavigationSavePreservesTheEditAndRequiresConfirmation() = runTest {
    val workspace =
        FakeWorkspaceRepository(
            group.id to listOf(characterFile("own", player.uid)),
            updateResult = Result.failure(IllegalStateException("Permission denied")),
        )
    val viewModel = createViewModel(workspace)
    viewModel.loadSession(group.id)
    runCurrent()
    viewModel.updateCharacterHp(7)

    val destination = GamePlayerDestination.Workspace(group.id)
    viewModel.requestNavigation(destination)
    runCurrent()

    assertEquals(
        GamePlayerNavigation.SaveFailed(destination, "Permission denied"),
        viewModel.uiState.value.navigation,
    )
    assertNull(viewModel.consumeNavigation())
    val character = requireNotNull(viewModel.uiState.value.character)
    assertEquals(7, character.character.hp.current)
    assertTrue(character.hasUnsavedChanges)

    viewModel.leaveAnyway()
    assertEquals(destination, viewModel.consumeNavigation())
    assertNull(viewModel.consumeNavigation())
  }

  @Test
  fun failedSaveReportsTheErrorAndKeepsLocalEdits() = runTest {
    val workspace =
        FakeWorkspaceRepository(
            group.id to listOf(characterFile("own", player.uid)),
            updateResult = Result.failure(IllegalStateException("")),
        )
    val viewModel = createViewModel(workspace)
    viewModel.loadSession(group.id)
    advanceUntilIdle()
    viewModel.updateCharacterHp(3)

    viewModel.saveCharacter()
    advanceUntilIdle()

    assertEquals(SAVE_ERROR, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isSaving)
    val sheet = viewModel.uiState.value.character!!
    assertTrue(sheet.hasUnsavedChanges)
    assertEquals(3, sheet.character.hp.current)
  }

  @Test
  fun editsMadeWhileSavingStayUnsavedAfterTheSave() = runTest {
    val saveGate = CompletableDeferred<Unit>()
    val workspace =
        FakeWorkspaceRepository(
            group.id to listOf(characterFile("own", player.uid)),
            updateGate = saveGate,
        )
    val viewModel = createViewModel(workspace)
    viewModel.loadSession(group.id)
    advanceUntilIdle()
    viewModel.updateCharacterHp(3)
    viewModel.saveCharacter()
    advanceUntilIdle()

    viewModel.updateCharacterHp(7)
    saveGate.complete(Unit)
    advanceUntilIdle()

    val saved = JDRFileJsonCodec.deserializeCharacter(workspace.updatedFiles.single().content)
    assertEquals(3, saved.hp.current)
    val sheet = viewModel.uiState.value.character!!
    assertEquals(7, sheet.character.hp.current)
    assertTrue(sheet.hasUnsavedChanges)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  @Test
  fun failedSaveShowsTheRepositoryMessage() = runTest {
    val workspace =
        FakeWorkspaceRepository(
            group.id to listOf(characterFile("own", player.uid)),
            updateResult = Result.failure(IllegalStateException("Permission denied")),
        )
    val viewModel = createViewModel(workspace)
    viewModel.loadSession(group.id)
    advanceUntilIdle()
    viewModel.updateCharacterHp(3)

    viewModel.saveCharacter()
    advanceUntilIdle()

    assertEquals("Permission denied", viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  @Test
  fun cancelledSaveStopsSavingWithoutErrorAndKeepsEditsUnsaved() = runTest {
    val workspace =
        FakeWorkspaceRepository(
            group.id to listOf(characterFile("own", player.uid)),
            updateResult = Result.failure(CancellationException("Save cancelled")),
        )
    val viewModel = createViewModel(workspace)
    viewModel.loadSession(group.id)
    advanceUntilIdle()
    viewModel.updateCharacterHp(3)

    viewModel.saveCharacter()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isSaving)
    assertNull(viewModel.uiState.value.error)
    val sheet = viewModel.uiState.value.character!!
    assertTrue(sheet.hasUnsavedChanges)
    assertEquals(3, sheet.character.hp.current)
  }

  @Test
  fun unsavedEditsAreDroppedWhenTheSheetIsReplacedByAnotherFile() = runTest {
    val (viewModel, workspace) = ownSheetSession()
    viewModel.loadSession(group.id)
    advanceUntilIdle()
    viewModel.updateCharacterHp(1)

    workspace.folders.getValue(group.id).value =
        listOf(characterFile("replacement", player.uid, villain))
    advanceUntilIdle()

    val sheet = viewModel.uiState.value.character!!
    assertEquals("replacement", sheet.file.id)
    assertEquals(villain, sheet.character)
    assertFalse(sheet.hasUnsavedChanges)
  }

  @Test
  fun remoteUpdatesReplaceASavedCharacterButKeepUnsavedEdits() = runTest {
    val (viewModel, workspace) = ownSheetSession()
    viewModel.loadSession(group.id)
    advanceUntilIdle()

    val remoteHero = hero.copy(name = "Changed elsewhere")
    workspace.folders.getValue(group.id).value =
        listOf(characterFile("own", player.uid, remoteHero))
    advanceUntilIdle()
    assertEquals(remoteHero, viewModel.uiState.value.character!!.character)

    viewModel.updateCharacterHp(1)
    workspace.folders.getValue(group.id).value = listOf(characterFile("own", player.uid, villain))
    advanceUntilIdle()

    val own = viewModel.uiState.value.character!!
    assertEquals(remoteHero.copy(hp = CharacterHealthPoints(1, 20)), own.character)
    assertTrue(own.hasUnsavedChanges)
  }

  @Test
  fun characterIsClearedWhenItsSheetDisappears() = runTest {
    val (viewModel, workspace) = ownSheetSession()
    viewModel.loadSession(group.id)
    advanceUntilIdle()

    workspace.folders.getValue(group.id).value = emptyList()
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.character)
  }

  @Test
  fun loadingAnotherSessionReplacesThePreviousOne() = runTest {
    val other = CampaignGroup(id = "other", gameMasterId = "gm")
    val workspace =
        FakeWorkspaceRepository(
            group.id to listOf(characterFile("own", player.uid)),
            other.id to emptyList(),
        )
    val own = ownCombatant()
    val combat = MutableStateFlow(activeCombat(own).copy(currentCombatantId = own.id))
    val otherSession = MutableStateFlow(GameSessionSnapshot())
    val sessions = mapOf(group.id to combat, other.id to otherSession)
    val viewModel =
        createViewModel(
            workspace,
            FakeGroupRepository(group, other),
            session = sessionRepository { sessions.getValue(it) },
        )
    viewModel.loadSession(group.id)
    runCurrent()
    assertEquals(3, viewModel.uiState.value.yourTurnRound)

    viewModel.loadSession(other.id)
    runCurrent()

    assertEquals(other.id, viewModel.uiState.value.groupId)
    assertNull(viewModel.uiState.value.character)
    assertNull(viewModel.uiState.value.yourTurnRound)
    assertEquals(0, combat.subscriptionCount.value)
    assertEquals(1, otherSession.subscriptionCount.value)

    workspace.folders.getValue(group.id).value = listOf(characterFile("late", player.uid))
    runCurrent()
    assertNull(viewModel.uiState.value.character)
  }

  @Test
  fun loadingTheSameGroupAgainKeepsUnsavedHp() = runTest {
    val (viewModel, _) = ownSheetSession()
    viewModel.loadSession(group.id)
    advanceUntilIdle()
    viewModel.updateCharacterHp(11)

    // GameScreenPlayer calls loadSession again each time it reappears, e.g. after the dice screen.
    viewModel.loadSession(group.id)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertFalse(state.isLoading)
    assertEquals(
        hero.copy(hp = CharacterHealthPoints(current = 11, max = 20)),
        state.character!!.character,
    )
    assertTrue(state.character!!.hasUnsavedChanges)
  }

  @Test
  fun loadingTheSameGroupAgainAfterAFailedLoadTriesAgain() = runTest {
    val workspace =
        FakeWorkspaceRepository(
            group.id to listOf(characterFile("own", player.uid)),
            failure = IllegalStateException("Offline"),
        )
    val viewModel = createViewModel(workspace)
    viewModel.loadSession(group.id)
    advanceUntilIdle()
    assertEquals("Offline", viewModel.uiState.value.error)

    workspace.failure = null
    viewModel.loadSession(group.id)
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.error)
    assertEquals("own", viewModel.uiState.value.character!!.file.id)
  }

  private class FakeWorkspaceRepository(
      vararg folderContents: Pair<String, List<JDRFile>>,
      var failure: Exception? = null,
      private val updateResult: Result<Unit> = Result.success(Unit),
      private val updateGate: CompletableDeferred<Unit>? = null,
  ) : WorkspaceRepository by UnusedWorkspaceRepository {
    val folders = folderContents.associate { (id, files) -> id to MutableStateFlow(files) }
    val updatedFiles = mutableListOf<JDRFile>()

    override fun getGroupFolderFiles(folderId: String, groupId: String): Flow<List<JDRFile>> {
      failure?.let {
        return flow { throw it }
      }
      return folders[folderId] ?: MutableStateFlow(emptyList())
    }

    override suspend fun updateFile(edit: FileEdit, waitForServer: Boolean): Result<Unit> {
      updatedFiles +=
          JDRFile(
              id = edit.id,
              name = edit.name,
              content = edit.content,
          )
      updateGate?.await()
      return updateResult
    }
  }

  private class FakeGroupRepository(vararg groups: CampaignGroup?) :
      GroupRepository by UnusedGroupRepository {
    private val groupsById = groups.filterNotNull().associateBy { it.id }

    override fun getGroupFlow(groupId: String): Flow<CampaignGroup?> =
        MutableStateFlow(groupsById[groupId])
  }

  private class FakeAuthRepository(user: AuthUser?) : AuthRepository {
    override val authState = MutableStateFlow(user)

    override suspend fun signUpWithEmail(email: String, password: String, username: String) =
        AuthResult.Failure(AuthError.UNKNOWN)

    override suspend fun signInWithEmail(email: String, password: String) =
        AuthResult.Failure(AuthError.UNKNOWN)

    override suspend fun signInWithGoogle(idToken: String) = AuthResult.Failure(AuthError.UNKNOWN)

    override suspend fun signOut() = AuthResult.Success(Unit)
  }

  private companion object {
    val UnusedWorkspaceRepository =
        object : WorkspaceRepository {
          override fun getNewUid() = error("Not used")

          override suspend fun createFile(file: JDRFile, waitForServer: Boolean) = error("Not used")

          override suspend fun updateFile(edit: FileEdit, waitForServer: Boolean) =
              error("Not used")

          override suspend fun deleteFile(fileId: String) = error("Not used")

          override suspend fun getFile(fileId: String) = error("Not used")

          override suspend fun removeItemFromGroup(
              itemId: String,
              groupId: String,
          ) = error("Not used")

          override suspend fun addItemToGroup(
              itemId: String,
              groupId: String,
              folderId: String,
              isHidden: Boolean,
              includeContent: Boolean,
          ) = error("Not used")

          override suspend fun hasPendingWrites(): Boolean = false

          override suspend fun setItemHidden(itemId: String, groupId: String, isHidden: Boolean) =
              error("Not used")

          override fun getFileFlow(fileId: String) = error("Not used")

          override fun getPersonalFolderFiles(folderId: String, ownerId: String) = error("Not used")

          override fun getGroupFolderFiles(folderId: String, groupId: String) = error("Not used")
        }

    val UnusedGroupRepository =
        object : GroupRepository {
          override fun getNewGroupId() = error("Not used")

          override suspend fun createGroup(group: CampaignGroup) = error("Not used")

          override suspend fun updateGroup(group: CampaignGroup) = error("Not used")

          override suspend fun deleteGroup(groupId: String) = error("Not used")

          override suspend fun getGroup(groupId: String) = error("Not used")

          override suspend fun addUserToGroup(groupId: String, userId: String) = error("Not used")

          override suspend fun removeUserFromGroup(groupId: String, userId: String) =
              error("Not used")

          override suspend fun createInvitation(
              groupId: String,
              gameMasterId: String,
          ): Result<String> = error("Not used")

          override suspend fun regenerateInvitation(
              groupId: String,
              gameMasterId: String,
          ): Result<String> = error("Not used")

          override suspend fun joinGroupWithCode(
              code: String,
              userId: String,
          ): Result<CampaignGroup> = error("Not used")

          override fun getGroupFlow(groupId: String) = error("Not used")

          override fun getUserGroups(userId: String) = error("Not used")
        }
  }
}
