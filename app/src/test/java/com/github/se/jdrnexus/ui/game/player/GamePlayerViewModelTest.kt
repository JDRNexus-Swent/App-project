// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <noreply@openai.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.game.player

import com.github.se.jdrnexus.model.authentication.AuthError
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthResult
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.connectivity.OfflineException
import com.github.se.jdrnexus.model.game.GameActivityEntry
import com.github.se.jdrnexus.model.game.GameCombatNPC
import com.github.se.jdrnexus.model.game.GameCombatant
import com.github.se.jdrnexus.model.game.GamePlayerCombatant
import com.github.se.jdrnexus.model.game.GameSessionRepository
import com.github.se.jdrnexus.model.game.GameSessionSnapshot
import com.github.se.jdrnexus.model.game.withCombatEnded
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.group.GroupRepository
import com.github.se.jdrnexus.model.sheet.CharacterAction
import com.github.se.jdrnexus.model.sheet.CharacterFile
import com.github.se.jdrnexus.model.sheet.CharacterHealthPoints
import com.github.se.jdrnexus.model.sheet.CharacterStat
import com.github.se.jdrnexus.model.sheet.codec.JDRFileJsonCodec
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.Placement
import com.github.se.jdrnexus.ui.game.ActivityItem
import com.github.se.jdrnexus.ui.game.player.GamePlayerViewModel.Companion.FIRST_RETRY_DELAY_MS
import com.github.se.jdrnexus.utils.FakeGameSessionRepository
import com.github.se.jdrnexus.utils.GroupFilesWorkspaceRepository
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
      workspace: GroupFilesWorkspaceRepository,
      groups: FakeGroupRepository = FakeGroupRepository(group),
      auth: FakeAuthRepository = FakeAuthRepository(player),
      session: GameSessionRepository = NavigationGameSessionRepository(),
  ) = GamePlayerViewModel(workspace, groups, auth, session)

  private fun ownSheetSession(
      session: GameSessionRepository = NavigationGameSessionRepository(),
  ): Pair<GamePlayerViewModel, GroupFilesWorkspaceRepository> {
    val workspace = GroupFilesWorkspaceRepository(listOf(characterFile("own", player.uid)))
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
  fun campaignNameFollowsTheObservedGroupWithNoCharacterSheet() = runTest {
    val campaign = group.copy(name = "The Sunken Crown")
    val groups = FakeGroupRepository(campaign)
    val viewModel = createViewModel(GroupFilesWorkspaceRepository(emptyList()), groups)

    viewModel.loadSession(campaign.id)
    assertNull(viewModel.uiState.value.groupName)
    runCurrent()
    assertEquals("The Sunken Crown", viewModel.uiState.value.groupName)
    assertNull(viewModel.uiState.value.character)

    groups.emit(campaign.copy(name = "The Hollow Crown"))
    runCurrent()

    assertEquals("The Hollow Crown", viewModel.uiState.value.groupName)
  }

  @Test
  fun loadsOwnCharacterFromTheWholeGroupTree() = runTest {
    val workspace =
        GroupFilesWorkspaceRepository(
            listOf(
                characterFile("gm-sheet", group.gameMasterId, villain),
                characterFile("other-player", "someone-else"),
                characterFile("hidden", group.gameMasterId, isHidden = true),
                folder("secret", isHidden = true),
                folder("nested"),
                characterFile("secret-own", player.uid, folderId = "secret"),
                characterFile("own", player.uid, folderId = "nested"),
            )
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
            GroupFilesWorkspaceRepository(listOf(broken, characterFile("own", player.uid)))
        )

    viewModel.loadSession(group.id)
    advanceUntilIdle()

    assertEquals("own", viewModel.uiState.value.character!!.file.id)
    assertNull(viewModel.uiState.value.error)
  }

  @Test
  fun reportsSignedOutMissingGroupAndRepositoryFailures() = runTest {
    val signedOut =
        createViewModel(
            GroupFilesWorkspaceRepository(),
            auth = FakeAuthRepository(user = null),
        )
    signedOut.loadSession(group.id)
    advanceUntilIdle()
    assertEquals(GamePlayerError.SIGNED_OUT, signedOut.uiState.value.error)
    assertFalse(signedOut.uiState.value.isLoading)

    val missingGroup = createViewModel(GroupFilesWorkspaceRepository(), FakeGroupRepository(null))
    missingGroup.loadSession(group.id)
    advanceUntilIdle()
    assertEquals(GamePlayerError.GROUP_NOT_FOUND, missingGroup.uiState.value.error)

    val failing =
        createViewModel(GroupFilesWorkspaceRepository(failure = IllegalStateException("Offline")))
    failing.loadSession(group.id)
    advanceUntilIdle()
    assertEquals(GamePlayerError.LOAD, failing.uiState.value.error)
    assertFalse(failing.uiState.value.isLoading)
  }

  @Test
  fun loadFailureWithoutMessageShowsGenericLoadError() = runTest {
    val viewModel =
        createViewModel(GroupFilesWorkspaceRepository(failure = IllegalStateException()))

    viewModel.loadSession(group.id)
    advanceUntilIdle()

    assertEquals(GamePlayerError.LOAD, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  @Test
  fun signingBackInClearsTheSignedOutErrorAndLoadsTheCharacter() = runTest {
    val campaign = group.copy(name = "The Sunken Crown")
    val auth = FakeAuthRepository(player)
    val workspace = GroupFilesWorkspaceRepository(listOf(characterFile("own", player.uid)))
    val viewModel = createViewModel(workspace, groups = FakeGroupRepository(campaign), auth = auth)
    viewModel.loadSession(campaign.id)
    runCurrent()
    assertEquals("The Sunken Crown", viewModel.uiState.value.groupName)

    auth.authState.value = null
    runCurrent()
    assertEquals(GamePlayerError.SIGNED_OUT, viewModel.uiState.value.error)
    assertNull(viewModel.uiState.value.groupName)

    auth.authState.value = player
    runCurrent()

    assertNull(viewModel.uiState.value.error)
    assertEquals("The Sunken Crown", viewModel.uiState.value.groupName)
    assertEquals("own", viewModel.uiState.value.character!!.file.id)
  }

  @Test
  fun playerTextFileIsNotTakenAsTheirCharacter() = runTest {
    val notes = characterFile("notes", player.uid).copy(type = DocumentType.TEXT)
    val viewModel = createViewModel(GroupFilesWorkspaceRepository(listOf(notes)))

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
    assertEquals(GamePlayerError.CURRENT_HP, viewModel.uiState.value.hpError)
    viewModel.updateCharacterHp(21)
    assertEquals(GamePlayerError.CURRENT_HP_EXCEEDS_MAX, viewModel.uiState.value.hpError)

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
        GroupFilesWorkspaceRepository(listOf(characterFile("gm-sheet", group.gameMasterId)))
    val viewModel = createViewModel(workspace)
    viewModel.loadSession(group.id)
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.character)
    viewModel.updateCharacterHp(5)
    assertEquals(GamePlayerError.CHARACTER_REQUIRED, viewModel.uiState.value.error)
    viewModel.saveCharacter()
    advanceUntilIdle()
    assertEquals(GamePlayerError.CHARACTER_REQUIRED, viewModel.uiState.value.error)
    assertTrue(workspace.updatedFiles.isEmpty())

    viewModel.dismissError()
    assertNull(viewModel.uiState.value.error)
  }

  @Test
  fun savePersistsThePlayerCharacterAndClearsUnsavedChanges() = runTest {
    val saveGate = CompletableDeferred<Unit>()
    val workspace =
        GroupFilesWorkspaceRepository(
            listOf(characterFile("own", player.uid)),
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
        GroupFilesWorkspaceRepository(
            listOf(characterFile("own", player.uid)),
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
        GroupFilesWorkspaceRepository(
            listOf(characterFile("own", player.uid)),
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
        GroupFilesWorkspaceRepository(
            listOf(characterFile("own", player.uid)),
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
        GamePlayerNavigation.SaveFailed(destination, GamePlayerError.SAVE),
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
        GroupFilesWorkspaceRepository(
            listOf(characterFile("own", player.uid)),
            updateResult = Result.failure(IllegalStateException("")),
        )
    val viewModel = createViewModel(workspace)
    viewModel.loadSession(group.id)
    advanceUntilIdle()
    viewModel.updateCharacterHp(3)

    viewModel.saveCharacter()
    advanceUntilIdle()

    assertEquals(GamePlayerError.SAVE, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isSaving)
    val sheet = viewModel.uiState.value.character!!
    assertTrue(sheet.hasUnsavedChanges)
    assertEquals(3, sheet.character.hp.current)
  }

  @Test
  fun editsMadeWhileSavingStayUnsavedAfterTheSave() = runTest {
    val saveGate = CompletableDeferred<Unit>()
    val workspace =
        GroupFilesWorkspaceRepository(
            listOf(characterFile("own", player.uid)),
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
        GroupFilesWorkspaceRepository(
            listOf(characterFile("own", player.uid)),
            updateResult = Result.failure(IllegalStateException("Permission denied")),
        )
    val viewModel = createViewModel(workspace)
    viewModel.loadSession(group.id)
    advanceUntilIdle()
    viewModel.updateCharacterHp(3)

    viewModel.saveCharacter()
    advanceUntilIdle()

    assertEquals(GamePlayerError.SAVE, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  @Test
  fun saveReportsOfflineWhenTheConnectionIsLost() = runTest {
    val workspace =
        GroupFilesWorkspaceRepository(
            listOf(characterFile("own", player.uid)),
            updateResult = Result.failure(OfflineException()),
        )
    val viewModel = createViewModel(workspace)
    viewModel.loadSession(group.id)
    advanceUntilIdle()
    viewModel.updateCharacterHp(7)

    viewModel.saveCharacter()
    advanceUntilIdle()

    assertEquals(GamePlayerError.OFFLINE, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  @Test
  fun cancelledSaveStopsSavingWithoutErrorAndKeepsEditsUnsaved() = runTest {
    val workspace =
        GroupFilesWorkspaceRepository(
            listOf(characterFile("own", player.uid)),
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

    workspace.files.value = listOf(characterFile("replacement", player.uid, villain))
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
    workspace.files.value = listOf(characterFile("own", player.uid, remoteHero))
    advanceUntilIdle()
    assertEquals(remoteHero, viewModel.uiState.value.character!!.character)

    viewModel.updateCharacterHp(1)
    workspace.files.value = listOf(characterFile("own", player.uid, villain))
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

    workspace.files.value = emptyList()
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.character)
  }

  @Test
  fun loadingAnotherSessionReplacesThePreviousOne() = runTest {
    val other = CampaignGroup(id = "other", gameMasterId = "gm")
    val workspace =
        // The other group has no files.
        GroupFilesWorkspaceRepository(listOf(characterFile("own", player.uid)))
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

    workspace.files.value = listOf(characterFile("late", player.uid))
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
        GroupFilesWorkspaceRepository(
            listOf(characterFile("own", player.uid)),
            failure = IllegalStateException("Offline"),
        )
    val viewModel = createViewModel(workspace)
    viewModel.loadSession(group.id)
    advanceUntilIdle()
    assertEquals(GamePlayerError.LOAD, viewModel.uiState.value.error)

    workspace.failure = null
    viewModel.loadSession(group.id)
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.error)
    assertEquals("own", viewModel.uiState.value.character!!.file.id)
  }

  @Test
  fun activityFeedFollowsTheGroupsRollsLiveInTheirOrder() = runTest {
    val session = FakeGameSessionRepository()
    val (viewModel, _) = ownSheetSession(session)
    viewModel.loadSession(group.id)
    advanceUntilIdle()
    assertEquals(emptyList<ActivityItem>(), viewModel.uiState.value.activityFeed)

    session.activityEntries.value =
        listOf(
            GameActivityEntry("new", "other", "Tomas", "Rolled D20", "17", NEWER_ROLL_TIME),
            GameActivityEntry("old", player.uid, "Mira", "Rolled D6", "4", OLDER_ROLL_TIME),
        )
    advanceUntilIdle()

    assertEquals(
        listOf(
            ActivityItem("new", "Tomas", "Rolled D20", "17", NEWER_ROLL_TIME),
            ActivityItem("old", "Mira", "Rolled D6", "4", OLDER_ROLL_TIME),
        ),
        viewModel.uiState.value.activityFeed,
    )
    assertFalse(viewModel.uiState.value.activityFeedFailed)
  }

  @Test
  fun activityFeedStaysNotLoadedUntilItsFirstSnapshotWithoutDelayingTheCharacter() = runTest {
    val session =
        object : GameSessionRepository by NavigationGameSessionRepository() {
          override fun observeActivities(groupId: String): Flow<List<GameActivityEntry>> = flow {
            awaitCancellation()
          }
        }
    val (viewModel, _) = ownSheetSession(session)

    viewModel.loadSession(group.id)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertNull(state.activityFeed)
    assertFalse(state.isLoading)
    assertEquals("own", state.character!!.file.id)
  }

  @Test
  fun activityFeedComesBackAfterAFailureWithoutReloadingTheSession() = runTest {
    var calls = 0
    val roll = GameActivityEntry("roll", "someone", "Tomas", "Rolled D20", "17", NEWER_ROLL_TIME)
    val session =
        object : GameSessionRepository by NavigationGameSessionRepository() {
          override fun observeActivities(groupId: String): Flow<List<GameActivityEntry>> =
              if (calls++ == 0) flow { throw IllegalStateException("Offline") }
              else MutableStateFlow(listOf(roll))
        }
    val (viewModel, _) = ownSheetSession(session)
    viewModel.loadSession(group.id)
    runCurrent()
    assertTrue(viewModel.uiState.value.activityFeedFailed)

    advanceTimeBy(FIRST_RETRY_DELAY_MS)
    runCurrent()

    assertFalse(viewModel.uiState.value.activityFeedFailed)
    assertEquals(
        listOf(ActivityItem("roll", "Tomas", "Rolled D20", "17", NEWER_ROLL_TIME)),
        viewModel.uiState.value.activityFeed,
    )
  }

  @Test
  fun loadingAnotherGroupStopsThePreviousGroupsFeed() = runTest {
    val other = CampaignGroup(id = "other", gameMasterId = "gm")
    val groupFeed = MutableStateFlow(emptyList<GameActivityEntry>())
    val feeds = mapOf(group.id to groupFeed, other.id to MutableStateFlow(emptyList()))
    val session =
        object : GameSessionRepository by NavigationGameSessionRepository() {
          override fun observeActivities(groupId: String): Flow<List<GameActivityEntry>> =
              feeds.getValue(groupId)
        }
    val viewModel =
        createViewModel(
            GroupFilesWorkspaceRepository(),
            FakeGroupRepository(group, other),
            session = session,
        )
    viewModel.loadSession(group.id)
    runCurrent()

    viewModel.loadSession(other.id)
    runCurrent()
    groupFeed.value =
        listOf(GameActivityEntry("late", "someone", "Tomas", "Rolled D20", "17", NEWER_ROLL_TIME))
    runCurrent()

    assertEquals(emptyList<ActivityItem>(), viewModel.uiState.value.activityFeed)
    assertEquals(0, groupFeed.subscriptionCount.value)
  }

  @Test
  fun activityFeedFailureIsKeptToTheFeedAndTheCharacterStillLoads() = runTest {
    var calls = 0
    // Fails once, then the retry never answers: the feed is still down.
    val session =
        object : GameSessionRepository by NavigationGameSessionRepository() {
          override fun observeActivities(groupId: String): Flow<List<GameActivityEntry>> = flow {
            if (calls++ == 0) throw IllegalStateException("Offline")
            awaitCancellation()
          }
        }
    val (viewModel, _) = ownSheetSession(session)

    viewModel.loadSession(group.id)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertTrue(state.activityFeedFailed)
    assertNull(state.error)
    assertFalse(state.isLoading)
    assertEquals("own", state.character!!.file.id)
  }

  @Test
  fun groupComingBackClearsTheGroupNotFoundError() = runTest {
    val groups = FakeGroupRepository(group)
    val workspace = GroupFilesWorkspaceRepository(listOf(characterFile("own", player.uid)))
    val viewModel = createViewModel(workspace, groups)
    viewModel.loadSession(group.id)
    runCurrent()
    groups.remove(group.id)
    runCurrent()
    assertEquals(GamePlayerError.GROUP_NOT_FOUND, viewModel.uiState.value.error)

    groups.emit(group)
    runCurrent()

    assertNull(viewModel.uiState.value.error)
    assertEquals("own", viewModel.uiState.value.character!!.file.id)
  }

  @Test
  fun saveErrorStaysShownWhenTheGroupFilesUpdate() = runTest {
    val workspace =
        GroupFilesWorkspaceRepository(
            listOf(characterFile("own", player.uid)),
            updateResult = Result.failure(IllegalStateException("")),
        )
    val viewModel = createViewModel(workspace)
    viewModel.loadSession(group.id)
    runCurrent()
    viewModel.updateCharacterHp(3)
    viewModel.saveCharacter()
    runCurrent()
    assertEquals(GamePlayerError.SAVE, viewModel.uiState.value.error)

    workspace.files.value = listOf(characterFile("own", player.uid, hero), folder("extra"))
    runCurrent()

    assertEquals(GamePlayerError.SAVE, viewModel.uiState.value.error)
  }

  @Test
  fun navigationFailsWithSaveErrorWhenTheSaveIsCancelled() = runTest {
    val workspace =
        GroupFilesWorkspaceRepository(
            listOf(characterFile("own", player.uid)),
            updateResult = Result.failure(CancellationException("Save cancelled")),
        )
    val viewModel = createViewModel(workspace)
    viewModel.loadSession(group.id)
    runCurrent()
    viewModel.updateCharacterHp(7)

    val destination = GamePlayerDestination.Workspace(group.id)
    viewModel.requestNavigation(destination)
    runCurrent()

    assertEquals(
        GamePlayerNavigation.SaveFailed(destination, GamePlayerError.SAVE),
        viewModel.uiState.value.navigation,
    )
  }

  private class FakeGroupRepository(vararg groups: CampaignGroup?) :
      GroupRepository by UnusedGroupRepository {
    private val groupFlows =
        groups.filterNotNull().associate { it.id to MutableStateFlow<CampaignGroup?>(it) }

    fun emit(group: CampaignGroup) {
      groupFlows.getValue(group.id).value = group
    }

    fun remove(groupId: String) {
      groupFlows.getValue(groupId).value = null
    }

    override fun getGroupFlow(groupId: String): Flow<CampaignGroup?> =
        groupFlows[groupId] ?: MutableStateFlow(null)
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
    /** Times of the two rolls of the feed tests: only their order matters. */
    const val OLDER_ROLL_TIME = 1L
    const val NEWER_ROLL_TIME = 2L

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

          override suspend fun setCoverImage(groupId: String, fileId: String): Result<Unit> =
              error("Not used")

          override suspend fun joinGroupFromMap(groupId: String, userId: String): Result<Unit> =
              error("Not used")

          override suspend fun joinGroupWithCode(
              code: String,
              userId: String,
          ): Result<CampaignGroup> = error("Not used")

          override fun getGroupFlow(groupId: String) = error("Not used")

          override fun getUserGroups(userId: String) = error("Not used")
        }
  }
}
