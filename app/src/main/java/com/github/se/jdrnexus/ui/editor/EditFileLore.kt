// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.sheet.LoreSection
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.DiscardChangesDialog
import com.github.se.jdrnexus.ui.components.DiscardDialogTags
import com.github.se.jdrnexus.ui.components.FileNameSupportingText

/**
 * Displays an editor for a lore file, including its title, sections, validation messages, and save
 * state.
 *
 * The top bar's back and system Back call [EditFileInterfaceVM.requestLeave], which asks before
 * discarding unsaved changes and ignores leaving while a save runs.
 *
 * @param viewModel supplies the lore data and handles edits, saving, and leaving.
 * @param onBack is called when the view model reports that the user left without saving.
 * @param onSaved is called when the view model reports a successful save.
 */
@Composable
fun EditFileLore(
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
      loadingMessage = stringResource(R.string.edit_lore_loading),
      hasContent = state.lore != null,
      screenTitle = stringResource(R.string.edit_lore_title),
      backTestTag = C.Tag.edit_lore_back,
      error = state.error?.text(),
      emptyMessage = stringResource(R.string.edit_lore_empty),
      onBack = viewModel::requestLeave,
  ) {
    val lore = state.lore ?: return@EditFileScaffold
    val enabled = !state.isReadOnly
    val newSectionTitleError = state.fieldErrors[EditFileField.NewLoreSectionTitle]?.text()

    LazyColumn(
        modifier =
            Modifier.fillMaxSize()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag(C.Tag.edit_lore_list),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      item(key = "lore-title") {
        OutlinedTextField(
            value = lore.title,
            onValueChange = viewModel::updateLoreTitle,
            modifier = Modifier.fillMaxWidth().testTag(C.Tag.edit_lore_title),
            label = { Text(stringResource(R.string.edit_lore_title_label)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            singleLine = true,
            enabled = enabled,
            supportingText = { FileNameSupportingText(lore.title) },
        )
      }
      item(key = "sections-heading") {
        EditFileSectionHeading(
            title = stringResource(R.string.edit_lore_sections_title),
            count = lore.sections.size,
            modifier = Modifier.fillMaxWidth().testTag(C.Tag.edit_lore_sections),
            singularCountLabel = stringResource(R.string.edit_lore_section_singular),
            pluralCountLabel = stringResource(R.string.edit_lore_section_plural),
        )
      }
      items(lore.sections, key = { "section-${it.sectionID}" }) { section ->
        LoreSectionCard(
            section = section,
            titleError =
                state.fieldErrors[EditFileField.LoreSectionTitle(section.sectionID)]?.text(),
            onTitleChange = { viewModel.updateLoreSectionTitle(section.sectionID, it) },
            onDescriptionChange = { viewModel.updateLoreSectionDescription(section.sectionID, it) },
            onRemove = { viewModel.removeLoreSection(section.sectionID) },
            enabled = enabled,
        )
      }
      item(key = "add-section") {
        EditFileAddPanel(
            title = stringResource(R.string.edit_lore_new_section),
            confirmLabel = stringResource(R.string.edit_lore_add_section),
            confirmTestTag = C.Tag.edit_lore_confirm_add_section,
            enabled = enabled,
            onConfirm = viewModel::addLoreSection,
        ) {
          LoreSectionTitleField(
              value = state.newSectionTitle,
              onValueChange = viewModel::onAddLoreSectionTitleChange,
              modifier = Modifier.fillMaxWidth().testTag(C.Tag.edit_lore_new_section_title),
              error = newSectionTitleError,
              enabled = enabled,
          )
          OutlinedTextField(
              value = state.newSectionDescription,
              onValueChange = viewModel::onAddLoreSectionDescriptionChange,
              modifier = Modifier.fillMaxWidth().testTag(C.Tag.edit_lore_new_section_description),
              label = { Text(stringResource(R.string.edit_lore_content_label)) },
              keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
              minLines = 2,
              enabled = enabled,
          )
        }
      }
      item(key = "section-divider") { HorizontalDivider() }
      state.error?.let { error ->
        item(key = "error") { EditFileErrorMessage(error.text(), C.Tag.edit_lore_error) }
      }
      item(key = "save") {
        val defaultName = stringResource(R.string.workspace_new_lore)
        EditFileSaveButton(
            isSaving = state.isSaving,
            isSaved = state.isSaved,
            testTag = C.Tag.edit_lore_save,
            onSave = { viewModel.saveJDRfile(defaultName) },
            enabled = enabled,
        )
      }
    }
  }

  if (state.isDiscardDialogVisible) {
    DiscardChangesDialog(
        body = stringResource(R.string.edit_lore_discard_body),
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
 * Displays one lore section and forwards its edits and removal request.
 *
 * @param section the lore section shown by this card.
 * @param titleError validation message for the section title, if any.
 * @param onTitleChange called when the title is edited.
 * @param onDescriptionChange called when the description is edited.
 * @param onRemove called when the user removes the section.
 * @param enabled whether the section can be edited or removed.
 */
@Composable
private fun LoreSectionCard(
    section: LoreSection,
    titleError: String?,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onRemove: () -> Unit,
    enabled: Boolean,
) {
  Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(10.dp),
      color = MaterialTheme.colorScheme.background,
  ) {
    Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.Top,
      ) {
        LoreSectionTitleField(
            value = section.title,
            onValueChange = onTitleChange,
            modifier = Modifier.weight(1f).testTag(C.Tag.editLoreSectionTitle(section.sectionID)),
            error = titleError,
            enabled = enabled,
        )
        IconButton(
            onClick = onRemove,
            enabled = enabled,
            modifier =
                Modifier.padding(top = 12.dp)
                    .size(48.dp)
                    .testTag(C.Tag.editLoreRemoveSection(section.sectionID)),
        ) {
          Icon(
              Icons.Default.Close,
              contentDescription =
                  stringResource(R.string.workspace_remove_description, section.title),
          )
        }
      }
      OutlinedTextField(
          value = section.description,
          onValueChange = onDescriptionChange,
          modifier =
              Modifier.fillMaxWidth().testTag(C.Tag.editLoreSectionDescription(section.sectionID)),
          label = { Text(stringResource(R.string.edit_lore_content_label)) },
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
          minLines = 3,
          enabled = enabled,
      )
    }
  }
}

/**
 * Shows the section title with space reserved for inline validation.
 *
 * @param value the current title.
 * @param onValueChange called when the title is edited.
 * @param modifier layout and semantics for the field.
 * @param error validation message shown below the input, if any.
 * @param enabled whether the title can be edited.
 */
@Composable
private fun LoreSectionTitleField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier,
    error: String?,
    enabled: Boolean,
) {
  OutlinedTextField(
      value = value,
      onValueChange = onValueChange,
      modifier = modifier,
      label = { Text(stringResource(R.string.edit_lore_section_title_label)) },
      keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
      singleLine = true,
      isError = error != null,
      supportingText = {
        if (error != null) {
          Text(error)
        } else {
          val textMeasurer = rememberTextMeasurer()
          val reservedError = EditFileError.LORE_SECTION_TITLE_ERROR.text()
          val style = LocalTextStyle.current
          // Reserve the message's height without creating a text node.
          Layout(content = {}) { _, constraints ->
            val size = textMeasurer.measure(reservedError, style, constraints = constraints).size
            layout(size.width, size.height) {}
          }
        }
      },
      enabled = enabled,
  )
}
