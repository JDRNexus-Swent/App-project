// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <noreply@openai.com>
package com.github.se.jdrnexus.ui.game.player

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.connectivity.OfflineException
import com.github.se.jdrnexus.model.game.GameActivityEntry
import com.github.se.jdrnexus.model.game.GamePlayerCombatant
import com.github.se.jdrnexus.model.game.GameSessionRepository
import com.github.se.jdrnexus.model.game.GameSessionSnapshot
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.group.GroupRepository
import com.github.se.jdrnexus.model.sheet.codec.JDRFileJsonCodec
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import com.github.se.jdrnexus.model.workspace.observeGroupFiles
import com.github.se.jdrnexus.model.workspace.toEdit
import com.github.se.jdrnexus.ui.game.toActivityItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Loads a group's session for a player and lets them edit and save their own character sheet.
 *
 * The session combines the signed-in user ([AuthRepository.authState]), the group
 * ([GroupRepository.getGroupFlow]) and every file placed in the group, walking the folder tree from
 * the group root ([WorkspaceRepository.observeGroupFiles]). Hidden files and the content of hidden
 * folders are skipped. The first readable character file owned by the player is their character.
 *
 * The turn banner follows [GameSessionRepository.observeSession] and matches the current combatant
 * to the signed-in player and the displayed character sheet. Combat data can be unavailable while
 * the character sheet is displayed and edited.
 *
 * The group's activity feed ([GameSessionRepository.observeActivities]) is observed on its own, so
 * it never delays the character sheet. A failure is logged and shown with
 * [GamePlayerUiState.activityFeedFailed], and the feed retries on its own until it is back.
 *
 * When a remote update arrives while the character has unsaved local edits, the local edits are
 * kept until [saveCharacter] succeeds; otherwise the character always shows the latest version.
 *
 * Firebase access remains in the repository implementations; this ViewModel depends only on
 * repository interfaces.
 */
class GamePlayerViewModel(
    private val workspaceRepository: WorkspaceRepository,
    private val groupRepository: GroupRepository,
    private val authRepository: AuthRepository,
    private val sessionRepository: GameSessionRepository,
) : ViewModel(), GamePlayerInterfaceVM {
  private val _uiState = MutableStateFlow(GamePlayerUiState())
  override val uiState: StateFlow<GamePlayerUiState> = _uiState.asStateFlow()

  /** The one active session subscription; replaced by each [loadSession]. */
  private var sessionJob: Job? = null
  /** The one active activity feed subscription; replaced by each [loadSession]. */
  private var activityJob: Job? = null
  private var navigationSaveJob: Job? = null

  override fun loadSession(groupId: String) {
    val state = uiState.value
    // The screen calls this each time it reappears. Skip the reload while the session is live
    // (unsaved edits survive) or while edits are being saved before leaving.
    if (state.groupId == groupId && (sessionJob?.isActive == true || state.navigation != null)) {
      return
    }
    navigationSaveJob?.cancel()
    sessionJob?.cancel()
    _uiState.value = GamePlayerUiState(groupId = groupId, isLoading = true)
    observeActivityFeed(groupId)
    sessionJob = viewModelScope.launch {
      try {
        combine(
                authRepository.authState.map { it?.uid }.distinctUntilChanged(),
                groupRepository.getGroupFlow(groupId),
                workspaceRepository.observeGroupFiles(groupId).map { files ->
                  files.map { it.file }
                },
                observeCombatTurn(groupId),
            ) { userId, group, files, turn ->
              Snapshot(userId, group, files, turn)
            }
            .collect { applySnapshot(it) }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _uiState.update {
          it.copy(
              isLoading = false,
              error = e.toPlayerError(GamePlayerError.LOAD_ERROR),
              yourTurnRound = null,
          )
        }
      }
    }
  }

  override fun updateCharacterHp(current: Int) {
    val state = _uiState.value
    val sheet = state.character ?: return reportError(GamePlayerError.CHARACTER_REQUIRED_ERROR)
    val hp = sheet.character.hp
    val hpError =
        when {
          current < 0 -> GamePlayerError.CURRENT_HP_ERROR
          current > hp.max -> GamePlayerError.CURRENT_HP_EXCEEDS_MAX_ERROR
          else -> null
        }
    if (hpError != null) return _uiState.update { it.copy(hpError = hpError) }

    _uiState.value =
        state.copy(
            character =
                sheet.copy(
                    character = sheet.character.copy(hp = hp.copy(current = current)),
                    hasUnsavedChanges = true,
                ),
            error = null,
            hpError = null,
        )
  }

  override fun saveCharacter() {
    val state = _uiState.value
    if (state.isSaving) return
    val sheet = state.character ?: return reportError(GamePlayerError.CHARACTER_REQUIRED_ERROR)

    val content =
        try {
          JDRFileJsonCodec.serializeCharacter(sheet.character)
        } catch (e: Exception) {
          return reportError(e.toPlayerError(GamePlayerError.SAVE_ERROR))
        }
    val updatedFile = sheet.file.copy(content = content)

    _uiState.update { it.copy(isSaving = true, error = null) }
    viewModelScope.launch {
      try {
        workspaceRepository.updateFile(updatedFile.toEdit()).getOrThrow()
        _uiState.update { current ->
          current.copy(
              isSaving = false,
              character =
                  current.character?.let {
                    // Edits made while saving stay unsaved.
                    if (it.file.id == updatedFile.id && it.character == sheet.character) {
                      it.copy(file = updatedFile, hasUnsavedChanges = false)
                    } else it
                  },
          )
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _uiState.update {
          it.copy(isSaving = false, error = e.toPlayerError(GamePlayerError.SAVE_ERROR))
        }
      } finally {
        _uiState.update { current ->
          if (current.isSaving) current.copy(isSaving = false) else current
        }
      }
    }
  }

  override fun requestNavigation(destination: GamePlayerDestination) {
    if (uiState.value.navigation != null) return
    _uiState.update { it.copy(navigation = GamePlayerNavigation.Saving(destination)) }

    navigationSaveJob = viewModelScope.launch {
      val navigation =
          savePendingChanges()
              .fold(
                  onSuccess = { GamePlayerNavigation.Ready(destination) },
                  onFailure = { failure ->
                    GamePlayerNavigation.SaveFailed(
                        destination,
                        failure.toPlayerError(GamePlayerError.SAVE_ERROR),
                    )
                  },
              )
      _uiState.update { it.copy(navigation = navigation) }
    }
  }

  internal suspend fun savePendingChanges(): Result<Unit> {
    var state = uiState.value
    if (state.isSaving) {
      state = uiState.first { !it.isSaving }
      state.error?.let {
        return Result.failure(GamePlayerSaveException(it))
      }
    }
    while (state.character?.hasUnsavedChanges == true) {
      val attempted = state.character
      saveCharacter()
      state = uiState.first { !it.isSaving }
      state.error?.let {
        return Result.failure(GamePlayerSaveException(it))
      }
      if (state.character == attempted) {
        return Result.failure(GamePlayerSaveException(GamePlayerError.SAVE_ERROR))
      }
    }
    return Result.success(Unit)
  }

  override fun stayOnScreen() {
    _uiState.update {
      if (it.navigation is GamePlayerNavigation.SaveFailed) it.copy(navigation = null) else it
    }
  }

  override fun leaveAnyway() {
    _uiState.update {
      val failed = it.navigation as? GamePlayerNavigation.SaveFailed ?: return@update it
      it.copy(navigation = GamePlayerNavigation.Ready(failed.destination))
    }
  }

  override fun consumeNavigation(): GamePlayerDestination? {
    val ready = uiState.value.navigation as? GamePlayerNavigation.Ready ?: return null
    _uiState.update { it.copy(navigation = null) }
    return ready.destination
  }

  override fun dismissError() {
    _uiState.update { it.copy(error = null) }
  }

  private data class Snapshot(
      val userId: String?,
      val group: CampaignGroup?,
      val files: List<JDRFile>,
      val turn: CombatTurn?,
  )

  private data class CombatTurn(val ownerId: String, val sheetId: String, val round: Int)

  /**
   * Replaces the feed subscription with one for [groupId]. After a failure it keeps the entries
   * already shown, sets [GamePlayerUiState.activityFeedFailed] and tries again after
   * [retryDelayMillis].
   */
  private fun observeActivityFeed(groupId: String) {
    activityJob?.cancel()
    activityJob = viewModelScope.launch {
      // Inside flow {} so a call that throws is retried like a failing listener.
      flow { emitAll(sessionRepository.observeActivities(groupId)) }
          .retryWhen { failure, attempt ->
            if (failure is CancellationException || failure !is Exception) throw failure
            Log.w(TAG, "Unable to observe the group's activity feed", failure)
            _uiState.update { it.copy(activityFeedFailed = true) }
            delay(retryDelayMillis(attempt))
            true
          }
          .collect { entries ->
            _uiState.update {
              it.copy(
                  activityFeed = entries.map(GameActivityEntry::toActivityItem),
                  activityFeedFailed = false,
              )
            }
          }
    }
  }

  /** Emits only player turn changes and clears a stale turn while reconnecting after a failure. */
  private fun observeCombatTurn(groupId: String): Flow<CombatTurn?> = flow {
    emitAll(sessionRepository.observeSession(groupId))
  }
      .map { it.playerTurn() }
      .retryWhen { failure, attempt ->
        if (failure is CancellationException || failure !is Exception) throw failure
        Log.w(TAG, "Unable to observe the campaign's combat turn", failure)
        emit(null)
        delay(retryDelayMillis(attempt))
        true
      }
      .onStart { emit(null) }
      .distinctUntilChanged()

  /** The repository validates that only an active combat can have a current combatant. */
  private fun GameSessionSnapshot.playerTurn(): CombatTurn? {
    val combatant =
        combatants.find { it.id == currentCombatantId } as? GamePlayerCombatant ?: return null
    return CombatTurn(combatant.ownerId, combatant.sheetId, currentRound)
  }

  /** Maps one combined repository emission into screen state, keeping unsaved local edits. */
  private fun applySnapshot(snapshot: Snapshot) {
    val (userId, group, files, turn) = snapshot
    if (userId == null) return failSession(GamePlayerError.SIGNED_OUT_ERROR)
    if (group == null) return failSession(GamePlayerError.GROUP_NOT_FOUND_ERROR)

    _uiState.update { current ->
      val localEdit = current.character?.takeIf { it.hasUnsavedChanges }
      var character: SessionCharacter? = null
      for (file in files) {
        if (file.type != DocumentType.CHARACTER || file.ownerId != userId) continue
        try {
          character =
              localEdit?.takeIf { it.file.id == file.id }
                  ?: SessionCharacter(file, JDRFileJsonCodec.deserializeCharacter(file.content))
          break
        } catch (e: Exception) {
          // An unreadable sheet is skipped; the next readable one is used instead.
        }
      }

      current.copy(
          character = character,
          groupName = group.name,
          isLoading = false,
          error =
              current.error?.takeUnless {
                it == GamePlayerError.SIGNED_OUT_ERROR ||
                    it == GamePlayerError.GROUP_NOT_FOUND_ERROR
              },
          yourTurnRound =
              turn?.takeIf { it.ownerId == userId && it.sheetId == character?.file?.id }?.round,
      )
    }
  }

  private fun failSession(message: GamePlayerError) {
    _uiState.update {
      it.copy(
          character = null,
          groupName = null,
          isLoading = false,
          error = message,
          hpError = null,
          yourTurnRound = null,
      )
    }
  }

  private fun reportError(message: GamePlayerError) {
    _uiState.update { it.copy(error = message) }
  }

  internal companion object {
    private const val TAG = "GamePlayerViewModel"

    /** Wait before the first retry of a failed listener; it doubles after each further failure. */
    internal const val FIRST_RETRY_DELAY_MS = 1_000L
    /** Most doublings of [FIRST_RETRY_DELAY_MS]: retries never wait more than 32 s. */
    private const val MAX_RETRY_DOUBLINGS = 5

    /** Delay before retry number [attempt] (from 0) of a failed listener. */
    private fun retryDelayMillis(attempt: Long): Long =
        FIRST_RETRY_DELAY_MS shl attempt.coerceAtMost(MAX_RETRY_DOUBLINGS.toLong()).toInt()
  }
}

private fun Throwable.toPlayerError(fallback: GamePlayerError): GamePlayerError =
    when (this) {
      is GamePlayerSaveException -> error
      is OfflineException -> GamePlayerError.OFFLINE
      else -> fallback
    }

private class GamePlayerSaveException(val error: GamePlayerError) :
    IllegalStateException(error.name)
