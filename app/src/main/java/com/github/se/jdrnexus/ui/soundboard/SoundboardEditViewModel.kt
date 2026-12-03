// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.github.se.jdrnexus.ui.soundboard

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.jdrnexus.model.repository.AuthRepository
import com.github.se.jdrnexus.model.soundboard.AmbiencePlaylist
import com.github.se.jdrnexus.model.soundboard.AmbienceTrack
import com.github.se.jdrnexus.model.soundboard.ImportedAudio
import com.github.se.jdrnexus.model.soundboard.SoundEffect
import com.github.se.jdrnexus.model.soundboard.SoundEffectIcon
import com.github.se.jdrnexus.model.soundboard.Soundboard
import com.github.se.jdrnexus.model.soundboard.SoundboardError
import com.github.se.jdrnexus.model.soundboard.SoundboardException
import com.github.se.jdrnexus.model.soundboard.SoundboardRepository
import com.github.se.jdrnexus.ui.soundboard.SoundboardEditViewModelInterface.Companion.MAX_NAME_LENGTH
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Owns the draft for one editor visit. The screen calls its actions on the main thread. */
class SoundboardEditViewModel(
    private val repository: SoundboardRepository,
    private val authRepository: AuthRepository,
    private val newPlaylistId: () -> String = { UUID.randomUUID().toString() },
) : ViewModel(), SoundboardEditViewModelInterface {
  private val state = MutableStateFlow(SoundboardEditUiState())
  override val uiState = state.asStateFlow()

  private var requestedBoardId: String? = null
  private var accountObservation: Job? = null
  private var operation: Job? = null
  private var abandonedImportCleanup: Job? = null
  private var userId: String? = null
  private var original: Soundboard? = null
  private var hasImports = false

  override fun loadSoundboard(soundboardId: String?) {
    if (soundboardId == requestedBoardId && shouldKeepDraft()) return

    accountObservation?.cancel()
    requestedBoardId = soundboardId
    resetDraft()
    accountObservation = viewModelScope.launch {
      try {
        authRepository.authState
            .map { it?.uid.orEmpty() }
            .distinctUntilChanged()
            .collectLatest { accountId ->
              if (state.value.status.isFinished()) return@collectLatest
              resetDraft()
              abandonedImportCleanup?.join()
              if (accountId.isBlank()) {
                failLoad(SoundboardError.NOT_SIGNED_IN)
                return@collectLatest
              }
              userId = accountId
              try {
                val draft =
                    if (soundboardId == null) Soundboard(repository.getNewSoundboardId())
                    else readSavedBoard(accountId, soundboardId)
                currentCoroutineContext().ensureActive()
                original = draft
                publish(
                    SoundboardEditUiState(
                        draft = draft,
                        loadState = SoundboardEditLoadState.Ready,
                        nameError = draft.name.validationError().takeIf { soundboardId != null },
                    )
                )
              } catch (failure: Exception) {
                currentCoroutineContext().ensureActive()
                failLoad(failure.reason())
              }
            }
      } catch (failure: Exception) {
        currentCoroutineContext().ensureActive()
        if (!state.value.status.isFinished()) {
          resetDraft()
          failLoad(failure.reason())
        }
      }
    }
  }

  /**
   * Keeps the draft on a same-ID [loadSoundboard] call after rotation, including during an active
   * load or discard. A failed load can be retried, and a completed save or discard allows a fresh
   * session. Check the operation status first because a terminal save can still have a ready draft.
   */
  private fun shouldKeepDraft(): Boolean {
    val current = state.value
    return when {
      current.status.isFinished() -> false
      current.status == SoundboardEditStatus.DISCARDING -> true
      current.loadState == SoundboardEditLoadState.Ready -> true
      current.loadState == SoundboardEditLoadState.Loading -> accountObservation?.isActive == true
      else -> false
    }
  }

  override fun renameSoundboard(name: String) {
    val draft = editableDraft() ?: return
    publish(
        state.value.copy(
            draft = draft.copy(name = name),
            nameError = name.validationError(),
            error = clearSaveError(),
        )
    )
  }

  override fun addPlaylist(name: String) {
    val draft = editableDraft() ?: return
    val playlist = AmbiencePlaylist(newPlaylistId(), name)
    publish(
        state.value.copy(
            draft = draft.copy(playlists = draft.playlists + playlist),
            selectedPlaylistId = playlist.id,
            selectedTrackId = null,
            error = clearSaveError(),
        )
    )
  }

  override fun selectPlaylist(playlistId: String) {
    val draft = editableDraft() ?: return
    if (
        draft.playlists.none { it.id == playlistId } || state.value.selectedPlaylistId == playlistId
    ) {
      return
    }
    publish(state.value.copy(selectedPlaylistId = playlistId, selectedTrackId = null))
  }

  override fun renamePlaylist(playlistId: String, name: String) =
      editPlaylist(playlistId) { it.copy(name = name) }

  override fun removePlaylist(playlistId: String) = editDraft { draft ->
    draft.copy(playlists = draft.playlists.filterNot { it.id == playlistId })
  }

  override fun movePlaylist(playlistId: String, toIndex: Int) = editDraft { draft ->
    val fromIndex = draft.playlists.indexOfFirst { it.id == playlistId }
    draft.copy(playlists = draft.playlists.moveTo(fromIndex, toIndex))
  }

  override fun selectTrack(audioId: String) {
    val draft = editableDraft() ?: return
    val playlist = draft.playlists.firstOrNull { it.id == state.value.selectedPlaylistId }
    if (playlist?.tracks?.any { it.audio.id == audioId } == true) {
      publish(state.value.copy(selectedTrackId = audioId))
    }
  }

  override fun importTrack(playlistId: String, source: Uri) {
    if (state.value.draft?.playlists?.any { it.id == playlistId } != true) return
    importAudio(
        source,
        SoundboardEditStatus.IMPORTING_TRACK,
        { SoundboardEditError.ImportTrack(it) },
    ) { draft, imported ->
      draft.copy(
          playlists =
              draft.playlists.map {
                if (it.id == playlistId) {
                  it.copy(tracks = it.tracks + AmbienceTrack(imported.name, imported.audio))
                } else it
              }
      )
    }
  }

  override fun renameTrack(playlistId: String, audioId: String, name: String) =
      editPlaylist(playlistId) { playlist ->
        playlist.copy(
            tracks =
                playlist.tracks.map { if (it.audio.id == audioId) it.copy(name = name) else it }
        )
      }

  override fun removeTrack(playlistId: String, audioId: String) =
      editPlaylist(playlistId) { playlist ->
        playlist.copy(tracks = playlist.tracks.filterNot { it.audio.id == audioId })
      }

  override fun moveTrack(playlistId: String, audioId: String, toIndex: Int) =
      editPlaylist(playlistId) { playlist ->
        val fromIndex = playlist.tracks.indexOfFirst { it.audio.id == audioId }
        playlist.copy(tracks = playlist.tracks.moveTo(fromIndex, toIndex))
      }

  override fun importSoundEffect(source: Uri) =
      importAudio(
          source,
          SoundboardEditStatus.IMPORTING_EFFECT,
          { SoundboardEditError.ImportEffect(it) },
      ) { draft, imported ->
        draft.copy(effects = draft.effects + SoundEffect(imported.name, imported.audio))
      }

  override fun renameSoundEffect(audioId: String, name: String) =
      editEffect(audioId) { it.copy(name = name) }

  override fun setSoundEffectIcon(audioId: String, icon: SoundEffectIcon) =
      editEffect(audioId) { it.copy(icon = icon) }

  override fun removeSoundEffect(audioId: String) = editDraft { draft ->
    draft.copy(effects = draft.effects.filterNot { it.audio.id == audioId })
  }

  override fun moveSoundEffect(audioId: String, toIndex: Int) = editDraft { draft ->
    val fromIndex = draft.effects.indexOfFirst { it.audio.id == audioId }
    draft.copy(effects = draft.effects.moveTo(fromIndex, toIndex))
  }

  /** Saves the current draft directly through the repository. */
  override fun save() {
    val draft = state.value.draft ?: return
    val accountId = userId ?: return
    if (!state.value.canSave) return
    publish(state.value.copy(status = SoundboardEditStatus.SAVING, error = null))
    operation = viewModelScope.launch {
      try {
        repository.saveSoundboard(accountId, draft).getOrThrow()
        currentCoroutineContext().ensureActive()
        original = draft
        hasImports = false
        publish(state.value.copy(status = SoundboardEditStatus.SAVED))
      } catch (failure: Exception) {
        currentCoroutineContext().ensureActive()
        finishWithError(SoundboardEditError.Save(failure.reason()))
      }
    }
  }

  override fun requestLeave(tab: String?) {
    val current = state.value
    if (current.status != SoundboardEditStatus.IDLE || current.isDiscardDialogVisible) return
    if (current.hasUnsavedChanges) {
      publish(current.copy(leaveTab = tab, isDiscardDialogVisible = true))
    } else {
      publish(current.copy(leaveTab = tab))
      discard()
    }
  }

  override fun dismissDiscardDialog() {
    publish(state.value.copy(isDiscardDialogVisible = false, leaveTab = null))
  }

  override fun discard() {
    if (state.value.status != SoundboardEditStatus.IDLE) return
    val accountId = userId
    val leaveTab = state.value.leaveTab
    accountObservation?.cancel()
    publish(
        state.value.copy(
            status = SoundboardEditStatus.DISCARDING,
            isDiscardDialogVisible = false,
            error = null,
        )
    )
    operation = viewModelScope.launch {
      if (accountId != null) discardImports(accountId)
      currentCoroutineContext().ensureActive()
      original = null
      hasImports = false
      state.value =
          SoundboardEditUiState(status = SoundboardEditStatus.DISCARDED, leaveTab = leaveTab)
    }
  }

  private fun importAudio(
      source: Uri,
      status: SoundboardEditStatus,
      error: (SoundboardError) -> SoundboardEditError,
      append: (Soundboard, ImportedAudio) -> Soundboard,
  ) {
    val accountId = userId ?: return
    if (state.value.status != SoundboardEditStatus.IDLE || state.value.draft == null) return
    publish(state.value.copy(status = status, error = null))
    operation = viewModelScope.launch {
      try {
        val imported = repository.importAudio(accountId, source).getOrThrow()
        currentCoroutineContext().ensureActive()
        hasImports = true
        val draft = checkNotNull(state.value.draft)
        publish(
            state.value.copy(draft = append(draft, imported), status = SoundboardEditStatus.IDLE)
        )
      } catch (failure: Exception) {
        currentCoroutineContext().ensureActive()
        finishWithError(error(failure.reason()))
      }
    }
  }

  private suspend fun readSavedBoard(accountId: String, boardId: String): Soundboard {
    if (boardId.isBlank()) throw SoundboardException(SoundboardError.SOUNDBOARD_NOT_FOUND)
    return repository.observeSoundboard(accountId, boardId).first()
        ?: throw SoundboardException(SoundboardError.SOUNDBOARD_NOT_FOUND)
  }

  /**
   * Clears the current draft and cancels its operation. If an import completed or was in progress,
   * cleanup runs for the previous account after that operation and any earlier cleanup finish. The
   * next load waits for cleanup before opening an editable draft.
   */
  private fun resetDraft() {
    val previousOperation = operation
    previousOperation?.cancel()
    val previousAccount = userId
    if (previousAccount != null && (hasImports || state.value.status.isImporting())) {
      val previousCleanup = abandonedImportCleanup
      abandonedImportCleanup = viewModelScope.launch {
        previousCleanup?.join()
        previousOperation?.join()
        discardImports(previousAccount)
      }
    }
    userId = null
    original = null
    hasImports = false
    operation = null
    state.value = SoundboardEditUiState()
  }

  private suspend fun discardImports(accountId: String) {
    // Ignore the Result so leaving still works. The next save can remove unused copies.
    repository.discardUnsavedImports(accountId)
  }

  private fun failLoad(reason: SoundboardError) {
    state.value = SoundboardEditUiState(loadState = SoundboardEditLoadState.Failed(reason))
  }

  private fun finishWithError(error: SoundboardEditError) {
    publish(state.value.copy(status = SoundboardEditStatus.IDLE, error = error))
  }

  private fun editableDraft(): Soundboard? =
      state.value.draft.takeIf {
        state.value.status == SoundboardEditStatus.IDLE || state.value.status.isImporting()
      }

  private fun editDraft(transform: (Soundboard) -> Soundboard) {
    val draft = editableDraft() ?: return
    val updated = transform(draft)
    if (updated != draft) publish(state.value.copy(draft = updated, error = clearSaveError()))
  }

  private fun editPlaylist(id: String, transform: (AmbiencePlaylist) -> AmbiencePlaylist) =
      editDraft { draft ->
        draft.copy(playlists = draft.playlists.map { if (it.id == id) transform(it) else it })
      }

  private fun editEffect(audioId: String, transform: (SoundEffect) -> SoundEffect) =
      editDraft { draft ->
        draft.copy(
            effects = draft.effects.map { if (it.audio.id == audioId) transform(it) else it }
        )
      }

  private fun clearSaveError() = state.value.error.takeUnless { it is SoundboardEditError.Save }

  /**
   * Recomputes selection, [SoundboardEditUiState.hasUnsavedChanges], and
   * [SoundboardEditUiState.canSave] before emitting [next]. Route every open-draft update through
   * this method. Full resets can publish a fresh state directly.
   */
  private fun publish(next: SoundboardEditUiState) {
    val draft = next.draft
    val playlists = draft?.playlists.orEmpty()
    val playlist =
        playlists.firstOrNull { it.id == next.selectedPlaylistId } ?: playlists.firstOrNull()
    val trackId =
        next.selectedTrackId.takeIf { id ->
          playlist?.id == next.selectedPlaylistId &&
              playlist?.tracks?.any { it.audio.id == id } == true
        }
    val dirty = hasImports || draft != original
    state.value =
        next.copy(
            selectedPlaylistId = playlist?.id,
            selectedTrackId = trackId,
            hasUnsavedChanges = dirty,
            canSave =
                next.status == SoundboardEditStatus.IDLE && dirty && draft?.hasValidNames() == true,
        )
  }

  private fun String.validationError(): SoundboardNameError? {
    val trimmed = trim()
    return when {
      trimmed.isEmpty() -> SoundboardNameError.EMPTY
      trimmed.length > MAX_NAME_LENGTH -> SoundboardNameError.TOO_LONG
      else -> null
    }
  }

  private fun Soundboard.hasValidNames() =
      name.validationError() == null &&
          playlists.all {
            it.name.isNotBlank() && it.tracks.all { track -> track.name.isNotBlank() }
          } &&
          effects.all { it.name.isNotBlank() }

  private fun SoundboardEditStatus.isImporting() =
      this == SoundboardEditStatus.IMPORTING_TRACK || this == SoundboardEditStatus.IMPORTING_EFFECT

  private fun SoundboardEditStatus.isFinished() =
      this == SoundboardEditStatus.SAVED || this == SoundboardEditStatus.DISCARDED

  private fun Exception.reason(): SoundboardError {
    if (this is CancellationException) throw this
    return (this as? SoundboardException)?.error ?: SoundboardError.UNKNOWN
  }

  private fun <T> List<T>.moveTo(fromIndex: Int, toIndex: Int): List<T> {
    if (fromIndex !in indices || toIndex !in indices || fromIndex == toIndex) return this
    return toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
  }
}
