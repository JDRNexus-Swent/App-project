// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.game.gm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.github.se.jdrnexus.model.connectivity.ConnectivityRepository
import com.github.se.jdrnexus.model.connectivity.OfflineException
import com.github.se.jdrnexus.model.connectivity.failWhenOffline
import com.github.se.jdrnexus.model.connectivity.isOnlineIn
import com.github.se.jdrnexus.model.game.GameActivityEntry
import com.github.se.jdrnexus.model.game.GameCombatNPC
import com.github.se.jdrnexus.model.game.GameCombatant
import com.github.se.jdrnexus.model.game.GameNpc
import com.github.se.jdrnexus.model.game.GamePlayerCombatant
import com.github.se.jdrnexus.model.game.GameSessionError
import com.github.se.jdrnexus.model.game.GameSessionException
import com.github.se.jdrnexus.model.game.GameSessionRepository
import com.github.se.jdrnexus.model.game.GameSessionSnapshot
import com.github.se.jdrnexus.model.game.inTurnOrder
import com.github.se.jdrnexus.model.game.withCombatEnded
import com.github.se.jdrnexus.model.game.withCombatStarted
import com.github.se.jdrnexus.model.game.withCombatant
import com.github.se.jdrnexus.model.game.withInitiative
import com.github.se.jdrnexus.model.game.withNextTurn
import com.github.se.jdrnexus.model.game.withoutCombatant
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.group.GroupRepository
import com.github.se.jdrnexus.model.sheet.CharacterHealthPoints
import com.github.se.jdrnexus.model.sheet.characterSheetSummary
import com.github.se.jdrnexus.model.sheet.codec.JDRFileCodecException
import com.github.se.jdrnexus.model.sheet.codec.JDRFileJsonCodec
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.GroupFile
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import com.github.se.jdrnexus.model.workspace.observeGroupFiles
import com.github.se.jdrnexus.ui.game.toActivityItem
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Factory for creating a GM session ViewModel with repository interfaces. */
class GameViewModelGMViewModelFactory(
    private val sessionRepository: GameSessionRepository,
    private val workspaceRepository: WorkspaceRepository,
    private val groupRepository: GroupRepository,
    private val groupId: String,
    private val connectivityRepository: ConnectivityRepository,
) : ViewModelProvider.Factory {

  @Suppress("UNCHECKED_CAST")
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    if (modelClass.isAssignableFrom(GameViewModelGMViewModel::class.java)) {
      return GameViewModelGMViewModel(
          sessionRepository,
          workspaceRepository,
          groupRepository,
          groupId,
          connectivityRepository,
      )
          as T
    }
    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
  }
}

/**
 * Coordinates the GM screen with repository-backed campaign state.
 *
 * Writes are serialized and only reflected in the UI after the repository accepts them. Firestore
 * rules remain the authority for GM-only writes; failed permission checks are exposed as UI errors.
 *
 * The combat is built from the character sheets placed in the group, read through
 * [WorkspaceRepository.observeGroupFiles] with hidden ones included: the players' sheets join as
 * player characters, the Game Master's own sheets are copied as enemies. The turn rules live in
 * `CombatTurns.kt`.
 *
 * The group's lore and character sheets, hidden ones included, are also read through
 * [WorkspaceRepository.observeGroupFiles] for the group documents section, and only shown, never
 * written.
 *
 * Saving a change needs the server: while [connectivityRepository] reports the device offline, no
 * change is sent and the error is [GameSessionError.OFFLINE]. If the connection drops during a
 * save, the save stops with the same error, so the next change is never stuck behind it.
 */
class GameViewModelGMViewModel(
    private val sessionRepository: GameSessionRepository,
    private val workspaceRepository: WorkspaceRepository,
    private val groupRepository: GroupRepository,
    private val groupId: String,
    private val connectivityRepository: ConnectivityRepository,
) : ViewModel(), GameViewModelGM {

  private val _uiState = MutableStateFlow(GameViewModelGMUiState(isLoading = true))
  override val uiState: StateFlow<GameViewModelGMUiState> = _uiState.asStateFlow()

  override val isOnline: StateFlow<Boolean> = connectivityRepository.isOnlineIn(viewModelScope)

  private val writeMutex = Mutex()
  private var sessionJob: Job? = null
  private var activityJob: Job? = null
  private var sheetsJob: Job? = null
  private var groupDocumentsJob: Job? = null
  /**
   * The last session received or saved. Changes start from it rather than from [uiState], which
   * shows the combatants sorted and so loses the order they were added in.
   */
  private var session = GameSessionSnapshot()
  private var sessionLoaded = false
  private var sessionLoadCompleted = false
  private var activityLoaded = false
  private var sheetsLoaded = false
  private var groupDocumentsLoaded = false

  init {
    observeSession()
    observeActivityFeed()
    observeCombatSheets()
    loadGroupDocuments()
  }

  override fun startGame() {
    val state = _uiState.value
    if (state.isGameStarted || state.isStartingGame) return
    _uiState.update { it.copy(isStartingGame = true) }
    // The save can end in several ways, including before it starts: clear the flag for all of them.
    mutateSession { session -> session.copy(isGameStarted = true) }
        .invokeOnCompletion { _uiState.update { it.copy(isStartingGame = false) } }
  }

  override fun addPlayerCombatant(sheetId: String, initiative: Int) {
    mutateSession { session ->
      val sheet =
          _uiState.value.playerSheets.find { it.sheetId == sheetId }
              ?: throw GameSessionException(GameSessionError.PLAYER_SHEET_NOT_FOUND)
      if (session.combatants.any { it is GamePlayerCombatant && it.sheetId == sheetId })
          throw GameSessionException(GameSessionError.PLAYER_ALREADY_IN_COMBAT)
      session.withCombatant(
          GamePlayerCombatant(
              id = UUID.randomUUID().toString(),
              sheetId = sheet.sheetId,
              ownerId = sheet.ownerId,
              name = sheet.name,
              initiative = initiative,
          )
      )
    }
  }

  override fun addEnemyFromSheet(sheetId: String, initiative: Int) {
    mutateSession { session ->
      val sheet =
          _uiState.value.enemySheets.find { it.sheetId == sheetId }
              ?: throw GameSessionException(GameSessionError.ENEMY_SHEET_NOT_FOUND)
      val character =
          sheet.character ?: throw GameSessionException(GameSessionError.UNREADABLE_SHEET)
      session.withCombatant(
          GameCombatNPC(
              id = UUID.randomUUID().toString(),
              character = character,
              initiative = initiative,
              sourceSheetId = sheet.sheetId,
          )
      )
    }
  }

  override fun addEnemy(enemy: CombatNPC) {
    mutateSession { session ->
      if (enemy.id.isBlank()) throw GameSessionException(GameSessionError.ENEMY_ID_REQUIRED)
      if (enemy.name.isBlank()) throw GameSessionException(GameSessionError.ENEMY_NAME_REQUIRED)
      session.withCombatant(enemy.toRepositoryCombatant())
    }
  }

  override fun updateInitiative(combatantId: String, initiative: Int) {
    mutateSession { session -> session.withInitiative(combatantId, initiative) }
  }

  override fun removeCombatant(combatantId: String) {
    mutateSession { session -> session.withoutCombatant(combatantId) }
  }

  override fun updateEnemyHP(enemyId: String, change: Int) {
    mutateSession { session ->
      val enemy =
          session.combatants.find { it.id == enemyId } as? GameCombatNPC
              ?: return@mutateSession session
      val hp =
          (enemy.character.hp.current.toLong() + change)
              .coerceIn(0L, enemy.character.hp.max.toLong())
              .toInt()
      val updatedEnemy =
          enemy.copy(
              character =
                  enemy.character.copy(
                      hp = CharacterHealthPoints(hp, enemy.character.hp.max),
                  )
          )
      session.copy(
          combatants = session.combatants.map { if (it.id == enemyId) updatedEnemy else it }
      )
    }
  }

  override fun nextTurn() {
    if (_uiState.value.isAdvancingTurn) return
    _uiState.update { it.copy(isAdvancingTurn = true) }
    // As for startGame: clear the flag however the save ends, including before it starts.
    mutateSession { session -> session.withNextTurn() }
        .invokeOnCompletion { _uiState.update { it.copy(isAdvancingTurn = false) } }
  }

  override fun startCombat() {
    changeCombat { session -> session.withCombatStarted() }
  }

  override fun endCombat() {
    changeCombat { session -> session.withCombatEnded() }
  }

  /**
   * Starts or ends the combat with [change], ignoring the call while the previous start or end is
   * still being saved, so a double tap does not fail with "Combat is already active.".
   */
  private fun changeCombat(change: (GameSessionSnapshot) -> GameSessionSnapshot) {
    if (_uiState.value.isChangingCombat) return
    _uiState.update { it.copy(isChangingCombat = true) }
    // As for startGame: clear the flag however the save ends, including before it starts.
    mutateSession(change).invokeOnCompletion {
      _uiState.update { it.copy(isChangingCombat = false) }
    }
  }

  override fun loadActivityFeed() {
    activityLoaded = false
    refreshLoading()
    viewModelScope.launch {
      _uiState.update { it.copy(error = null) }
      try {
        sessionRepository
            .loadActivities(groupId)
            .fold(
                onSuccess = { rolls -> setActivityFeed(rolls) },
                onFailure = { failure ->
                  reportActivityFeedError(failure, GameSessionError.ACTIVITY_LOAD)
                },
            )
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (failure: Exception) {
        reportActivityFeedError(failure, GameSessionError.ACTIVITY_LOAD)
      } finally {
        markActivityLoaded()
      }
    }
  }

  override fun observeActivityFeed() {
    if (activityJob?.isActive == true) return
    activityLoaded = false
    refreshLoading()
    activityJob = viewModelScope.launch {
      sessionRepository
          .observeActivities(groupId)
          .catch { failure ->
            reportActivityFeedError(failure, GameSessionError.ACTIVITY_SYNC)
            markActivityLoaded()
          }
          .collect { rolls ->
            setActivityFeed(rolls)
            markActivityLoaded()
          }
    }
  }

  override fun loadNPCs() {
    observeSession()
  }

  override fun addNPC(npc: Npc) {
    mutateSession { session ->
      if (npc.id.isBlank()) throw GameSessionException(GameSessionError.NPC_ID_REQUIRED)
      if (npc.name.isBlank()) throw GameSessionException(GameSessionError.NPC_NAME_REQUIRED)
      if (session.npcs.any { it.id == npc.id })
          throw GameSessionException(GameSessionError.NPC_EXISTS)
      session.copy(npcs = session.npcs + npc.toRepositoryNpc())
    }
  }

  override fun updateNPC(npcId: String, updatedNPC: Npc) {
    mutateSession { session ->
      if (updatedNPC.id != npcId) throw GameSessionException(GameSessionError.NPC_ID_CHANGED)
      if (updatedNPC.name.isBlank()) throw GameSessionException(GameSessionError.NPC_NAME_REQUIRED)
      if (session.npcs.none { it.id == npcId })
          throw GameSessionException(GameSessionError.NPC_NOT_FOUND)
      session.copy(
          npcs = session.npcs.map { if (it.id == npcId) updatedNPC.toRepositoryNpc() else it }
      )
    }
  }

  override fun removeNPC(npcId: String) {
    mutateSession { session -> session.copy(npcs = session.npcs.filterNot { it.id == npcId }) }
  }

  override fun loadGroupDocuments() {
    if (groupDocumentsJob?.isActive == true) return
    // Only the first load counts in isLoading: a retry leaves the rest of the screen usable.
    groupDocumentsJob = viewModelScope.launch {
      workspaceRepository
          .observeGroupFiles(groupId, includeHidden = true)
          .catch { _ ->
            _uiState.update { it.copy(groupDocumentsLoadFailed = true) }
            markGroupDocumentsLoaded()
          }
          .collect { files ->
            val documents =
                files
                    .mapNotNull { it.toGroupDocument() }
                    .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, GroupDocument::name))
            _uiState.update {
              it.copy(groupDocuments = documents, groupDocumentsLoadFailed = false)
            }
            markGroupDocumentsLoaded()
          }
    }
  }

  /** Observes the campaign session and updates the UI state as snapshots arrive. */
  private fun observeSession() {
    if (sessionJob?.isActive == true) return
    sessionLoaded = false
    sessionLoadCompleted = false
    refreshLoading()
    sessionJob = viewModelScope.launch {
      sessionRepository
          .observeSession(groupId)
          .catch { failure ->
            reportError(failure, GameSessionError.SESSION_LOAD)
            markSessionLoadCompleted()
          }
          .collect { session ->
            this@GameViewModelGMViewModel.session = session
            _uiState.update { state ->
              // Firestore sends the started flag as soon as Start game begins saving. Keep the old
              // value until mutateSession applies the saved session, so it shows only on success.
              val updated = state.withSession(session)
              if (state.isStartingGame) updated.copy(isGameStarted = state.isGameStarted)
              else updated
            }
            markSessionLoaded()
          }
    }
  }

  /**
   * Observes the character sheets placed in the group, hidden ones included, and splits them into
   * the players' sheets and the Game Master's own sheets.
   */
  private fun observeCombatSheets() {
    if (sheetsJob?.isActive == true) return
    sheetsLoaded = false
    refreshLoading()
    sheetsJob = viewModelScope.launch {
      combine(
              groupRepository.getGroupFlow(groupId),
              workspaceRepository.observeGroupFiles(groupId, includeHidden = true).map { files ->
                files.map { it.file }
              },
          ) { group, files ->
            group to files
          }
          .catch { failure ->
            reportError(failure, GameSessionError.SHEETS_LOAD)
            markSheetsLoaded()
          }
          .collect { (group, files) ->
            setCombatSheets(group, files)
            markSheetsLoaded()
          }
    }
  }

  private fun setCombatSheets(group: CampaignGroup?, files: List<JDRFile>) {
    if (group == null) {
      _uiState.update {
        it.copy(
            playerSheets = emptyList(),
            enemySheets = emptyList(),
            error = GameSessionError.GROUP_NOT_FOUND,
        )
      }
      return
    }
    val sheets =
        files
            .filter { it.type == DocumentType.CHARACTER }
            .map { it.toCombatSheet() }
            .sortedBy { it.name.lowercase() }
    _uiState.update {
      it.copy(
          playerSheets =
              sheets.filter { sheet ->
                sheet.ownerId != group.gameMasterId && sheet.ownerId in group.participantIds
              },
          enemySheets = sheets.filter { sheet -> sheet.ownerId == group.gameMasterId },
      )
    }
  }

  /**
   * Serializes a session change, validates the resulting snapshot, and saves it to the repository.
   *
   * Changes are rejected until the session is loaded, and not sent while the device is offline;
   * failures are reported in the UI state.
   *
   * @return The job running the change, which completes once the change is saved or rejected.
   */
  private fun mutateSession(change: (GameSessionSnapshot) -> GameSessionSnapshot): Job {
    return viewModelScope.launch {
      // ensures thread safety
      writeMutex.withLock {
        if (!sessionLoaded) {
          _uiState.update { it.copy(error = GameSessionError.SESSION_NOT_LOADED) }
          return@withLock
        }
        val current = session
        try {
          val updated = change(current)
          updated.validate()
          if (updated == current) return@withLock
          // Offline, the save would wait for the server forever and hold the mutex.
          connectivityRepository.isOnline
              .failWhenOffline { sessionRepository.saveSession(groupId, updated) }
              .fold(
                  onSuccess = {
                    session = updated
                    _uiState.update { it.withSession(updated).copy(error = null) }
                  },
                  onFailure = { failure ->
                    reportError(failure, GameSessionError.SESSION_SAVE, keepValidation = true)
                  },
              )
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (failure: Exception) {
          reportError(failure, GameSessionError.SESSION_SAVE, keepValidation = true)
        }
      }
    }
  }

  /** Maps repository activity entries to UI items and updates the activity feed. */
  private fun setActivityFeed(entries: List<GameActivityEntry>) {
    _uiState.update {
      it.copy(
          activityFeed = entries.map(GameActivityEntry::toActivityItem),
          activityFeedFailed = false,
      )
    }
  }

  /** Shows the feed's [failure] in its section and in the screen's error, with its retry. */
  private fun reportActivityFeedError(failure: Throwable, fallback: GameSessionError) {
    reportError(failure, fallback)
    _uiState.update { it.copy(activityFeedFailed = true) }
  }

  /** Marks a session snapshot as available for mutations and finishes initial loading. */
  private fun markSessionLoaded() {
    sessionLoaded = true
    markSessionLoadCompleted()
  }

  /** Finishes initial loading without implying that a session snapshot was received. */
  private fun markSessionLoadCompleted() {
    sessionLoadCompleted = true
    refreshLoading()
  }

  /** Marks the group's character sheets as loaded and refreshes the screen loading state. */
  private fun markSheetsLoaded() {
    sheetsLoaded = true
    refreshLoading()
  }

  /** Marks the activity feed as loaded and refreshes the screen loading state. */
  private fun markActivityLoaded() {
    activityLoaded = true
    refreshLoading()
  }

  /** Marks the group's documents as loaded and refreshes the screen loading state. */
  private fun markGroupDocumentsLoaded() {
    groupDocumentsLoaded = true
    refreshLoading()
  }

  /**
   * Keeps the screen loading until the session, activity feed, character sheets and group documents
   * have all loaded.
   */
  private fun refreshLoading() {
    _uiState.update {
      it.copy(
          isLoading =
              !(sessionLoadCompleted && activityLoaded && sheetsLoaded && groupDocumentsLoaded)
      )
    }
  }

  /**
   * Decodes this lore or character sheet for the reader; null for any other type. A sheet whose
   * content cannot be decoded is kept without content, so the reader can say it is unreadable.
   */
  private fun GroupFile.toGroupDocument(): GroupDocument? {
    val document = GroupDocument(file.id, file.name, file.type, isHidden)
    return try {
      when (file.type) {
        DocumentType.TEXT -> document.copy(lore = JDRFileJsonCodec.deserializeLore(file.content))
        DocumentType.CHARACTER ->
            document.copy(character = JDRFileJsonCodec.deserializeCharacter(file.content))
        else -> null
      }
    } catch (e: JDRFileCodecException) {
      document
    }
  }

  /**
   * Exposes [failure] in the UI state. Offline failures show [GameSessionError.OFFLINE]; a
   * [GameSessionException] keeps its own error when [keepValidation] is true (changes made by the
   * Game Master); anything else shows [fallback].
   */
  private fun reportError(
      failure: Throwable,
      fallback: GameSessionError,
      keepValidation: Boolean = false,
  ) {
    val error =
        when {
          failure is OfflineException -> GameSessionError.OFFLINE
          keepValidation && failure is GameSessionException -> failure.error
          else -> fallback
        }
    _uiState.update { it.copy(error = error) }
  }

  /** Copies session data into this UI state while preserving unrelated screen state. */
  private fun GameViewModelGMUiState.withSession(session: GameSessionSnapshot) =
      copy(
          combatants = session.combatants.inTurnOrder().map { it.toUiCombatant() },
          currentCombatantId = session.currentCombatantId,
          isCombatActive = session.isCombatActive,
          currentRound = session.currentRound,
          npcs = session.npcs.map { it.toUiNpc() },
          isGameStarted = session.isGameStarted,
      )

  /** Converts this UI enemy to its repository model. */
  private fun CombatNPC.toRepositoryCombatant() =
      GameCombatNPC(id, character, initiative, sourceSheetId)

  /** Converts this repository combatant to its UI model. */
  private fun GameCombatant.toUiCombatant(): Combatant =
      when (this) {
        is GamePlayerCombatant -> PlayerCombatant(id, sheetId, ownerId, name, initiative)
        is GameCombatNPC -> CombatNPC(id, character, initiative, sourceSheetId)
      }

  /**
   * Reads this group file as a combat sheet. The name follows the group workspace cards
   * ([characterSheetSummary]): the trimmed sheet name, or the file name when it is blank or the
   * sheet cannot be read. An unreadable sheet gives a null character.
   */
  private fun JDRFile.toCombatSheet(): CombatSheet {
    val character =
        try {
          JDRFileJsonCodec.deserializeCharacter(content)
        } catch (_: JDRFileCodecException) {
          null
        }
    return CombatSheet(
        sheetId = id,
        ownerId = ownerId,
        name = characterSheetSummary(content).name ?: name,
        character = character,
    )
  }

  /** Converts this UI NPC to its repository model. */
  private fun Npc.toRepositoryNpc() = GameNpc(id, name, portraitUrl, information)

  /** Converts this repository NPC to its UI model. */
  private fun GameNpc.toUiNpc() = Npc(id, name, portraitUrl, information)
}
