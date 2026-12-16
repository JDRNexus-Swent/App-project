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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

/**
 * Displays an editor for a character file, including its name, stats, actions, and save state.
 *
 * The top bar's back and system Back call [EditFileInterfaceVM.requestLeave], which asks before
 * discarding unsaved changes and ignores leaving while a save runs.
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
    val newStatNameError = state.fieldErrors[EditFileField.NewCharacterStatName]?.text()
    val newStatValueError = state.fieldErrors[EditFileField.NewCharacterStatValue]?.text()
    val newActionNameError = state.fieldErrors[EditFileField.NewCharacterActionName]?.text()

    LazyColumn(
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
            nameError = state.fieldErrors[EditFileField.CharacterStatName(stat.statID)]?.text(),
            valueError = state.fieldErrors[EditFileField.CharacterStatValue(stat.statID)]?.text(),
            onNameChange = { viewModel.updateCharacterStatName(stat.statID, it) },
            onValueChange = { value ->
              // Text that is not a finite number ("-", "", or a pasted "NaN" / "1e999", which
              // toDoubleOrNull accepts) is a draft: the field goes back to the stored value when
              // it loses focus, so it must not record an error.
              val parsed = value.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return@StatRow
              viewModel.updateCharacterStatValue(stat.statID, parsed)
            },
            onRemove = { viewModel.removeCharacterStat(stat.statID) },
            enabled = enabled,
        )
      }
      item(key = "add-stat") {
        EditFileAddPanel(
            title = stringResource(R.string.edit_character_new_stat),
            confirmLabel = stringResource(R.string.edit_character_add_stat),
            confirmTestTag = C.Tag.edit_character_confirm_add_stat,
            enabled = enabled,
            onConfirm = viewModel::addCharacterStat,
        ) {
          Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedTextField(
                value = state.newStatName,
                onValueChange = viewModel::onAddStatNameChange,
                modifier = Modifier.weight(1f).testTag(C.Tag.edit_character_new_stat_name),
                label = { Text(stringResource(R.string.edit_character_new_stat_name)) },
                keyboardOptions =
                    KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                singleLine = true,
                isError = newStatNameError != null,
                supportingText = newStatNameError?.let { message -> ({ Text(message) }) },
                enabled = enabled,
            )
            OutlinedTextField(
                value = state.newStatValue,
                onValueChange = viewModel::onAddStatValueChange,
                modifier = Modifier.weight(0.6f).testTag(C.Tag.edit_character_new_stat_value),
                label = { Text(stringResource(R.string.edit_character_new_stat_value)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = newStatValueError != null,
                supportingText = newStatValueError?.let { message -> ({ Text(message) }) },
                enabled = enabled,
            )
          }
        }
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
            onNameChange = { viewModel.updateCharacterActionName(action.actionID, it) },
            onDescriptionChange = {
              viewModel.updateCharacterActionDescription(action.actionID, it)
            },
            onRemove = { viewModel.removeCharacterAction(action.actionID) },
            enabled = enabled,
        )
      }
      item(key = "add-action") {
        EditFileAddPanel(
            title = stringResource(R.string.edit_character_new_action),
            confirmLabel = stringResource(R.string.edit_character_add_action),
            confirmTestTag = C.Tag.edit_character_confirm_add_action,
            enabled = enabled,
            onConfirm = viewModel::addCharacterAction,
        ) {
          OutlinedTextField(
              value = state.newActionName,
              onValueChange = viewModel::onAddActionNameChange,
              modifier = Modifier.fillMaxWidth().testTag(C.Tag.edit_character_new_action_name),
              label = { Text(stringResource(R.string.edit_character_new_action_name)) },
              keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
              singleLine = true,
              isError = newActionNameError != null,
              supportingText = newActionNameError?.let { message -> ({ Text(message) }) },
              enabled = enabled,
          )
          OutlinedTextField(
              value = state.newActionDescription,
              onValueChange = viewModel::onAddActionDescriptionChange,
              modifier =
                  Modifier.fillMaxWidth().testTag(C.Tag.edit_character_new_action_description),
              label = { Text(stringResource(R.string.edit_character_new_action_description)) },
              keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
              singleLine = true,
              enabled = enabled,
          )
        }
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
 * @param nameError validation message for the stat name, if any.
 * @param valueError validation message for the stat value, if any.
 * @param onNameChange called with an updated stat name.
 * @param onValueChange called with an updated stat value string.
 * @param onRemove called when the stat is requested to be removed.
 */
@Composable
private fun StatRow(
    stat: CharacterStat,
    nameError: String?,
    valueError: String?,
    onNameChange: (String) -> Unit,
    onValueChange: (String) -> Unit,
    onRemove: () -> Unit,
    enabled: Boolean,
) {
  Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.Top,
  ) {
    EditableTextField(
        value = stat.name,
        onValueChange = onNameChange,
        modifier = Modifier.weight(1f).testTag(C.Tag.editCharacterStatName(stat.statID)),
        label = { Text(stringResource(R.string.edit_character_stat_name_label)) },
        singleLine = true,
        isError = nameError != null,
        supportingText = nameError?.let { message -> ({ Text(message) }) },
        enabled = enabled,
    )
    NumberField(
        label = stringResource(R.string.edit_character_value_label),
        value = stat.value.toString(),
        stateKey = stat.statID,
        error = valueError,
        modifier = Modifier.weight(0.55f).testTag(C.Tag.editCharacterStatValue(stat.statID)),
        enabled = enabled,
        onValueChange = onValueChange,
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
 * @param onNameChange called with an updated action name.
 * @param onDescriptionChange called with an updated action description.
 * @param onRemove called when the action is requested to be removed.
 */
@Composable
private fun ActionRow(
    action: CharacterAction,
    nameError: String?,
    onNameChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onRemove: () -> Unit,
    enabled: Boolean,
) {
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
            modifier = Modifier.weight(1f).testTag(C.Tag.editCharacterActionName(action.actionID)),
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
 * @param onValueChange called whenever the user changes the input text.
 */
@Composable
private fun NumberField(
    label: String,
    value: String,
    stateKey: String,
    error: String?,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Decimal,
    onValueChange: (String) -> Unit,
    enabled: Boolean = true,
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
      modifier = modifier.onFocusChanged { isFocused = it.isFocused },
      label = { Text(label) },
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
