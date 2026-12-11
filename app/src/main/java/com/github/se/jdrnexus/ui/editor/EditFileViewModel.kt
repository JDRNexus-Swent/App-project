// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthRepositoryProvider
import com.github.se.jdrnexus.model.group.GroupRepository
import com.github.se.jdrnexus.model.sheet.CharacterAction
import com.github.se.jdrnexus.model.sheet.CharacterFile
import com.github.se.jdrnexus.model.sheet.CharacterStat
import com.github.se.jdrnexus.model.sheet.DEFAULT_CHARACTER_NAME
import com.github.se.jdrnexus.model.sheet.DEFAULT_LORE_NAME
import com.github.se.jdrnexus.model.sheet.LoreFile
import com.github.se.jdrnexus.model.sheet.LoreSection
import com.github.se.jdrnexus.model.sheet.codec.JDRFileCodecException
import com.github.se.jdrnexus.model.sheet.codec.JDRFileJsonCodec
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import com.github.se.jdrnexus.model.workspace.WorkspaceRepositoryProvider
import com.github.se.jdrnexus.model.workspace.toEdit
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class EditFileViewModel(
    workspaceRepository: WorkspaceRepository? = null,
    groupRepository: GroupRepository? = null,
    private val authRepository: AuthRepository? = null,
) : ViewModel(), EditFileInterfaceVM {
  private val repository by lazy { workspaceRepository ?: WorkspaceRepositoryProvider.repository }
  private val groups = groupRepository
  private val auth by lazy { authRepository ?: AuthRepositoryProvider.repository }

  private val _uiState = MutableStateFlow(EditFileUiState())
  override val uiState: StateFlow<EditFileUiState> = _uiState.asStateFlow()

  private var loadJob: Job? = null

  override fun loadFile(fileId: String, groupId: String?) {
    loadJob?.cancel()
    _uiState.value = EditFileUiState(isLoading = true)
    loadJob = viewModelScope.launch {
      val file =
          try {
            repository.getFile(fileId).getOrThrow()
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            _uiState.value =
                EditFileUiState(error = e.message?.takeIf(String::isNotBlank) ?: LOAD_ERROR)
            return@launch
          }

      if (file == null) {
        _uiState.value = EditFileUiState(error = FILE_NOT_FOUND)
        return@launch
      }

      try {
        val (character, lore) =
            when (file.type) {
              DocumentType.CHARACTER -> JDRFileJsonCodec.deserializeCharacter(file.content) to null
              DocumentType.TEXT -> null to JDRFileJsonCodec.deserializeLore(file.content)
              DocumentType.FOLDER,
              DocumentType.GROUP_ROOT,
              DocumentType.IMAGE -> throw IllegalArgumentException(FOLDER_ERROR)
            }
        val loadedState =
            EditFileUiState(
                file = file,
                character = character,
                lore = lore,
                savedCharacter = character,
                savedLore = lore,
                isReadOnly = groupId != null && !canEditInGroup(file, groupId),
            )
        _uiState.value = loadedState.copy(fieldErrors = collectFieldErrors(loadedState))
      } catch (e: CancellationException) {
        throw e
      } catch (e: JDRFileCodecException) {
        _uiState.value = EditFileUiState(file = file, error = e.message)
      } catch (e: IllegalArgumentException) {
        _uiState.value =
            EditFileUiState(
                file = file,
                error = e.message?.takeIf(String::isNotBlank) ?: INVALID_JSON_ERROR,
            )
      } catch (_: Exception) {
        _uiState.value = EditFileUiState(file = file, error = INVALID_JSON_ERROR)
      }
    }
  }

  override fun updateCharacterName(name: String) {
    if (!ensureEditable()) return
    mutateCharacter { it.copy(name = name) }
  }

  override fun onAddStatNameChange(name: String) {
    updateRequiredDraftName(name, EditFileField.NewCharacterStatName, STAT_NAME_ERROR) {
      it.copy(newStatName = name)
    }
  }

  override fun onAddStatValueChange(value: String) {
    if (!ensureEditable()) return
    _uiState.update { it.copy(newStatValue = value) }
    val field = EditFileField.NewCharacterStatValue
    if (value.toDoubleOrNull()?.isFinite() != true) rejectField(field, STAT_VALUE_ERROR)
    else _uiState.update { it.copy(fieldErrors = it.fieldErrors - field) }
  }

  override fun onAddActionNameChange(name: String) {
    updateRequiredDraftName(name, EditFileField.NewCharacterActionName, ACTION_NAME_ERROR) {
      it.copy(newActionName = name)
    }
  }

  override fun onAddActionDescriptionChange(description: String) {
    if (!ensureEditable()) return
    _uiState.update { it.copy(newActionDescription = description) }
  }

  // The HP fields store every number typed, even out of bounds: the field then shows exactly what
  // is stored, and mutateCharacter derives the bound errors from it through collectFieldErrors,
  // which also blocks saveJDRfile until they are fixed.
  override fun updateCharacterCurrentHp(current: Int) {
    if (!ensureEditable()) return
    mutateCharacter(clearFieldErrors = setOf(EditFileField.CharacterCurrentHp)) {
      it.copy(hp = it.hp.copy(current = current))
    }
  }

  override fun updateCharacterMaxHp(max: Int) {
    if (!ensureEditable()) return
    mutateCharacter(
        clearFieldErrors = setOf(EditFileField.CharacterCurrentHp, EditFileField.CharacterMaxHp)
    ) {
      it.copy(hp = it.hp.copy(max = max))
    }
  }

  override fun addCharacterStat() {
    if (!ensureEditable()) return
    val state = _uiState.value
    val name = state.newStatName.trim()
    val value = state.newStatValue.toDoubleOrNull() ?: Double.NaN
    val errors = buildMap {
      if (name.isBlank()) put(EditFileField.NewCharacterStatName, STAT_NAME_ERROR)
      if (!value.isFinite()) put(EditFileField.NewCharacterStatValue, STAT_VALUE_ERROR)
    }
    if (errors.isNotEmpty()) {
      _uiState.update {
        it.copy(error = null, isSaved = false, fieldErrors = it.fieldErrors + errors)
      }
      return
    }

    if (state.character == null) return reportError(CHARACTER_REQUIRED_ERROR)
    val statID = UUID.randomUUID().toString()
    mutateCharacter(
        clearFieldErrors =
            setOf(EditFileField.NewCharacterStatName, EditFileField.NewCharacterStatValue)
    ) { character ->
      character.copy(
          stats = character.stats + CharacterStat(statID = statID, name = name, value = value)
      )
    }
    _uiState.update { it.copy(newStatName = "", newStatValue = "") }
  }

  override fun updateCharacterStatName(statID: String, name: String) {
    if (!ensureEditable()) return
    mutateCharacter(clearFieldErrors = setOf(EditFileField.CharacterStatName(statID))) { character
      ->
      when {
        character.stats.none { it.statID == statID } -> reject(STAT_NOT_FOUND_ERROR)
        name.isBlank() -> rejectField(EditFileField.CharacterStatName(statID), STAT_NAME_ERROR)
        else ->
            character.copy(
                stats =
                    character.stats.map { if (it.statID == statID) it.copy(name = name) else it }
            )
      }
    }
  }

  override fun updateCharacterStatValue(statID: String, value: Double) {
    if (!ensureEditable()) return
    mutateCharacter(clearFieldErrors = setOf(EditFileField.CharacterStatValue(statID))) { character
      ->
      when {
        !value.isFinite() -> rejectField(EditFileField.CharacterStatValue(statID), STAT_VALUE_ERROR)
        character.stats.none { it.statID == statID } -> reject(STAT_NOT_FOUND_ERROR)
        else ->
            character.copy(
                stats =
                    character.stats.map { if (it.statID == statID) it.copy(value = value) else it }
            )
      }
    }
  }

  override fun removeCharacterStat(statID: String) {
    if (!ensureEditable()) return
    mutateCharacter(
        clearFieldErrors =
            setOf(
                EditFileField.CharacterStatName(statID),
                EditFileField.CharacterStatValue(statID),
            )
    ) { character ->
      if (character.stats.none { it.statID == statID }) reject(STAT_NOT_FOUND_ERROR)
      else character.copy(stats = character.stats.filterNot { it.statID == statID })
    }
  }

  override fun addCharacterAction() {
    if (!ensureEditable()) return
    val state = _uiState.value
    val name = state.newActionName.trim()
    val description = state.newActionDescription
    if (name.isBlank()) {
      rejectField(EditFileField.NewCharacterActionName, ACTION_NAME_ERROR)
      return
    }
    if (state.character == null) return reportError(CHARACTER_REQUIRED_ERROR)
    val actionID = UUID.randomUUID().toString()
    mutateCharacter(clearFieldErrors = setOf(EditFileField.NewCharacterActionName)) { character ->
      character.copy(actions = character.actions + CharacterAction(actionID, name, description))
    }
    _uiState.update { it.copy(newActionName = "", newActionDescription = "") }
  }

  override fun updateCharacterActionName(actionID: String, name: String) {
    if (!ensureEditable()) return
    mutateCharacter(clearFieldErrors = setOf(EditFileField.CharacterActionName(actionID))) {
        character ->
      when {
        character.actions.none { it.actionID == actionID } -> reject(ACTION_NOT_FOUND_ERROR)
        name.isBlank() ->
            rejectField(EditFileField.CharacterActionName(actionID), ACTION_NAME_ERROR)
        else ->
            character.copy(
                actions =
                    character.actions.map {
                      if (it.actionID == actionID) it.copy(name = name) else it
                    }
            )
      }
    }
  }

  override fun updateCharacterActionDescription(actionID: String, description: String) {
    if (!ensureEditable()) return
    mutateCharacter { character ->
      if (character.actions.none { it.actionID == actionID }) reject(ACTION_NOT_FOUND_ERROR)
      else {
        character.copy(
            actions =
                character.actions.map {
                  if (it.actionID == actionID) it.copy(description = description) else it
                }
        )
      }
    }
  }

  override fun removeCharacterAction(actionID: String) {
    if (!ensureEditable()) return
    mutateCharacter(clearFieldErrors = setOf(EditFileField.CharacterActionName(actionID))) {
        character ->
      if (character.actions.none { it.actionID == actionID }) reject(ACTION_NOT_FOUND_ERROR)
      else character.copy(actions = character.actions.filterNot { it.actionID == actionID })
    }
  }

  override fun updateLoreTitle(title: String) {
    if (!ensureEditable()) return
    mutateLore { it.copy(title = title) }
  }

  override fun onAddLoreSectionTitleChange(title: String) {
    updateRequiredDraftName(title, EditFileField.NewLoreSectionTitle, LORE_SECTION_TITLE_ERROR) {
      it.copy(newSectionTitle = title)
    }
  }

  override fun onAddLoreSectionDescriptionChange(description: String) {
    if (!ensureEditable()) return
    _uiState.update { it.copy(newSectionDescription = description) }
  }

  override fun addLoreSection() {
    if (!ensureEditable()) return
    val state = _uiState.value
    val lore = state.lore ?: return reportError(LORE_REQUIRED_ERROR)
    val title = state.newSectionTitle.trim()
    val field = EditFileField.NewLoreSectionTitle
    if (title.isBlank()) {
      rejectField(field, LORE_SECTION_TITLE_ERROR)
      return
    }
    val section = LoreSection(UUID.randomUUID().toString(), title, state.newSectionDescription)
    _uiState.value =
        state.copy(
            lore = lore.copy(sections = lore.sections + section),
            newSectionTitle = "",
            newSectionDescription = "",
            fieldErrors = state.fieldErrors - field,
            error = null,
            isSaved = false,
        )
  }

  override fun updateLoreSectionTitle(sectionID: String, title: String) {
    if (!ensureEditable()) return
    updateLoreSection(sectionID, setOf(EditFileField.LoreSectionTitle(sectionID))) {
      it.copy(title = title)
    }
  }

  override fun updateLoreSectionDescription(sectionID: String, description: String) {
    if (!ensureEditable()) return
    updateLoreSection(sectionID) { it.copy(description = description) }
  }

  override fun removeLoreSection(sectionID: String) {
    if (!ensureEditable()) return
    mutateLore(clearFieldErrors = setOf(EditFileField.LoreSectionTitle(sectionID))) { lore ->
      if (lore.sections.none { it.sectionID == sectionID }) reject(SECTION_NOT_FOUND_ERROR)
      else lore.copy(sections = lore.sections.filterNot { it.sectionID == sectionID })
    }
  }

  override fun saveJDRfile() {
    if (!ensureEditable()) return
    val state = _uiState.value
    if (state.isSaving) return

    val generalValidationError = validateForSave(state)
    if (generalValidationError != null) {
      reportError(generalValidationError)
      return
    }
    val fieldErrors = state.fieldErrors + collectFieldErrors(state)
    if (fieldErrors.keys.any { it !in DRAFT_FIELDS }) {
      _uiState.update { it.copy(error = null, isSaved = false, fieldErrors = fieldErrors) }
      return
    }

    val file = state.file ?: return reportError(LOAD_BEFORE_SAVE_ERROR)
    val content =
        try {
          when (file.type) {
            DocumentType.CHARACTER -> JDRFileJsonCodec.serializeCharacter(state.character)
            DocumentType.TEXT -> JDRFileJsonCodec.serializeLore(state.lore)
            DocumentType.FOLDER,
            DocumentType.GROUP_ROOT,
            DocumentType.IMAGE -> return reportError(FOLDER_ERROR)
          }
        } catch (e: JDRFileCodecException) {
          return reportError(e.message ?: SAVE_ERROR)
        } catch (e: Exception) {
          return reportError(e.message?.takeIf(String::isNotBlank) ?: SAVE_ERROR)
        }

    // The file name mirrors the sheet's name or the lore's title, so lists and search show what the
    // sheet shows.
    val name =
        when (file.type) {
          DocumentType.CHARACTER ->
              state.character?.name?.trim()?.ifEmpty { null } ?: DEFAULT_CHARACTER_NAME
          DocumentType.TEXT -> state.lore?.title?.trim()?.ifEmpty { null } ?: DEFAULT_LORE_NAME
          else -> file.name
        }
    val updatedFile = file.copy(name = name, content = content)
    _uiState.update { it.copy(isSaving = true, isSaved = false, error = null) }
    viewModelScope.launch {
      try {
        repository.updateFile(updatedFile.toEdit()).getOrThrow()
        _uiState.update { current ->
          current.copy(
              file = updatedFile,
              // What was written, not what is shown: edits made during the save stay unsaved.
              savedCharacter = state.character,
              savedLore = state.lore,
              isSaving = false,
              isSaved =
                  current.character == state.character &&
                      current.lore == state.lore &&
                      !hasDraftChanged(state, current),
              error = null,
          )
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: JDRFileCodecException) {
        _uiState.update {
          it.copy(
              isSaving = false,
              isSaved = false,
              error = e.message,
          )
        }
      } catch (e: Exception) {
        _uiState.update {
          it.copy(
              isSaving = false,
              isSaved = false,
              error = e.message?.takeIf(String::isNotBlank) ?: SAVE_ERROR,
          )
        }
      } finally {
        _uiState.update { current ->
          if (current.isSaving) current.copy(isSaving = false) else current
        }
      }
    }
  }

  override fun requestLeave() {
    val current = _uiState.value
    if (current.isSaving) return
    if (current.hasUnsavedChanges) _uiState.update { it.copy(isDiscardDialogVisible = true) }
    else discard()
  }

  override fun dismissDiscardDialog() {
    _uiState.update { it.copy(isDiscardDialogVisible = false) }
  }

  override fun discard() {
    // Otherwise a load still running would overwrite isDiscarded before the screen sees it.
    loadJob?.cancel()
    _uiState.update { it.copy(isDiscardDialogVisible = false, isDiscarded = true) }
  }

  private fun updateLoreSection(
      sectionID: String,
      clearFieldErrors: Set<EditFileField> = emptySet(),
      transform: (LoreSection) -> LoreSection,
  ) {
    mutateLore(clearFieldErrors = clearFieldErrors) { lore ->
      val sectionIndex = lore.sections.indexOfFirst { it.sectionID == sectionID }
      if (sectionIndex < 0) reject(SECTION_NOT_FOUND_ERROR)
      else {
        lore.copy(
            sections =
                lore.sections.mapIndexed { index, section ->
                  if (index == sectionIndex) transform(section) else section
                }
        )
      }
    }
  }

  private fun mutateCharacter(
      clearFieldErrors: Set<EditFileField> = emptySet(),
      transform: (CharacterFile) -> CharacterFile?,
  ) {
    val state = _uiState.value
    val character = state.character ?: return reportError(CHARACTER_REQUIRED_ERROR)
    val updated = transform(character) ?: return
    val newState = state.copy(character = updated, isSaved = false, error = null)
    _uiState.value =
        newState.copy(
            fieldErrors = (state.fieldErrors - clearFieldErrors) + collectFieldErrors(newState),
        )
  }

  private fun mutateLore(
      clearFieldErrors: Set<EditFileField> = emptySet(),
      transform: (LoreFile) -> LoreFile?,
  ) {
    val state = _uiState.value
    val lore = state.lore ?: return reportError(LORE_REQUIRED_ERROR)
    val updated = transform(lore) ?: return
    val newState = state.copy(lore = updated, isSaved = false, error = null)
    _uiState.value =
        newState.copy(
            fieldErrors = (state.fieldErrors - clearFieldErrors) + collectFieldErrors(newState),
        )
  }

  private fun reject(message: String): Nothing? {
    reportError(message)
    return null
  }

  /** Stores the draft name and updates validation for [field] in one state update. */
  private fun updateRequiredDraftName(
      value: String,
      field: EditFileField,
      message: String,
      store: (EditFileUiState) -> EditFileUiState,
  ) {
    if (!ensureEditable()) return
    _uiState.update { current ->
      val draft = store(current)
      if (value.isBlank()) {
        draft.copy(
            error = null,
            isSaved = false,
            fieldErrors = draft.fieldErrors + (field to message),
        )
      } else {
        draft.copy(fieldErrors = draft.fieldErrors - field)
      }
    }
  }

  private fun rejectField(field: EditFileField, message: String): Nothing? {
    _uiState.update { current ->
      current.copy(
          error = null,
          isSaved = false,
          fieldErrors = current.fieldErrors + (field to message),
      )
    }
    return null
  }

  /** Returns whether draft input changed between starting and completing the save. */
  private fun hasDraftChanged(before: EditFileUiState, after: EditFileUiState): Boolean =
      before.newStatName != after.newStatName ||
          before.newStatValue != after.newStatValue ||
          before.newActionName != after.newActionName ||
          before.newActionDescription != after.newActionDescription ||
          before.newSectionTitle != after.newSectionTitle ||
          before.newSectionDescription != after.newSectionDescription

  private fun validateForSave(state: EditFileUiState): String? {
    val file = state.file ?: return LOAD_BEFORE_SAVE_ERROR
    return when (file.type) {
      DocumentType.CHARACTER -> if (state.character == null) CHARACTER_REQUIRED_ERROR else null
      DocumentType.TEXT -> if (state.lore == null) LORE_REQUIRED_ERROR else null
      DocumentType.FOLDER,
      DocumentType.GROUP_ROOT,
      DocumentType.IMAGE -> FOLDER_ERROR
    }
  }

  private fun collectFieldErrors(state: EditFileUiState): Map<EditFileField, String> = buildMap {
    state.character?.let { character ->
      if (character.hp.max < 0) {
        put(EditFileField.CharacterMaxHp, MAX_HP_ERROR)
      }
      // A negative current HP keeps its own error even when the max is lower still, so fixing the
      // max does not reveal a second error on a current HP the user did not change.
      if (character.hp.current < 0) {
        put(EditFileField.CharacterCurrentHp, CURRENT_HP_ERROR)
      } else if (character.hp.current > character.hp.max) {
        put(EditFileField.CharacterCurrentHp, CURRENT_HP_EXCEEDS_MAX_ERROR)
      }
      character.stats.forEach { stat ->
        if (stat.name.isBlank()) {
          put(EditFileField.CharacterStatName(stat.statID), STAT_NAME_ERROR)
        }
        if (!stat.value.isFinite()) {
          put(EditFileField.CharacterStatValue(stat.statID), STAT_VALUE_ERROR)
        }
      }
      character.actions.forEach { action ->
        if (action.name.isBlank()) {
          put(EditFileField.CharacterActionName(action.actionID), ACTION_NAME_ERROR)
        }
      }
    }
    state.lore?.let { lore ->
      lore.sections.forEach { section ->
        if (section.title.isBlank()) {
          put(EditFileField.LoreSectionTitle(section.sectionID), LORE_SECTION_TITLE_ERROR)
        }
      }
    }
  }

  private fun reportError(message: String) {
    _uiState.update { it.copy(error = message, isSaved = false) }
  }

  private fun ensureEditable(): Boolean {
    if (!_uiState.value.isReadOnly) return true
    reportError(READ_ONLY_ERROR)
    return false
  }

  private suspend fun canEditInGroup(
      file: JDRFile,
      groupId: String,
  ): Boolean {
    val userId = auth.authState.first()?.uid ?: return false
    val group = groups?.getGroupFlow(groupId)?.first() ?: return false
    val isMember = group.gameMasterId == userId || userId in group.participantIds
    return isMember && file.ownerId == userId
  }

  internal companion object {
    private val DRAFT_FIELDS =
        setOf(
            EditFileField.NewCharacterStatName,
            EditFileField.NewCharacterStatValue,
            EditFileField.NewCharacterActionName,
            EditFileField.NewLoreSectionTitle,
        )

    const val ACTION_NOT_FOUND_ERROR = "Action not found."
    const val ACTION_NAME_ERROR = "Action name cannot be empty."
    const val CHARACTER_REQUIRED_ERROR = "Load a character file before editing."
    const val CURRENT_HP_ERROR = "Current HP must be a non-negative number."
    const val CURRENT_HP_EXCEEDS_MAX_ERROR = "Current HP cannot exceed maximum HP."
    const val FILE_NOT_FOUND = "File not found."
    const val FOLDER_ERROR = "Folders cannot be edited as files."
    const val INVALID_JSON_ERROR = "Unable to read this file. Check its JSON format."
    const val LOAD_BEFORE_SAVE_ERROR = "Load a file before saving."
    const val LOAD_ERROR = "Unable to load this file."
    const val LORE_REQUIRED_ERROR = "Load a lore file before editing."
    const val MAX_HP_ERROR = "Maximum HP must be a non-negative number."
    const val SAVE_ERROR = "Unable to save this file."
    const val READ_ONLY_ERROR = "You cannot edit a file you do not own."
    const val SECTION_NOT_FOUND_ERROR = "Section not found."
    const val STAT_NOT_FOUND_ERROR = "Stat not found."
    const val STAT_NAME_ERROR = "Stat name cannot be empty."
    const val STAT_VALUE_ERROR = "Stat value must be a finite number."
  }
}
