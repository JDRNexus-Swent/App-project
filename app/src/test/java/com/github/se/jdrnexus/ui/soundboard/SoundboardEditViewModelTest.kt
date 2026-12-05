// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.soundboard

import android.net.Uri
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthResult
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.soundboard.AmbiencePlaylist
import com.github.se.jdrnexus.model.soundboard.AmbienceTrack
import com.github.se.jdrnexus.model.soundboard.ImportedAudio
import com.github.se.jdrnexus.model.soundboard.SoundEffect
import com.github.se.jdrnexus.model.soundboard.SoundEffectIcon
import com.github.se.jdrnexus.model.soundboard.Soundboard
import com.github.se.jdrnexus.model.soundboard.SoundboardError
import com.github.se.jdrnexus.model.soundboard.SoundboardException
import com.github.se.jdrnexus.model.soundboard.SoundboardRepository
import com.github.se.jdrnexus.utils.BOARD_ID
import com.github.se.jdrnexus.utils.CROWD
import com.github.se.jdrnexus.utils.DUNGEON
import com.github.se.jdrnexus.utils.FIRE
import com.github.se.jdrnexus.utils.MainDispatcherRule
import com.github.se.jdrnexus.utils.OTHER_USER_ID
import com.github.se.jdrnexus.utils.SWORD
import com.github.se.jdrnexus.utils.TAVERN
import com.github.se.jdrnexus.utils.THUNDER
import com.github.se.jdrnexus.utils.USER_ID
import com.github.se.jdrnexus.utils.audio
import com.github.se.jdrnexus.utils.effect
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SoundboardEditViewModelTest {
  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  private val source by lazy { mockk<Uri>() }
  private val repository = EditorRepository()
  private val auth = EditorAuth()
  private val store = ViewModelStore()
  private val vm by lazy {
    ViewModelProvider.create(
            store,
            viewModelFactory {
              initializer { SoundboardEditViewModel(repository, auth) { NEW_PLAYLIST } }
            },
        )[SoundboardEditViewModel::class]
  }

  private val state
    get() = vm.uiState.value

  @After fun clearViewModel() = store.clear()

  @Test
  fun opensEmptyDraftAndRetainsItOnRepeatedLoads() = runTest {
    vm.loadSoundboard(null)
    assertEquals(SoundboardEditLoadState.Loading, state.loadState)
    runCurrent()
    assertEquals(Soundboard(NEW_BOARD), state.draft)
    assertEquals(SoundboardEditLoadState.Ready, state.loadState)
    assertFalse(state.canSave)
    assertFalse(state.hasUnsavedChanges)

    vm.renameSoundboard("Wilderness")
    vm.loadSoundboard(null)
    runCurrent()

    assertEquals(Soundboard(NEW_BOARD, "Wilderness"), state.draft)
    assertEquals(1, repository.generatedIds)
    assertEquals(emptyList<Pair<String, String>>(), repository.reads)
    assertTrue(state.canSave)
  }

  @Test
  fun repeatedSavedBoardLoadKeepsEditsAndSelection() = runTest {
    openBoard()
    vm.renameSoundboard("The road")
    vm.selectPlaylist(TAVERN)
    vm.selectTrack(FIRE)

    repository.boards[USER_ID to BOARD_ID] = board.copy(name = "External update")
    vm.loadSoundboard(BOARD_ID)
    runCurrent()

    assertEquals(board.copy(name = "The road"), state.draft)
    assertEquals(TAVERN, state.selectedPlaylistId)
    assertEquals(FIRE, state.selectedTrackId)
    assertEquals(listOf(USER_ID to BOARD_ID), repository.reads)
  }

  @Test
  fun retryOpensBoardAfterMissingResult() = runTest {
    vm.loadSoundboard(BOARD_ID)
    runCurrent()
    assertEquals(
        SoundboardEditLoadState.Failed(SoundboardError.SOUNDBOARD_NOT_FOUND),
        state.loadState,
    )
    assertNull(state.draft)

    openBoard()

    assertEquals(SoundboardEditLoadState.Ready, state.loadState)
    assertEquals(board, state.draft)
    assertEquals(TAVERN, state.selectedPlaylistId)
    assertFalse(state.canSave)
  }

  @Test
  fun reportsTypedLoadFailure() = runTest {
    repository.readFailure = SoundboardException(SoundboardError.STORAGE_FULL)

    vm.loadSoundboard(BOARD_ID)
    runCurrent()

    assertEquals(SoundboardEditLoadState.Failed(SoundboardError.STORAGE_FULL), state.loadState)
    assertNull(state.draft)
  }

  @Test
  fun reportsUnknownLoadFailureForUnexpectedException() = runTest {
    repository.readFailure = IllegalStateException("Read failed")

    vm.loadSoundboard(BOARD_ID)
    runCurrent()

    assertEquals(SoundboardEditLoadState.Failed(SoundboardError.UNKNOWN), state.loadState)
  }

  @Test
  fun signOutClearsDraftAndAnotherAccountLoadsOnlyItsOwnBoard() = runTest {
    openBoard()
    vm.renameSoundboard("Private draft")
    val otherBoard = Soundboard(BOARD_ID, "Another campaign")
    repository.boards[OTHER_USER_ID to BOARD_ID] = otherBoard

    auth.users.value = null
    runCurrent()
    assertEquals(SoundboardEditLoadState.Failed(SoundboardError.NOT_SIGNED_IN), state.loadState)
    assertNull(state.draft)
    auth.users.value = AuthUser(OTHER_USER_ID, null, null)
    runCurrent()

    assertEquals(otherBoard, state.draft)
    assertFalse(state.hasUnsavedChanges)
    assertEquals(listOf(USER_ID to BOARD_ID, OTHER_USER_ID to BOARD_ID), repository.reads)
    assertEquals(emptyList<Pair<String, Soundboard>>(), repository.saves)
  }

  @Test
  fun switchingAccountsDuringImportCleansOnlyOriginalAccount() = runTest {
    openBoard()
    val result = CompletableDeferred<Result<ImportedAudio>>()
    repository.importAction = { result.await() }
    val otherBoard = Soundboard(BOARD_ID, "Another campaign")
    repository.boards[OTHER_USER_ID to BOARD_ID] = otherBoard
    vm.importSoundEffect(source)
    runCurrent()

    auth.users.value = AuthUser(OTHER_USER_ID, null, null)
    runCurrent()
    result.complete(Result.success(ImportedAudio(audio("bell"), "Town bell")))
    runCurrent()

    assertEquals(listOf(USER_ID to source), repository.imports)
    assertEquals(listOf(USER_ID), repository.discards)
    assertEquals(otherBoard, state.draft)
    assertEquals(SoundboardEditStatus.IDLE, state.status)
    assertFalse(state.hasUnsavedChanges)
  }

  @Test
  fun repeatedLoadKeepsDraftAfterAuthFlowCompletes() = runTest {
    auth.authState = flowOf(AuthUser(USER_ID, null, null))
    openBoard()
    vm.renameSoundboard("The long road")

    vm.loadSoundboard(BOARD_ID)
    runCurrent()

    assertEquals(board.copy(name = "The long road"), state.draft)
    assertEquals(listOf(USER_ID to BOARD_ID), repository.reads)
  }

  @Test
  fun validatesTrimmedBoardNameAndKeepsEnteredText() = runTest {
    openBoard()
    val longestName = "A".repeat(80)

    vm.renameSoundboard("   ")
    assertEquals("   ", state.draft?.name)
    assertEquals(SoundboardNameError.EMPTY, state.nameError)
    assertFalse(state.canSave)
    vm.renameSoundboard(longestName + "x")
    assertEquals(SoundboardNameError.TOO_LONG, state.nameError)
    assertFalse(state.canSave)
    vm.renameSoundboard("  " + longestName + "  ")

    assertEquals("  " + longestName + "  ", state.draft?.name)
    assertNull(state.nameError)
    assertTrue(state.canSave)
  }

  @Test
  fun blankItemNamesEachDisableSave() = runTest {
    openBoard()
    vm.renameSoundboard("A different board")

    vm.renamePlaylist(TAVERN, " ")
    assertFalse(state.canSave)
    vm.renamePlaylist(TAVERN, tavern.name)
    vm.renameTrack(TAVERN, FIRE, " ")
    assertFalse(state.canSave)
    vm.renameTrack(TAVERN, FIRE, "Fire")
    vm.renameSoundEffect(SWORD, " ")
    assertFalse(state.canSave)
    vm.renameSoundEffect(SWORD, SWORD)

    assertTrue(state.canSave)
  }

  @Test
  fun revertingDraftEditsClearsUnsavedChanges() = runTest {
    openBoard()

    vm.renameSoundboard("A different name")
    assertTrue(state.hasUnsavedChanges)
    vm.renameSoundboard(board.name)

    assertEquals(board, state.draft)
    assertFalse(state.hasUnsavedChanges)
    assertFalse(state.canSave)
  }

  @Test
  fun newPlaylistIsSelectedAndKeepsItsIdAfterRenameAndMove() = runTest {
    openBoard()

    vm.addPlaylist("Forest")
    assertEquals(NEW_PLAYLIST, state.selectedPlaylistId)
    assertEquals(AmbiencePlaylist(NEW_PLAYLIST, "Forest"), state.draft?.playlists?.last())
    vm.renamePlaylist(NEW_PLAYLIST, "Dark forest")
    vm.movePlaylist(NEW_PLAYLIST, 0)

    assertEquals(
        listOf(AmbiencePlaylist(NEW_PLAYLIST, "Dark forest"), tavern, dungeon),
        state.draft?.playlists,
    )
    assertEquals(NEW_PLAYLIST, state.selectedPlaylistId)
  }

  @Test
  fun removingSelectedPlaylistSelectsRemainingPlaylistAndClearsTrack() = runTest {
    openBoard()
    vm.selectPlaylist(TAVERN)
    vm.selectTrack(FIRE)

    vm.removePlaylist(TAVERN)

    assertEquals(listOf(dungeon), state.draft?.playlists)
    assertEquals(DUNGEON, state.selectedPlaylistId)
    assertNull(state.selectedTrackId)
  }

  @Test
  fun trackSelectionDoesNotDirtyDraftAndCannotSurvivePlaylistChange() = runTest {
    openBoard()

    vm.selectTrack(FIRE)
    assertEquals(FIRE, state.selectedTrackId)
    assertFalse(state.hasUnsavedChanges)
    vm.selectPlaylist(DUNGEON)
    vm.selectTrack(FIRE)

    assertEquals(DUNGEON, state.selectedPlaylistId)
    assertNull(state.selectedTrackId)
    assertFalse(state.canSave)
  }

  @Test
  fun trackEditsApplyOnlyWithinTheSpecifiedPlaylist() = runTest {
    openBoard()
    vm.selectTrack(FIRE)

    vm.renameTrack(DUNGEON, FIRE, "Wrong playlist")
    vm.moveTrack(DUNGEON, FIRE, 1)
    vm.removeTrack(DUNGEON, FIRE)
    assertEquals(board, state.draft)

    vm.renameTrack(TAVERN, FIRE, "Campfire")
    vm.moveTrack(TAVERN, FIRE, 1)
    assertEquals(
        listOf(crowd, AmbienceTrack("Campfire", audio(FIRE))),
        state.draft?.playlists?.first()?.tracks,
    )
    vm.removeTrack(TAVERN, FIRE)

    assertEquals(listOf(tavern.copy(tracks = listOf(crowd)), dungeon), state.draft?.playlists)
    assertNull(state.selectedTrackId)
  }

  @Test
  fun effectRenameIconOrderAndRemovalUseAudioIds() = runTest {
    openBoard()

    vm.renameSoundEffect(THUNDER, "Thunderclap")
    vm.setSoundEffectIcon(THUNDER, SoundEffectIcon.LIGHTNING)
    vm.moveSoundEffect(THUNDER, 0)
    assertEquals(
        listOf(
            SoundEffect("Thunderclap", audio(THUNDER), SoundEffectIcon.LIGHTNING),
            effect(SWORD),
        ),
        state.draft?.effects,
    )
    vm.removeSoundEffect(SWORD)

    assertEquals(
        listOf(SoundEffect("Thunderclap", audio(THUNDER), SoundEffectIcon.LIGHTNING)),
        state.draft?.effects,
    )
  }

  @Test
  fun staleIdsAndInvalidMoveIndicesLeaveDraftUntouched() = runTest {
    openBoard()
    val original = state

    vm.selectPlaylist("missing")
    vm.renamePlaylist("missing", "Forest")
    vm.removePlaylist("missing")
    vm.movePlaylist(TAVERN, -1)
    vm.renameTrack(TAVERN, "missing", "Rain")
    vm.removeTrack(TAVERN, "missing")
    vm.moveTrack(TAVERN, FIRE, 2)
    vm.renameSoundEffect("missing", "Bell")
    vm.removeSoundEffect("missing")
    vm.setSoundEffectIcon("missing", SoundEffectIcon.BELL)
    vm.moveSoundEffect(SWORD, 2)
    vm.importTrack("missing", source)
    runCurrent()

    assertEquals(original, state)
    assertEquals(emptyList<Pair<String, Uri>>(), repository.imports)
  }

  @Test
  fun trackImportAppendsSuggestedNameWhilePreservingConcurrentDraftEdits() = runTest {
    openBoard()
    val result = CompletableDeferred<Result<ImportedAudio>>()
    repository.importAction = { result.await() }

    vm.importTrack(TAVERN, source)
    runCurrent()
    assertEquals(SoundboardEditStatus.IMPORTING_TRACK, state.status)
    vm.renamePlaylist(TAVERN, "Inn")
    vm.selectPlaylist(DUNGEON)
    vm.requestLeave()
    vm.importSoundEffect(source)
    vm.save()
    runCurrent()
    assertFalse(state.canSave)
    assertFalse(state.isDiscardDialogVisible)
    assertEquals(listOf(USER_ID to source), repository.imports)
    assertEquals(emptyList<Pair<String, Soundboard>>(), repository.saves)
    result.complete(Result.success(ImportedAudio(audio("rain"), "Light rain")))
    runCurrent()

    assertEquals(SoundboardEditStatus.IDLE, state.status)
    assertEquals(DUNGEON, state.selectedPlaylistId)
    assertEquals(
        tavern.copy(
            name = "Inn",
            tracks = listOf(fire, crowd, AmbienceTrack("Light rain", audio("rain"))),
        ),
        state.draft?.playlists?.first(),
    )
    assertTrue(state.canSave)
  }

  @Test
  fun removingImportTargetKeepsOrphanedCopyPendingCleanup() = runTest {
    vm.loadSoundboard(null)
    runCurrent()
    val result = CompletableDeferred<Result<ImportedAudio>>()
    repository.importAction = { result.await() }
    vm.addPlaylist("Forest")
    vm.importTrack(NEW_PLAYLIST, source)
    runCurrent()

    vm.removePlaylist(NEW_PLAYLIST)
    result.complete(Result.success(ImportedAudio(audio("rain"), "Rain")))
    runCurrent()
    vm.requestLeave()
    assertEquals(Soundboard(NEW_BOARD), state.draft)
    assertTrue(state.hasUnsavedChanges)
    assertTrue(state.isDiscardDialogVisible)
    vm.discard()
    runCurrent()

    assertEquals(listOf(USER_ID), repository.discards)
    assertEquals(SoundboardEditStatus.DISCARDED, state.status)
  }

  @Test
  fun switchingBoardsCleansAbandonedImportAndOpensFreshDraft() = runTest {
    openBoard()
    repository.importAction = { Result.success(ImportedAudio(audio("bell"), "Town bell")) }
    vm.importSoundEffect(source)
    runCurrent()
    vm.requestLeave()
    val next = Soundboard("next-board", "New campaign")
    repository.boards[USER_ID to next.id] = next

    vm.loadSoundboard(next.id)
    runCurrent()

    assertEquals(listOf(USER_ID), repository.discards)
    assertEquals(next, state.draft)
    assertEquals(SoundboardEditStatus.IDLE, state.status)
    assertFalse(state.hasUnsavedChanges)
    assertFalse(state.isDiscardDialogVisible)
  }

  @Test
  fun importFailuresAreTypedAndAnEffectRetryUsesDefaultIcon() = runTest {
    openBoard()
    repository.importAction = {
      Result.failure(SoundboardException(SoundboardError.CORRUPTED_FILE))
    }

    vm.importTrack(TAVERN, source)
    runCurrent()
    assertEquals(SoundboardEditError.ImportTrack(SoundboardError.CORRUPTED_FILE), state.error)
    assertEquals(SoundboardEditStatus.IDLE, state.status)
    assertEquals(board, state.draft)
    repository.importAction = { Result.failure(SoundboardException(SoundboardError.STORAGE_FULL)) }
    vm.importSoundEffect(source)
    assertEquals(SoundboardEditStatus.IMPORTING_EFFECT, state.status)
    runCurrent()
    assertEquals(SoundboardEditError.ImportEffect(SoundboardError.STORAGE_FULL), state.error)
    assertFalse(state.hasUnsavedChanges)
    repository.importAction = { Result.success(ImportedAudio(audio("bell"), "Town bell")) }
    vm.importSoundEffect(source)
    runCurrent()

    assertNull(state.error)
    assertEquals(
        board.effects + SoundEffect("Town bell", audio("bell"), SoundEffectIcon.SPEAKER),
        state.draft?.effects,
    )
    assertEquals(
        listOf(USER_ID to source, USER_ID to source, USER_ID to source),
        repository.imports,
    )
    assertTrue(state.canSave)
  }

  @Test
  fun savingBlocksEditsAndLeave() = runTest {
    openBoard()
    val result = CompletableDeferred<Result<Unit>>()
    repository.saveAction = { result.await() }
    vm.renameSoundboard("The long road")

    vm.save()
    runCurrent()
    vm.requestLeave("Home")
    vm.renameSoundboard("Ignored")

    assertEquals(SoundboardEditStatus.SAVING, state.status)
    assertEquals("The long road", state.draft?.name)
    assertFalse(state.isDiscardDialogVisible)
    assertNull(state.leaveTab)
  }

  @Test
  fun failedSaveKeepsDraftAvailableForRetry() = runTest {
    vm.loadSoundboard(null)
    runCurrent()
    vm.renameSoundboard("The long road")
    repository.saveAction = { Result.failure(SoundboardException(SoundboardError.INVALID_NAME)) }

    vm.save()
    runCurrent()
    assertEquals(SoundboardEditError.Save(SoundboardError.INVALID_NAME), state.error)
    assertEquals(SoundboardEditStatus.IDLE, state.status)
    assertEquals(Soundboard(NEW_BOARD, "The long road"), state.draft)
    assertTrue(state.canSave)
    repository.saveAction = { Result.success(Unit) }
    vm.save()
    runCurrent()

    assertEquals(SoundboardEditStatus.SAVED, state.status)
    assertNull(state.error)
    assertEquals(List(2) { USER_ID to Soundboard(NEW_BOARD, "The long road") }, repository.saves)
  }

  @Test
  fun dismissingTabLeavePreservesTheDraft() = runTest {
    openBoard()
    vm.renameSoundboard("The long road")
    vm.requestLeave("Home")

    vm.dismissDiscardDialog()
    runCurrent()

    assertFalse(state.isDiscardDialogVisible)
    assertEquals(board.copy(name = "The long road"), state.draft)
    assertEquals(emptyList<String>(), repository.discards)
  }

  @Test
  fun discardAfterCancellingTabLeaveHasNoTabDestination() = runTest {
    openBoard()
    vm.renameSoundboard("The long road")
    vm.requestLeave("Home")
    assertEquals("Home", state.leaveTab)

    vm.dismissDiscardDialog()
    assertNull(state.leaveTab)
    vm.requestLeave()
    vm.discard()
    runCurrent()

    assertEquals(SoundboardEditStatus.DISCARDED, state.status)
    assertNull(state.leaveTab)
    assertEquals(listOf(USER_ID), repository.discards)
  }

  @Test
  fun confirmedDiscardKeepsTheFirstRequestedTab() = runTest {
    openBoard()
    vm.renameSoundboard("The long road")
    vm.requestLeave("Home")

    vm.requestLeave("Files")
    vm.requestLeave()

    assertTrue(state.isDiscardDialogVisible)
    assertEquals("Home", state.leaveTab)
    assertEquals(emptyList<String>(), repository.discards)

    vm.discard()
    runCurrent()

    assertEquals(SoundboardEditStatus.DISCARDED, state.status)
    assertEquals("Home", state.leaveTab)
    assertEquals(listOf(USER_ID), repository.discards)
  }

  @Test
  fun cleanLeaveDiscardsOnceEvenWhenCleanupFails() = runTest {
    openBoard()
    val result = CompletableDeferred<Result<Unit>>()
    repository.discardAction = { result.await() }

    vm.requestLeave()
    runCurrent()
    assertEquals(SoundboardEditStatus.DISCARDING, state.status)
    vm.discard()
    result.complete(Result.failure(SoundboardException(SoundboardError.STORAGE_FULL)))
    runCurrent()
    vm.discard()
    assertEquals(SoundboardEditStatus.DISCARDED, state.status)
    assertEquals(listOf(USER_ID), repository.discards)
  }

  @Test
  fun loadingAgainPreservesTheSavedState() = runTest {
    openBoard()
    vm.renameSoundboard("The long road")
    vm.save()
    runCurrent()
    val saved = state
    assertEquals(SoundboardEditStatus.SAVED, saved.status)

    vm.loadSoundboard(null)
    runCurrent()

    assertEquals(saved, state)
  }

  @Test
  fun loadingAnotherBoardPreservesTheDiscardedTab() = runTest {
    openBoard()
    vm.requestLeave("Files")
    runCurrent()
    assertEquals(SoundboardEditStatus.DISCARDED, state.status)

    vm.loadSoundboard("another-board")
    runCurrent()

    assertEquals(SoundboardEditStatus.DISCARDED, state.status)
    assertEquals("Files", state.leaveTab)
  }

  @Test
  fun repeatedLoadDuringDiscardKeepsOneCleanupInProgress() = runTest {
    openBoard()
    val result = CompletableDeferred<Result<Unit>>()
    repository.discardAction = { result.await() }
    vm.discard()
    runCurrent()

    vm.loadSoundboard(BOARD_ID)
    runCurrent()

    assertEquals(SoundboardEditStatus.DISCARDING, state.status)
    assertEquals(listOf(USER_ID to BOARD_ID), repository.reads)
    assertEquals(listOf(USER_ID), repository.discards)
    result.complete(Result.success(Unit))
    runCurrent()
    assertEquals(SoundboardEditStatus.DISCARDED, state.status)
  }

  private fun TestScope.openBoard() {
    repository.boards[USER_ID to BOARD_ID] = board
    vm.loadSoundboard(BOARD_ID)
    runCurrent()
  }

  private class EditorAuth : AuthRepository {
    val users = MutableStateFlow<AuthUser?>(AuthUser(USER_ID, null, null))
    override var authState: Flow<AuthUser?> = users

    override suspend fun signUpWithEmail(
        email: String,
        password: String,
        username: String,
    ): AuthResult<AuthUser> = error("Editor cannot sign up")

    override suspend fun signInWithEmail(email: String, password: String): AuthResult<AuthUser> =
        error("Editor cannot sign in")

    override suspend fun signInWithGoogle(idToken: String): AuthResult<AuthUser> =
        error("Editor cannot sign in")

    override suspend fun signOut(): AuthResult<Unit> = error("Editor cannot sign out")
  }

  private class EditorRepository : SoundboardRepository {
    val boards = mutableMapOf<Pair<String, String>, Soundboard>()
    val reads = mutableListOf<Pair<String, String>>()
    val saves = mutableListOf<Pair<String, Soundboard>>()
    val imports = mutableListOf<Pair<String, Uri>>()
    val discards = mutableListOf<String>()
    var generatedIds = 0
    var readFailure: Exception? = null
    var importAction: suspend () -> Result<ImportedAudio> = { error("Unexpected import") }
    var saveAction: suspend () -> Result<Unit> = { Result.success(Unit) }
    var discardAction: suspend () -> Result<Unit> = { Result.success(Unit) }

    override fun getNewSoundboardId(): String {
      generatedIds++
      return NEW_BOARD
    }

    override fun observeSoundboards(userId: String): Flow<List<Soundboard>> =
        error("Editor observes only the requested board")

    override fun observeSoundboard(userId: String, soundboardId: String): Flow<Soundboard?> = flow {
      val key = userId to soundboardId
      reads.add(key)
      readFailure?.let { throw it }
      emit(boards[key])
    }

    override suspend fun importAudio(userId: String, source: Uri): Result<ImportedAudio> {
      imports.add(userId to source)
      return importAction()
    }

    override suspend fun saveSoundboard(userId: String, soundboard: Soundboard): Result<Unit> {
      saves.add(userId to soundboard)
      return saveAction()
    }

    override suspend fun saveVolumes(
        userId: String,
        soundboardId: String,
        ambienceVolume: Float,
        effectsVolume: Float,
    ): Result<Unit> = Result.failure(SoundboardException(SoundboardError.UNKNOWN))

    override suspend fun deleteSoundboard(userId: String, soundboardId: String): Result<Unit> =
        error("Editor cannot delete boards")

    override suspend fun discardUnsavedImports(userId: String): Result<Unit> {
      discards.add(userId)
      return discardAction()
    }
  }

  private companion object {
    const val NEW_BOARD = "new-board"
    const val NEW_PLAYLIST = "new-playlist"
    val fire = AmbienceTrack("Fire", audio(FIRE))
    val crowd = AmbienceTrack("Crowd", audio(CROWD))
    val tavern = AmbiencePlaylist(TAVERN, "Tavern", listOf(fire, crowd))
    val dungeon = AmbiencePlaylist(DUNGEON, "Dungeon")
    val board =
        Soundboard(
            BOARD_ID,
            "The Sunken Crown",
            listOf(tavern, dungeon),
            listOf(effect(SWORD), effect(THUNDER)),
        )
  }
}
