// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import com.github.se.jdrnexus.model.gameManagement.GameActivityEntry
import com.github.se.jdrnexus.model.gameManagement.GameLoreEntry
import com.github.se.jdrnexus.model.gameManagement.GameSessionRepository
import com.github.se.jdrnexus.model.gameManagement.GameSessionSnapshot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * Holds a campaign's session, lore and activity in memory for GM ViewModel tests. Each field set to
 * a failure makes the matching call fail; [sessionWriteGate] holds a session save until completed.
 */
class FakeGameSessionRepository : GameSessionRepository {
  val session = MutableStateFlow(GameSessionSnapshot())
  val lore = MutableStateFlow<List<GameLoreEntry>>(emptyList())
  val activityEntries = MutableStateFlow<List<GameActivityEntry>>(emptyList())
  val savedSessions = mutableListOf<GameSessionSnapshot>()
  var sessionWriteAttempts = 0
  var sessionWriteGate: CompletableDeferred<Unit>? = null
  /** When true, emits the saved session before the save finishes, as Firestore's local write. */
  var emitBeforeSave = false
  var sessionWriteFailure: Throwable? = null
  var loreWriteFailure: Throwable? = null
  var loreWriteException: Exception? = null
  var loreObservationFailure: Throwable? = null
  var visibilityWriteException: Exception? = null
  var activityFailure: Throwable? = null
  var sessionObservationFailure: Throwable? = null
  var activityObservationFailure: Throwable? = null
  var activityLoadException: Exception? = null
  var activityHistory: List<GameActivityEntry> = emptyList()

  override fun observeSession(groupId: String): Flow<GameSessionSnapshot> =
      sessionObservationFailure?.let { failure -> flow { throw failure } } ?: session.asStateFlow()

  override suspend fun saveSession(
      groupId: String,
      session: GameSessionSnapshot,
  ): Result<Unit> {
    sessionWriteAttempts++
    if (emitBeforeSave) this.session.value = session
    sessionWriteGate?.await()
    sessionWriteFailure?.let {
      return Result.failure(it)
    }
    savedSessions += session
    this.session.value = session
    return Result.success(Unit)
  }

  override fun observeLore(groupId: String): Flow<List<GameLoreEntry>> =
      loreObservationFailure?.let { failure -> flow { throw failure } } ?: lore.asStateFlow()

  override fun observeSharedLore(groupId: String): Flow<List<GameLoreEntry>> =
      lore.asStateFlow().map { entries -> entries.filter { it.isShared } }

  override suspend fun saveLore(groupId: String, lore: GameLoreEntry): Result<Unit> {
    loreWriteException?.let { throw it }
    loreWriteFailure?.let {
      return Result.failure(it)
    }
    this.lore.value = this.lore.value.filterNot { it.id == lore.id } + lore
    return Result.success(Unit)
  }

  override suspend fun setLoreVisibility(
      groupId: String,
      documentId: String,
      isShared: Boolean,
  ): Result<Unit> {
    visibilityWriteException?.let { throw it }
    loreWriteFailure?.let {
      return Result.failure(it)
    }
    lore.value = lore.value.map { if (it.id == documentId) it.copy(isShared = isShared) else it }
    return Result.success(Unit)
  }

  override suspend fun loadActivities(groupId: String): Result<List<GameActivityEntry>> {
    activityLoadException?.let { throw it }
    return activityFailure?.let { Result.failure(it) } ?: Result.success(activityHistory)
  }

  override fun observeActivities(groupId: String): Flow<List<GameActivityEntry>> =
      activityObservationFailure?.let { failure -> flow { throw failure } }
          ?: activityEntries.asStateFlow()

  override suspend fun recordActivity(
      groupId: String,
      userId: String,
      playerName: String,
      action: String,
      diceResult: String?,
  ): Result<Unit> {
    if (userId.isBlank() || playerName.isBlank() || action.isBlank()) {
      return Result.failure(IllegalArgumentException("Invalid activity."))
    }
    val entry =
        GameActivityEntry(
            id = "action-${activityEntries.value.size + 1}",
            userId = userId,
            playerName = playerName,
            action = action,
            diceResult = diceResult,
            timestamp = activityEntries.value.size.toLong(),
        )
    activityEntries.value = activityEntries.value + entry
    return Result.success(Unit)
  }
}
