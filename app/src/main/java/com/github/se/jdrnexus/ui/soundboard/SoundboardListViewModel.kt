// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.soundboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.soundboard.Soundboard
import com.github.se.jdrnexus.model.soundboard.SoundboardError
import com.github.se.jdrnexus.model.soundboard.SoundboardException
import com.github.se.jdrnexus.model.soundboard.SoundboardRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The signed-in user's soundboards, observed from [SoundboardRepository.observeSoundboards] as long
 * as the ViewModel lives. An account change reloads the list and drops the previous account's
 * dialog and pending deletion result.
 */
class SoundboardListViewModel(
    private val repository: SoundboardRepository,
    private val authRepository: AuthRepository,
) : ViewModel(), SoundboardListViewModelInterface {
  private val state = MutableStateFlow(SoundboardListUiState())
  override val uiState = state.asStateFlow()

  private var observation: Job? = null
  private var session = ListSession(userId = "")

  init {
    observe()
  }

  /** Starts observing the signed-in account's list from a loading state. */
  private fun observe() {
    observation?.cancel()
    state.value = SoundboardListUiState()
    observation = viewModelScope.launch {
      try {
        authRepository.authState
            .map { it?.uid.orEmpty() }
            .distinctUntilChanged()
            .collectLatest { userId -> observeList(userId) }
      } catch (failure: Exception) {
        currentCoroutineContext().ensureActive()
        show(emptyList(), SoundboardLoadState.Failed(failure.reason()))
      }
    }
  }

  private suspend fun observeList(userId: String) {
    session = ListSession(userId)
    state.value = SoundboardListUiState()
    if (userId.isBlank()) {
      show(emptyList(), SoundboardLoadState.Failed(SoundboardError.NOT_SIGNED_IN))
      return
    }
    try {
      repository.observeSoundboards(userId).collect { boards ->
        currentCoroutineContext().ensureActive()
        show(boards, if (boards.isEmpty()) SoundboardLoadState.Empty else SoundboardLoadState.Ready)
      }
    } catch (failure: Exception) {
      currentCoroutineContext().ensureActive()
      show(emptyList(), SoundboardLoadState.Failed(failure.reason()))
    }
  }

  /**
   * Shows [boards] and closes the dialog of a board removed elsewhere. A board being deleted keeps
   * its dialog until [confirmDelete] gets the result.
   */
  private fun show(boards: List<Soundboard>, loadState: SoundboardLoadState) {
    state.update { current ->
      val pending =
          current.pendingDeletion?.takeIf { board ->
            current.isDeleting || boards.any { it.id == board.id }
          }
      current.copy(
          soundboards = boards,
          loadState = loadState,
          pendingDeletion = pending,
          deleteError = current.deleteError.takeIf { pending != null },
      )
    }
  }

  override fun retry() {
    val current = state.value
    if (current.isDeleting || current.loadState !is SoundboardLoadState.Failed) return
    observe()
  }

  override fun requestDelete(soundboardId: String) {
    val current = state.value
    if (current.isDeleting) return
    val board = current.soundboards.firstOrNull { it.id == soundboardId } ?: return
    state.update { it.copy(pendingDeletion = board, deleteError = null) }
  }

  override fun dismissDelete() {
    if (state.value.isDeleting) return
    state.update { it.copy(pendingDeletion = null, deleteError = null) }
  }

  /**
   * Drops the result if the account changed or the list was reloaded meanwhile. A failure keeps the
   * dialog only while its board is still listed: a board already gone has nothing left to retry.
   */
  override fun confirmDelete() {
    val current = state.value
    val board = current.pendingDeletion ?: return
    if (current.isDeleting) return
    val deletion = session
    state.update { it.copy(isDeleting = true, deleteError = null) }
    viewModelScope.launch {
      val error =
          try {
            repository.deleteSoundboard(deletion.userId, board.id).getOrThrow()
            null
          } catch (failure: Exception) {
            failure.reason()
          }
      if (session !== deletion) return@launch
      state.update { current ->
        val keepDialog = error != null && current.soundboards.any { it.id == board.id }
        current.copy(
            pendingDeletion = current.pendingDeletion.takeIf { keepDialog },
            isDeleting = false,
            deleteError = error.takeIf { keepDialog },
        )
      }
    }
  }

  private fun Exception.reason(): SoundboardError =
      when (this) {
        is CancellationException -> throw this
        is SoundboardException -> error
        else -> SoundboardError.UNKNOWN
      }

  /** One observation of one account's list; a new one starts on each account change. */
  private class ListSession(val userId: String)
}
