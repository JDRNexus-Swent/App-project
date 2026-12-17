// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.editor

import androidx.compose.runtime.Stable
import com.github.se.jdrnexus.model.sheet.CharacterAction
import com.github.se.jdrnexus.model.sheet.CharacterFile
import com.github.se.jdrnexus.model.sheet.CharacterStat
import com.github.se.jdrnexus.model.sheet.LoreFile
import com.github.se.jdrnexus.model.workspace.JDRFile
import kotlinx.coroutines.flow.StateFlow

/** Field identity for errors that belong beside an editable value in the screen. */
sealed interface EditFileField {
  /** Title input for a lore section that has yet to be added. */
  data object NewLoreSectionTitle : EditFileField

  data class CharacterStatName(val statID: String) : EditFileField

  data class CharacterStatValue(val statID: String) : EditFileField

  data object CharacterCurrentHp : EditFileField

  data object CharacterMaxHp : EditFileField

  data class CharacterActionName(val actionID: String) : EditFileField

  data class LoreSectionTitle(val sectionID: String) : EditFileField
}

/** Observable data needed to render and report progress or errors in the edit screen. */
data class EditFileUiState(
    val file: JDRFile? = null,
    val character: CharacterFile? = null,
    val lore: LoreFile? = null,
    val isReadOnly: Boolean = false,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    val error: EditFileError? = null,
    val fieldErrors: Map<EditFileField, EditFileError> = emptyMap(),
    val newSectionTitle: String = "",
    val newSectionDescription: String = "",
    /** The character as last loaded or saved, which [hasUnsavedChanges] compares [character] to. */
    val savedCharacter: CharacterFile? = null,
    /** The lore as last loaded or saved, which [hasUnsavedChanges] compares [lore] to. */
    val savedLore: LoreFile? = null,
    /** Whether the editor asks to confirm discarding unsaved changes before leaving. */
    val isDiscardDialogVisible: Boolean = false,
    /** Whether the user left without saving, so the screen closes. */
    val isDiscarded: Boolean = false,
) {
  /**
   * Whether leaving now would lose something: the sheet, without its empty stat and action rows,
   * differs from its last loaded or saved version, or the inputs for a new lore section hold text
   * that was not confirmed yet. Editing a value and then typing it back clears it.
   */
  val hasUnsavedChanges: Boolean
    get() =
        character?.withoutEmptyEntries(savedCharacter) != savedCharacter ||
            lore != savedLore ||
            listOf(newSectionTitle, newSectionDescription).any { it.isNotBlank() }
}

/**
 * Whether this stat is a row added by [EditFileInterfaceVM.addCharacterStat] that is empty: no
 * name, the default value 0, and not in [saved], the character as last loaded or saved. Such a row
 * has no field error and is not saved. A loaded or saved stat is never empty, so erasing its name
 * shows an error instead of dropping it on save.
 */
internal fun CharacterStat.isEmpty(saved: CharacterFile?): Boolean =
    name.isBlank() && value == 0.0 && saved?.stats.orEmpty().none { it.statID == statID }

/**
 * Whether this action is a row added by [EditFileInterfaceVM.addCharacterAction] that is empty: no
 * name, no description, and not in [saved], the character as last loaded or saved. Such a row has
 * no field error and is not saved. A loaded or saved action is never empty, so erasing its name
 * shows an error instead of dropping it on save.
 */
internal fun CharacterAction.isEmpty(saved: CharacterFile?): Boolean =
    name.isBlank() &&
        description.isBlank() &&
        saved?.actions.orEmpty().none { it.actionID == actionID }

/**
 * This character without its empty stat and action rows (judged against [saved], the character as
 * last loaded or saved), which is what saving writes.
 */
internal fun CharacterFile.withoutEmptyEntries(saved: CharacterFile?): CharacterFile =
    copy(
        stats = stats.filterNot { it.isEmpty(saved) },
        actions = actions.filterNot { it.isEmpty(saved) },
    )

/**
 * UI-facing contract for editing and saving a character or lore file.
 *
 * [Stable]: an implementation shows its changes only through [uiState], and two view models are
 * equal only when they are the same instance. Compose can then compare the editors' view model
 * argument directly, instead of also generating a check for an argument it cannot compare.
 */
@Stable
interface EditFileInterfaceVM {
  /** StateFlow containing the selected file, parsed editor model, and operation status. */
  val uiState: StateFlow<EditFileUiState>

  /**
   * Loads [fileId] and selects the editor model from its repository document type. When [groupId]
   * is provided, determines whether the file can be edited in that
   * * group and configures the editor accordingly.
   */
  fun loadFile(fileId: String, groupId: String? = null)

  /** Replaces the character's display name, cut to [JDRFile.MAX_NAME_LENGTH] characters. */
  fun updateCharacterName(name: String)

  /**
   * Stores [current] as the current HP, even when it is negative or above max HP; such a value gets
   * a field error, and saving is refused until it is fixed.
   */
  fun updateCharacterCurrentHp(current: Int)

  /**
   * Stores [max] as the max HP and leaves the current HP unchanged. A negative max gets an error on
   * the max HP field; a max below the current HP puts an error on the current HP field. Saving is
   * refused until both are fixed.
   */
  fun updateCharacterMaxHp(max: Int)

  /**
   * Appends an empty stat (no name, value 0) to the character, for the user to fill in place. Does
   * nothing when the last stat is still empty, so a double tap adds one row.
   */
  fun addCharacterStat()

  /**
   * Updates the name of the stat identified by [statID]. A blank [name] is stored and puts a field
   * error on the stat's name, unless the stat is then an empty row (see [CharacterStat.isEmpty]).
   */
  fun updateCharacterStatName(statID: String, name: String)

  /**
   * Updates the value of the stat identified by [statID]. A value that is not finite (the screen
   * passes NaN for text that is not a number) is not stored and puts a field error on the stat's
   * value.
   */
  fun updateCharacterStatValue(statID: String, value: Double)

  /** Removes the stat identified by [statID]. */
  fun removeCharacterStat(statID: String)

  /**
   * Appends an empty action (no name, no description) to the character, for the user to fill in
   * place. Does nothing when the last action is still empty, so a double tap adds one row.
   */
  fun addCharacterAction()

  /**
   * Updates the name of the action identified by [actionID]. A blank [name] is stored and puts a
   * field error on the action's name, unless the action is then an empty row (see
   * [CharacterAction.isEmpty]).
   */
  fun updateCharacterActionName(actionID: String, name: String)

  /** Updates the description for the action identified by [actionID]. */
  fun updateCharacterActionDescription(actionID: String, description: String)

  /** Removes the action identified by [actionID]. */
  fun removeCharacterAction(actionID: String)

  /** Replaces the current lore title, cut to [JDRFile.MAX_NAME_LENGTH] characters. */
  fun updateLoreTitle(title: String)

  /** Stores and validates the draft [title] for a new lore section. */
  fun onAddLoreSectionTitleChange(title: String)

  /** Stores the draft [description] for a new lore section. */
  fun onAddLoreSectionDescriptionChange(description: String)

  /** Validates and adds the lore section draft, clearing its inputs only on success. */
  fun addLoreSection()

  /** Updates the title of the lore section identified by [sectionID]. */
  fun updateLoreSectionTitle(sectionID: String, title: String)

  /** Updates the description of the lore section identified by [sectionID]. */
  fun updateLoreSectionDescription(sectionID: String, description: String)

  /** Removes the lore section identified by [sectionID]. */
  fun removeLoreSection(sectionID: String)

  /**
   * Validates and saves the confirmed editor content to the loaded file. Empty stat and action rows
   * are removed from the character first and are not written. A successful write sets
   * [EditFileUiState.isSaved] if the confirmed content and draft inputs still match the state at
   * the start of the write.
   *
   * The file is named after the character's name or the lore's title, trimmed; when that is blank
   * it is named [defaultName], the default sheet name the screen reads from `strings.xml`.
   */
  fun saveJDRfile(defaultName: String)

  /**
   * Called when the user leaves the editor. Shows the discard dialog when
   * [EditFileUiState.hasUnsavedChanges] is true; otherwise calls [discard]. Ignored while a save
   * runs: a successful save closes the editor through [EditFileUiState.isSaved], and a failed one
   * stays open to show its error.
   */
  fun requestLeave()

  /** Hides the discard dialog and keeps the changes. */
  fun dismissDiscardDialog()

  /**
   * Leaves without saving: hides the discard dialog, stops a load still running, and sets
   * [EditFileUiState.isDiscarded] so the screen closes. The next [loadFile] starts afresh.
   */
  fun discard()
}
