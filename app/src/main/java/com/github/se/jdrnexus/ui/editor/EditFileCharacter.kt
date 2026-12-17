// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.sheet.CharacterAction
import com.github.se.jdrnexus.model.sheet.CharacterStat
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.DiscardChangesDialog
import com.github.se.jdrnexus.ui.components.DiscardDialogTags
import com.github.se.jdrnexus.ui.components.FileNameSupportingText

/**
 * Displays an editor for a character file, including its name, stats, actions, and save state.
 *
 * The top bar's back and system Back call [EditFileInterfaceVM.requestLeave], which asks before
 * discarding unsaved changes and ignores leaving while a save runs.
 *
 * "Add stat" and "Add action" call [EditFileInterfaceVM.addCharacterStat] and
 * [EditFileInterfaceVM.addCharacterAction], then scroll to the section's last row and focus its
 * name, so the user fills the new row in place.
 *
 * @param viewModel supplies the character data and handles edits, saving, and leaving.
 * @param onBack is called when the view model reports that the user left without saving.
 * @param onSaved is called when the view model reports a successful save.
 */
@Composable
fun EditFileCharacter(
    viewModel: EditFileInterfaceVM,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
  val state by viewModel.uiState.collectAsState()

  LaunchedEffect(state.isSaved) { if (state.isSaved) onSaved() }
  LaunchedEffect(state.isDiscarded) { if (state.isDiscarded) onBack() }
  BackHandler(onBack = viewModel::requestLeave)

  EditFileScaffold(
      isLoading = state.isLoading,
      loadingMessage = stringResource(R.string.edit_character_loading),
      hasContent = state.character != null,
      screenTitle = stringResource(R.string.edit_character_title),
      backTestTag = C.Tag.edit_character_back,
      error = state.error?.text(),
      emptyMessage = stringResource(R.string.edit_character_empty),
      onBack = viewModel::requestLeave,
  ) {
    val character = state.character ?: return@EditFileScaffold
    val enabled = !state.isReadOnly
    val listState = rememberLazyListState()
    // The add button tapped last, whose section's last row gets the focus once it is shown.
    var tappedAddKey by remember { mutableStateOf<String?>(null) }
    var focusedRowID by remember { mutableStateOf<String?>(null) }
    // Stats added in this editor show an empty value field until a value is typed, not "0.0".
    var addedStatIDs by rememberSaveable { mutableStateOf(listOf<String>()) }

    LaunchedEffect(tappedAddKey) {
      val addKey = tappedAddKey ?: return@LaunchedEffect
      val rowID =
          if (addKey == ADD_STAT_KEY) character.stats.lastOrNull()?.statID
          else character.actions.lastOrNull()?.actionID
      if (rowID != null) {
        if (addKey == ADD_STAT_KEY) addedStatIDs = (addedStatIDs + rowID).distinct()
        // The row sits just above its add button: scroll to it when it is out of view, so it is
        // composed and its name field can take the focus.
        val rowKey = if (addKey == ADD_STAT_KEY) "stat-$rowID" else "action-$rowID"
        val visible = listState.layoutInfo.visibleItemsInfo
        val addButton = visible.firstOrNull { it.key == addKey }
        if (visible.none { it.key == rowKey } && addButton != null) {
          listState.scrollToItem(maxOf(addButton.index - 1, 0))
        }
        focusedRowID = rowID
      }
      // Reset last: changing the key earlier would cancel this effect before it scrolls.
      tappedAddKey = null
    }

    LazyColumn(
        state = listState,
        modifier =
            Modifier.fillMaxSize()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag(C.Tag.edit_character_list),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      item(key = "character-name") {
        OutlinedTextField(
            value = character.name,
            onValueChange = viewModel::updateCharacterName,
            modifier = Modifier.fillMaxWidth().testTag(C.Tag.edit_character_name),
            label = { Text(stringResource(R.string.edit_character_name_label)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            singleLine = true,
            enabled = enabled,
            supportingText = { FileNameSupportingText(character.name) },
        )
      }
      item(key = "character-hp") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
          NumberField(
              label = stringResource(R.string.edit_character_current_hp_label),
              value = character.hp.current.toString(),
              stateKey = "current-hp",
              error = state.fieldErrors[EditFileField.CharacterCurrentHp]?.text(),
              modifier = Modifier.weight(1f).testTag(C.Tag.edit_character_current_hp),
              keyboardType = KeyboardType.Number,
              enabled = enabled,
              onValueChange = { value ->
                val parsed = value.toIntOrNull()
                if (parsed == null) {
                  return@NumberField
                }
                viewModel.updateCharacterCurrentHp(parsed)
              },
          )
          NumberField(
              label = stringResource(R.string.edit_character_max_hp_label),
              value = character.hp.max.toString(),
              stateKey = "max-hp",
              error = state.fieldErrors[EditFileField.CharacterMaxHp]?.text(),
              modifier = Modifier.weight(1f).testTag(C.Tag.edit_character_max_hp),
              keyboardType = KeyboardType.Number,
              enabled = enabled,
              onValueChange = { value ->
                val parsed = value.toIntOrNull()
                if (parsed == null) {
                  return@NumberField
                }
                viewModel.updateCharacterMaxHp(parsed)
              },
          )
        }
      }
      item(key = "stats-heading") {
        EditFileSectionHeading(
            title = stringResource(R.string.edit_character_stats_title),
            count = character.stats.size,
            modifier = Modifier.testTag(C.Tag.edit_character_stats),
            singularCountLabel = stringResource(R.string.edit_character_stat_singular),
            pluralCountLabel = stringResource(R.string.edit_character_stat_plural),
        )
      }
      items(character.stats, key = { "stat-${it.statID}" }) { stat ->
        StatRow(
            stat = stat,
            showsZeroAsEmpty = stat.statID in addedStatIDs,
            nameError = state.fieldErrors[EditFileField.CharacterStatName(stat.statID)]?.text(),
            valueError = state.fieldErrors[EditFileField.CharacterStatValue(stat.statID)]?.text(),
            requestsFocus = stat.statID == focusedRowID,
            onFocusRequested = { focusedRowID = null },
            onNameChange = { viewModel.updateCharacterStatName(stat.statID, it) },
            onValueChange = { value ->
              // Text that is not a number ("-", "") is sent as NaN, which the view model refuses
              // with an error shown at once, as for a pasted "NaN" or "1e999".
              viewModel.updateCharacterStatValue(stat.statID, value.toDoubleOrNull() ?: Double.NaN)
            },
            // The field then shows the stored value again: sending it clears the value's error.
            onValueReverted = { viewModel.updateCharacterStatValue(stat.statID, stat.value) },
            onRemove = { viewModel.removeCharacterStat(stat.statID) },
            enabled = enabled,
        )
      }
      item(key = ADD_STAT_KEY) {
        EditFileAddButton(
            label = stringResource(R.string.edit_character_add_stat),
            testTag = C.Tag.edit_character_add_stat,
            enabled = enabled,
            onClick = {
              viewModel.addCharacterStat()
              tappedAddKey = ADD_STAT_KEY
            },
        )
      }
      item(key = "section-divider") { HorizontalDivider() }
      item(key = "actions-heading") {
        EditFileSectionHeading(
            title = stringResource(R.string.edit_character_actions_title),
            count = character.actions.size,
            modifier = Modifier.testTag(C.Tag.edit_character_actions),
            singularCountLabel = stringResource(R.string.edit_character_action_singular),
            pluralCountLabel = stringResource(R.string.edit_character_action_plural),
        )
      }
      items(character.actions, key = { "action-${it.actionID}" }) { action ->
        ActionRow(
            action = action,
            nameError =
                state.fieldErrors[EditFileField.CharacterActionName(action.actionID)]?.text(),
            requestsFocus = action.actionID == focusedRowID,
            onFocusRequested = { focusedRowID = null },
            onNameChange = { viewModel.updateCharacterActionName(action.actionID, it) },
            onDescriptionChange = {
              viewModel.updateCharacterActionDescription(action.actionID, it)
            },
            onRemove = { viewModel.removeCharacterAction(action.actionID) },
            enabled = enabled,
        )
      }
      item(key = ADD_ACTION_KEY) {
        EditFileAddButton(
            label = stringResource(R.string.edit_character_add_action),
            testTag = C.Tag.edit_character_add_action,
            enabled = enabled,
            onClick = {
              viewModel.addCharacterAction()
              tappedAddKey = ADD_ACTION_KEY
            },
        )
      }
      state.error?.let { error ->
        item(key = "error") { EditFileErrorMessage(error.text(), C.Tag.edit_character_error) }
      }
      item(key = "save") {
        val defaultName = stringResource(R.string.workspace_new_character)
        EditFileSaveButton(
            isSaving = state.isSaving,
            isSaved = state.isSaved,
            testTag = C.Tag.edit_character_save,
            onSave = { viewModel.saveJDRfile(defaultName) },
            enabled = enabled,
        )
      }
    }
  }

  if (state.isDiscardDialogVisible) {
    DiscardChangesDialog(
        body = stringResource(R.string.edit_file_discard_body),
        tags =
            DiscardDialogTags(
                dialog = C.Tag.edit_file_discard_dialog,
                confirm = C.Tag.edit_file_discard_confirm,
                cancel = C.Tag.edit_file_discard_cancel,
            ),
        onConfirm = viewModel::discard,
        onDismiss = viewModel::dismissDiscardDialog,
    )
  }
}

/**
 * Displays an editable stat row with name and value fields and a removal button.
 *
 * @param stat stat represented by this row.
 * @param showsZeroAsEmpty whether a value of 0 shows as an empty field, for a row the user added.
 * @param nameError validation message for the stat name, if any.
 * @param valueError validation message for the stat value, if any.
 * @param requestsFocus whether the name field takes the focus once shown.
 * @param onFocusRequested called once the name field has asked for the focus.
 * @param onNameChange called with an updated stat name.
 * @param onValueChange called with an updated stat value string.
 * @param onValueReverted called when the value field loses the focus while it shows an error; the
 *   field then shows the stored value again.
 * @param onRemove called when the stat is requested to be removed.
 */
@Composable
private fun StatRow(
    stat: CharacterStat,
    showsZeroAsEmpty: Boolean,
    nameError: String?,
    valueError: String?,
    requestsFocus: Boolean,
    onFocusRequested: () -> Unit,
    onNameChange: (String) -> Unit,
    onValueChange: (String) -> Unit,
    onValueReverted: () -> Unit,
    onRemove: () -> Unit,
    enabled: Boolean,
) {
  val nameFocus = rememberFocusOnRequest(requestsFocus, onFocusRequested)
  Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.Top,
  ) {
    EditableTextField(
        value = stat.name,
        onValueChange = onNameChange,
        modifier =
            Modifier.weight(1f)
                .focusRequester(nameFocus)
                .testTag(C.Tag.editCharacterStatName(stat.statID)),
        label = { Text(stringResource(R.string.edit_character_stat_name_label)) },
        singleLine = true,
        isError = nameError != null,
        supportingText = nameError?.let { message -> ({ Text(message) }) },
        enabled = enabled,
    )
    NumberField(
        label = stringResource(R.string.edit_character_value_label),
        // An empty value field saves 0: the placeholder says so.
        placeholder = stringResource(R.string.edit_character_value_placeholder),
        value = if (showsZeroAsEmpty && stat.value == 0.0) "" else stat.value.toString(),
        stateKey = stat.statID,
        error = valueError,
        modifier = Modifier.weight(0.55f).testTag(C.Tag.editCharacterStatValue(stat.statID)),
        enabled = enabled,
        onValueChange = onValueChange,
        onFocusLostWithError = onValueReverted,
    )
    IconButton(
        onClick = onRemove,
        enabled = enabled,
        modifier =
            Modifier.padding(bottom = 48.dp)
                .size(40.dp)
                .testTag(C.Tag.editCharacterRemoveStat(stat.statID)),
    ) {
      Icon(
          Icons.Default.Close,
          contentDescription = stringResource(R.string.workspace_remove_description, stat.name),
      )
    }
  }
}

/**
 * Displays an editable action card with name and description fields and a removal button.
 *
 * @param action action represented by this card.
 * @param nameError validation message for the action name, if any.
 * @param requestsFocus whether the name field takes the focus once shown.
 * @param onFocusRequested called once the name field has asked for the focus.
 * @param onNameChange called with an updated action name.
 * @param onDescriptionChange called with an updated action description.
 * @param onRemove called when the action is requested to be removed.
 */
@Composable
private fun ActionRow(
    action: CharacterAction,
    nameError: String?,
    requestsFocus: Boolean,
    onFocusRequested: () -> Unit,
    onNameChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onRemove: () -> Unit,
    enabled: Boolean,
) {
  val nameFocus = rememberFocusOnRequest(requestsFocus, onFocusRequested)
  Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(10.dp),
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 1.dp,
  ) {
    Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        EditableTextField(
            value = action.name,
            onValueChange = onNameChange,
            modifier =
                Modifier.weight(1f)
                    .focusRequester(nameFocus)
                    .testTag(C.Tag.editCharacterActionName(action.actionID)),
            label = { Text(stringResource(R.string.edit_character_action_label)) },
            singleLine = true,
            isError = nameError != null,
            supportingText = nameError?.let { message -> ({ Text(message) }) },
            enabled = enabled,
        )
        IconButton(
            onClick = onRemove,
            enabled = enabled,
            modifier =
                Modifier.padding(bottom = 48.dp)
                    .size(40.dp)
                    .testTag(C.Tag.editCharacterRemoveAction(action.actionID)),
        ) {
          Icon(
              Icons.Default.Close,
              contentDescription =
                  stringResource(R.string.workspace_remove_description, action.name),
          )
        }
      }
      OutlinedTextField(
          value = action.description,
          onValueChange = onDescriptionChange,
          modifier =
              Modifier.fillMaxWidth()
                  .testTag(C.Tag.editCharacterActionDescription(action.actionID)),
          label = { Text(stringResource(R.string.edit_character_description_label)) },
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
          minLines = 2,
          enabled = enabled,
      )
    }
  }
}

/**
 * Displays a decimal input that keeps its draft while focused and shows an optional validation
 * message.
 *
 * @param label text shown as the field label.
 * @param value current committed value displayed when the field is not being edited.
 * @param stateKey stable key used to retain input state for this field.
 * @param error validation message to display, if any.
 * @param modifier modifier applied to the input field.
 * @param placeholder text shown while the field is focused and empty, if any.
 * @param onValueChange called whenever the user changes the input text.
 * @param onFocusLostWithError called when the field loses the focus while it shows [error], just
 *   before it shows [value] again.
 */
@Composable
private fun NumberField(
    label: String,
    value: String,
    stateKey: String,
    error: String?,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    keyboardType: KeyboardType = KeyboardType.Decimal,
    onValueChange: (String) -> Unit,
    enabled: Boolean = true,
    onFocusLostWithError: () -> Unit = {},
) {
  var draft by remember(stateKey) { mutableStateOf(value) }
  var isFocused by remember(stateKey) { mutableStateOf(false) }
  LaunchedEffect(value, isFocused) { if (!isFocused) draft = value }

  OutlinedTextField(
      value = draft,
      onValueChange = {
        draft = it
        onValueChange(it)
      },
      modifier =
          modifier.onFocusChanged {
            // Keyed on the error, not on the text: an empty field can show an empty stored value
            // and still hold an error, and a valid draft ("2" for 2.0) needs no revert.
            if (isFocused && !it.isFocused && error != null) onFocusLostWithError()
            isFocused = it.isFocused
          },
      label = { Text(label) },
      placeholder = placeholder?.let { text -> ({ Text(text) }) },
      singleLine = true,
      isError = error != null,
      keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
      enabled = enabled,
      supportingText = { Box(Modifier.heightIn(min = 48.dp)) { error?.let { Text(it) } } },
  )
}

/**
 * Displays a text input that keeps a local draft and reports edits to its owner.
 *
 * @param value current text value.
 * @param onValueChange called whenever the user changes the text.
 * @param modifier modifier applied to the input field.
 * @param label composable field label.
 * @param singleLine whether the input is restricted to one line.
 * @param minLines minimum number of visible text lines.
 * @param isError whether the field should use its error presentation.
 * @param supportingText optional composable supporting text, commonly a validation message.
 */
@Composable
private fun EditableTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable () -> Unit,
    singleLine: Boolean = false,
    minLines: Int = 1,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
  var draft by remember(value) { mutableStateOf(value) }
  OutlinedTextField(
      value = draft,
      onValueChange = {
        draft = it
        onValueChange(it)
      },
      modifier = modifier,
      label = label,
      keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
      singleLine = singleLine,
      minLines = minLines,
      isError = isError,
      enabled = enabled,
      supportingText = { Box(Modifier.heightIn(min = 48.dp)) { supportingText?.invoke() } },
  )
}

/**
 * Returns a [FocusRequester] for a row's name field that asks for the focus once the row is shown
 * with [requestsFocus] true, then calls [onFocusRequested].
 */
@Composable
private fun rememberFocusOnRequest(
    requestsFocus: Boolean,
    onFocusRequested: () -> Unit,
): FocusRequester {
  val focusRequester = remember { FocusRequester() }
  LaunchedEffect(requestsFocus) {
    if (requestsFocus) {
      focusRequester.requestFocus()
      onFocusRequested()
    }
  }
  return focusRequester
}

/** Keys of the "Add stat" and "Add action" items in the character editor's list. */
private const val ADD_STAT_KEY = "add-stat"
private const val ADD_ACTION_KEY = "add-action"
