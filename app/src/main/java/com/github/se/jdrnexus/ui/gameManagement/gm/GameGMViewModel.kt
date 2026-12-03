// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.gm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.github.se.jdrnexus.codec.JDRFileCodecException
import com.github.se.jdrnexus.codec.JDRFileJsonCodec
import com.github.se.jdrnexus.model.filerepresentation.CharacterHealthPoints
import com.github.se.jdrnexus.model.filerepresentation.LoreSection
import com.github.se.jdrnexus.model.filerepresentation.characterSheetSummary
import com.github.se.jdrnexus.model.gameManagement.GameActivityEntry
import com.github.se.jdrnexus.model.gameManagement.GameCombatNPC
import com.github.se.jdrnexus.model.gameManagement.GameCombatant
import com.github.se.jdrnexus.model.gameManagement.GameLoreEntry
import com.github.se.jdrnexus.model.gameManagement.GameNpc
import com.github.se.jdrnexus.model.gameManagement.GamePlayerCombatant
import com.github.se.jdrnexus.model.gameManagement.GameSessionRepository
import com.github.se.jdrnexus.model.gameManagement.GameSessionSnapshot
import com.github.se.jdrnexus.model.gameManagement.inTurnOrder
import com.github.se.jdrnexus.model.gameManagement.withCombatEnded
import com.github.se.jdrnexus.model.gameManagement.withCombatStarted
import com.github.se.jdrnexus.model.gameManagement.withCombatant
import com.github.se.jdrnexus.model.gameManagement.withInitiative
import com.github.se.jdrnexus.model.gameManagement.withNextTurn
import com.github.se.jdrnexus.model.gameManagement.withoutCombatant
import com.github.se.jdrnexus.model.personalSpace.CampaignGroup
import com.github.se.jdrnexus.model.personalSpace.DocumentType
import com.github.se.jdrnexus.model.personalSpace.GroupFile
import com.github.se.jdrnexus.model.personalSpace.GroupRepository
import com.github.se.jdrnexus.model.personalSpace.JDRFile
import com.github.se.jdrnexus.model.personalSpace.WorkspaceRepository
import com.github.se.jdrnexus.model.personalSpace.observeGroupFiles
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
) : ViewModelProvider.Factory {

  @Suppress("UNCHECKED_CAST")
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    if (modelClass.isAssignableFrom(GameViewModelGMViewModel::class.java)) {
      return GameViewModelGMViewModel(
          sessionRepository,
          workspaceRepository,
          groupRepository,
          groupId,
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
 */
class GameViewModelGMViewModel(
    private val sessionRepository: GameSessionRepository,
    private val workspaceRepository: WorkspaceRepository,
    private val groupRepository: GroupRepository,
    private val groupId: String,
) : ViewModel(), GameViewModelGM {

  private val _uiState = MutableStateFlow(GameViewModelGMUiState(isLoading = true))
  override val uiState: StateFlow<GameViewModelGMUiState> = _uiState.asStateFlow()

  private val writeMutex = Mutex()
  private var sessionJob: Job? = null
  private var loreJob: Job? = null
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
  private var loreLoaded = false
  private var activityLoaded = false
  private var sheetsLoaded = false
  private var groupDocumentsLoaded = false

  init {
    observeSession()
    observeLoreDocuments()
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
              ?: throw IllegalArgumentException(PLAYER_SHEET_NOT_FOUND_ERROR)
      require(session.combatants.none { it is GamePlayerCombatant && it.sheetId == sheetId }) {
        PLAYER_ALREADY_IN_COMBAT_ERROR
      }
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
              ?: throw IllegalArgumentException(ENEMY_SHEET_NOT_FOUND_ERROR)
      val character = sheet.character ?: throw IllegalArgumentException(UNREADABLE_SHEET_ERROR)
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
      require(enemy.id.isNotBlank()) { "Enemy ID cannot be empty." }
      require(enemy.name.isNotBlank()) { "Enemy name cannot be empty." }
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
    mutateSession { session -> session.withCombatStarted() }
  }

  override fun endCombat() {
    mutateSession { session -> session.withCombatEnded() }
  }

  override fun loadActivityFeed() {
    activityLoaded = false
    refreshLoading()
    viewModelScope.launch {
      _uiState.update { it.copy(error = "") }
      try {
        sessionRepository
            .loadActivities(groupId)
            .fold(
                onSuccess = { rolls -> setActivityFeed(rolls) },
                onFailure = { failure -> reportError(failure, ACTIVITY_LOAD_ERROR) },
            )
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (failure: Exception) {
        reportError(failure, ACTIVITY_LOAD_ERROR)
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
            reportError(failure, ACTIVITY_SYNC_ERROR)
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
      require(npc.id.isNotBlank()) { "NPC ID cannot be empty." }
      require(npc.name.isNotBlank()) { "NPC name cannot be empty." }
      require(session.npcs.none { it.id == npc.id }) { "NPC already exists." }
      session.copy(npcs = session.npcs + npc.toRepositoryNpc())
    }
  }

  override fun updateNPC(npcId: String, updatedNPC: Npc) {
    mutateSession { session ->
      require(updatedNPC.id == npcId) { "NPC ID cannot be changed." }
      require(updatedNPC.name.isNotBlank()) { "NPC name cannot be empty." }
      require(session.npcs.any { it.id == npcId }) { "NPC was not found." }
      session.copy(
          npcs = session.npcs.map { if (it.id == npcId) updatedNPC.toRepositoryNpc() else it }
      )
    }
  }

  override fun removeNPC(npcId: String) {
    mutateSession { session -> session.copy(npcs = session.npcs.filterNot { it.id == npcId }) }
  }

  override fun loadLoreDocuments() {
    observeLoreDocuments()
  }

  override fun selectLoreDocument(documentId: String) {
    _uiState.update { state ->
      state.copy(
          selectedLoreDocument = state.loreDocuments.find { it.id == documentId },
          hasUnsavedLoreChanges = false,
      )
    }
  }

  override fun updateLoreTitle(title: String) {
    updateSelectedLoreDocument { document ->
      document.copy(lore = document.lore.copy(title = title))
    }
  }

  override fun addLoreSection(title: String, description: String) {
    if (title.isBlank()) {
      reportError(IllegalArgumentException(LORE_SECTION_TITLE_ERROR), LORE_EDIT_ERROR)
      return
    }
    val section = LoreSection(UUID.randomUUID().toString(), title, description)
    updateSelectedLoreDocument { document ->
      document.copy(lore = document.lore.copy(sections = document.lore.sections + section))
    }
  }

  override fun updateLoreSectionTitle(sectionID: String, title: String) {
    updateLoreSection(sectionID) { it.copy(title = title) }
  }

  override fun updateLoreSectionDescription(sectionID: String, description: String) {
    updateLoreSection(sectionID) { it.copy(description = description) }
  }

  override fun removeLoreSection(sectionID: String) {
    updateSelectedLoreDocument { document ->
      if (document.lore.sections.none { it.sectionID == sectionID }) {
        reportError(IllegalArgumentException(LORE_SECTION_NOT_FOUND_ERROR), LORE_EDIT_ERROR)
        null
      } else {
        document.copy(
            lore =
                document.lore.copy(
                    sections = document.lore.sections.filterNot { it.sectionID == sectionID }
                )
        )
      }
    }
  }

  override fun saveLoreDocument(document: LoreDocument) {
    viewModelScope.launch {
      if (document.id.isBlank() || document.lore.title.isBlank()) {
        reportError(IllegalArgumentException("Lore ID and title are required."), LORE_SAVE_ERROR)
        return@launch
      }
      try {
        sessionRepository
            .saveLore(groupId, document.toRepositoryLore())
            .fold(
                onSuccess = {
                  _uiState.update { state ->
                    val documents =
                        state.loreDocuments.filterNot { it.id == document.id } + document
                    val selected =
                        if (state.selectedLoreDocument?.id == document.id) document
                        else state.selectedLoreDocument
                    state.copy(
                        loreDocuments = documents,
                        selectedLoreDocument = selected,
                        hasUnsavedLoreChanges =
                            if (state.selectedLoreDocument?.id == document.id) false
                            else state.hasUnsavedLoreChanges,
                        error = "",
                    )
                  }
                },
                onFailure = { failure -> reportError(failure, LORE_SAVE_ERROR) },
            )
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (failure: Exception) {
        reportError(failure, LORE_SAVE_ERROR)
      }
    }
  }

  override fun setLoreVisibility(documentId: String, isShared: Boolean) {
    viewModelScope.launch {
      if (_uiState.value.loreDocuments.none { it.id == documentId }) {
        reportError(IllegalArgumentException("Lore document was not found."), LORE_VISIBILITY_ERROR)
        return@launch
      }
      try {
        sessionRepository
            .setLoreVisibility(groupId, documentId, isShared)
            .fold(
                onSuccess = {
                  _uiState.update { state ->
                    val documents =
                        state.loreDocuments.map {
                          if (it.id == documentId) it.copy(isShared = isShared) else it
                        }
                    val selected =
                        state.selectedLoreDocument?.let {
                          if (it.id == documentId) it.copy(isShared = isShared) else it
                        }
                    state.copy(
                        loreDocuments = documents,
                        selectedLoreDocument = selected,
                        error = "",
                    )
                  }
                },
                onFailure = { failure -> reportError(failure, LORE_VISIBILITY_ERROR) },
            )
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (failure: Exception) {
        reportError(failure, LORE_VISIBILITY_ERROR)
      }
    }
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
            reportError(failure, SESSION_LOAD_ERROR)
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

  /** Observes campaign lore and updates the document list while preserving the selection. */
  private fun observeLoreDocuments() {
    if (loreJob?.isActive == true) return
    loreLoaded = false
    refreshLoading()
    loreJob = viewModelScope.launch {
      sessionRepository
          .observeLore(groupId)
          .catch { failure ->
            reportError(failure, LORE_LOAD_ERROR)
            markLoreLoaded()
          }
          .collect { entries ->
            _uiState.update { state ->
              val documents = entries.map { it.toUiLore() }
              state.copy(
                  loreDocuments = documents,
                  selectedLoreDocument =
                      state.selectedLoreDocument?.let { selected ->
                        if (state.hasUnsavedLoreChanges) selected
                        else documents.find { it.id == selected.id }
                      },
              )
            }
            markLoreLoaded()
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
            reportError(failure, SHEETS_LOAD_ERROR)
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
            error = GROUP_NOT_FOUND_ERROR,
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
   * Changes are rejected until the session is loaded; failures are reported in the UI state.
   *
   * @return The job running the change, which completes once the change is saved or rejected.
   */
  private fun mutateSession(change: (GameSessionSnapshot) -> GameSessionSnapshot): Job {
    return viewModelScope.launch {
      // ensures thread safety
      writeMutex.withLock {
        if (!sessionLoaded) {
          reportError(IllegalStateException("Campaign session is not loaded."), SESSION_SAVE_ERROR)
          return@withLock
        }
        val current = session
        try {
          val updated = change(current)
          updated.validate()
          if (updated == current) return@withLock
          sessionRepository
              .saveSession(groupId, updated)
              .fold(
                  onSuccess = {
                    session = updated
                    _uiState.update { it.withSession(updated).copy(error = "") }
                  },
                  onFailure = { failure -> reportError(failure, SESSION_SAVE_ERROR) },
              )
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (failure: Exception) {
          reportError(failure, SESSION_SAVE_ERROR)
        }
      }
    }
  }

  /** Maps repository activity entries to UI items and updates the activity feed. */
  private fun setActivityFeed(entries: List<GameActivityEntry>) {
    val activities = entries.map { entry ->
      ActivityItem(
          id = entry.id,
          playerName = entry.playerName,
          action = entry.action,
          diceResult = entry.diceResult,
          timestamp = entry.timestamp,
      )
    }
    _uiState.update { it.copy(activityFeed = activities) }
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

  /** Marks campaign lore as loaded and refreshes the screen loading state. */
  private fun markLoreLoaded() {
    loreLoaded = true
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
   * Keeps the screen loading until the session, lore, activity feed, character sheets and group
   * documents have all loaded.
   */
  private fun refreshLoading() {
    _uiState.update {
      it.copy(
          isLoading =
              !(sessionLoadCompleted &&
                  loreLoaded &&
                  activityLoaded &&
                  sheetsLoaded &&
                  groupDocumentsLoaded)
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

  /** Exposes a failure message in the UI state, using [fallback] when none is available. */
  private fun reportError(failure: Throwable, fallback: String) {
    val message = failure.message?.takeIf(String::isNotBlank) ?: fallback
    _uiState.update { it.copy(error = message) }
  }

  private fun updateLoreSection(sectionID: String, transform: (LoreSection) -> LoreSection) {
    updateSelectedLoreDocument { document ->
      if (document.lore.sections.none { it.sectionID == sectionID }) {
        reportError(IllegalArgumentException(LORE_SECTION_NOT_FOUND_ERROR), LORE_EDIT_ERROR)
        null
      } else {
        document.copy(
            lore =
                document.lore.copy(
                    sections =
                        document.lore.sections.map { section ->
                          if (section.sectionID == sectionID) transform(section) else section
                        }
                )
        )
      }
    }
  }

  private fun updateSelectedLoreDocument(transform: (LoreDocument) -> LoreDocument?) {
    val state = _uiState.value
    val document =
        state.selectedLoreDocument
            ?: return reportError(
                IllegalStateException(LORE_DOCUMENT_REQUIRED_ERROR),
                LORE_EDIT_ERROR,
            )
    val updated = transform(document) ?: return
    _uiState.value =
        state.copy(
            selectedLoreDocument = updated,
            hasUnsavedLoreChanges = true,
            error = "",
        )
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

  /** Converts this UI lore document to its repository model. */
  private fun LoreDocument.toRepositoryLore() = GameLoreEntry(id, lore, isShared)

  /** Converts this repository lore entry to its UI model. */
  private fun GameLoreEntry.toUiLore() = LoreDocument(id, lore, isShared)

  internal companion object {
    const val SESSION_LOAD_ERROR = "Failed to load the campaign session."
    const val SESSION_SAVE_ERROR = "Failed to save the campaign session."
    const val LORE_LOAD_ERROR = "Failed to load campaign lore."
    const val LORE_EDIT_ERROR = "Failed to edit campaign lore."
    const val LORE_SAVE_ERROR = "Failed to save campaign lore."
    const val LORE_DOCUMENT_REQUIRED_ERROR = "Select a lore document before editing."
    const val LORE_SECTION_TITLE_ERROR = "Lore section title cannot be empty."
    const val LORE_SECTION_NOT_FOUND_ERROR = "Lore section was not found."
    const val LORE_VISIBILITY_ERROR = "Failed to update lore visibility."
    const val ACTIVITY_LOAD_ERROR = "Failed to load the activity feed."
    const val ACTIVITY_SYNC_ERROR = "Failed to synchronize the activity feed."
    const val SHEETS_LOAD_ERROR = "Failed to load the group's character sheets."
    const val GROUP_NOT_FOUND_ERROR = "This group no longer exists."
    const val PLAYER_SHEET_NOT_FOUND_ERROR = "This player character is not in the group."
    const val ENEMY_SHEET_NOT_FOUND_ERROR = "This enemy sheet is not in the group."
    const val PLAYER_ALREADY_IN_COMBAT_ERROR = "This player character is already in the combat."
    const val UNREADABLE_SHEET_ERROR = "This character sheet cannot be read."
  }
}
