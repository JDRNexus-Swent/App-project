// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.ui.components.AppTopBar

/**
 * Provides the shared header and the loading, empty/error, and content states for an edit screen.
 *
 * The header ([AppTopBar], which shows the offline banner) sits in the `Scaffold`'s top bar, so it
 * stays on screen in every state and while [content] scrolls. Below it, loading takes precedence
 * over the other states; when content is unavailable, the scaffold shows [error] or [emptyMessage];
 * otherwise it invokes [content].
 *
 * @param isLoading whether the file is currently loading.
 * @param loadingMessage text shown while loading.
 * @param hasContent whether the editor has content to display.
 * @param screenTitle title shown in the header.
 * @param backTestTag test tag applied to the header's back button.
 * @param error optional error shown instead of [emptyMessage].
 * @param emptyMessage message shown when there is no content and no error.
 * @param onBack called when the back button is pressed.
 * @param content editor content shown when loading is complete and content is available.
 */
@Composable
internal fun EditFileScaffold(
    isLoading: Boolean,
    loadingMessage: String,
    hasContent: Boolean,
    screenTitle: String,
    backTestTag: String,
    error: String?,
    emptyMessage: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
  Scaffold(
      modifier = Modifier.fillMaxSize(),
      containerColor = MaterialTheme.colorScheme.background,
      contentColor = MaterialTheme.colorScheme.onSurface,
      topBar = {
        AppTopBar(
            title = screenTitle,
            onBack = onBack,
            backTestTag = backTestTag,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        )
      },
  ) { innerPadding ->
    // The padding already covers the system bars: consuming it keeps the editors' imePadding from
    // adding the navigation bar a second time.
    Box(modifier = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding)) {
      when {
        isLoading -> {
          Column(
              modifier = Modifier.fillMaxSize(),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
          ) {
            CircularProgressIndicator()
            Text(loadingMessage, modifier = Modifier.padding(top = 12.dp))
          }
        }
        !hasContent -> {
          Text(
              text = error ?: emptyMessage,
              modifier = Modifier.padding(24.dp),
              color = MaterialTheme.colorScheme.error,
          )
        }
        else -> content()
      }
    }
  }
}

/**
 * Displays a section title and its item count.
 *
 * A singular label is used when [count] is one; otherwise the lowercased [title] is used.
 *
 * @param title section heading and plural count label.
 * @param count number of items in the section.
 * @param modifier modifier applied to the heading row.
 * @param singularCountLabel label used when [count] is one.
 */
@Composable
internal fun EditFileSectionHeading(
    title: String,
    count: Int,
    modifier: Modifier = Modifier,
    singularCountLabel: String = stringResource(R.string.edit_file_item_singular),
    pluralCountLabel: String = stringResource(R.string.edit_file_item_plural),
) {
  Row(
      modifier = modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Text(
        text = "${count} ${if (count == 1) singularCountLabel else pluralCountLabel}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/**
 * Displays the inputs and confirmation action for adding an entry to an edit screen.
 *
 * @param title heading that identifies the new entry.
 * @param confirmLabel text on the confirmation button.
 * @param confirmTestTag test tag on the confirmation button.
 * @param enabled whether the entry can be confirmed.
 * @param onConfirm called when the confirmation button is pressed.
 * @param content draft input fields.
 */
@Composable
internal fun EditFileAddPanel(
    title: String,
    confirmLabel: String,
    confirmTestTag: String,
    enabled: Boolean,
    onConfirm: () -> Unit,
    content: @Composable () -> Unit,
) {
  Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(10.dp),
      color = MaterialTheme.colorScheme.surfaceVariant,
      tonalElevation = 1.dp,
  ) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
          text = title,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
      )
      content()
      EditFileAddButton(
          label = confirmLabel,
          testTag = confirmTestTag,
          enabled = enabled,
          onClick = onConfirm,
          icon = Icons.Default.Check,
      )
    }
  }
}

/**
 * Displays a full-width outlined button that adds an entry to an edit screen.
 *
 * @param label text on the button.
 * @param testTag test tag applied to the button.
 * @param enabled whether the button can be pressed.
 * @param onClick called when the button is pressed.
 * @param icon icon shown before [label].
 */
@Composable
internal fun EditFileAddButton(
    label: String,
    testTag: String,
    enabled: Boolean,
    onClick: () -> Unit,
    icon: ImageVector = Icons.Default.Add,
) {
  OutlinedButton(
      onClick = onClick,
      enabled = enabled,
      modifier = Modifier.fillMaxWidth().testTag(testTag),
      shape = RoundedCornerShape(8.dp),
  ) {
    Icon(icon, contentDescription = null)
    Text(label, modifier = Modifier.padding(start = 6.dp))
  }
}

/**
 * Displays an error message using the theme's error color.
 *
 * @param error text to display.
 * @param testTag test tag applied to the message.
 */
@Composable
internal fun EditFileErrorMessage(error: String, testTag: String) {
  Text(
      text = error,
      color = MaterialTheme.colorScheme.error,
      style = MaterialTheme.typography.bodySmall,
      modifier = Modifier.testTag(testTag),
  )
}

/**
 * Displays a save progress indicator or an enabled save button.
 *
 * The button label is "Saved" when [isSaved] is true and "Save" otherwise. While [isSaving] is
 * true, only the progress indicator is displayed.
 *
 * @param isSaving whether a save operation is in progress.
 * @param isSaved whether the current content has been saved.
 * @param testTag test tag applied to the save button when it is displayed.
 * @param enabled whether a player can edit a file or not
 * @param onSave called when the save button is pressed.
 */
@Composable
internal fun EditFileSaveButton(
    isSaving: Boolean,
    isSaved: Boolean,
    testTag: String,
    enabled: Boolean = true,
    onSave: () -> Unit,
) {
  if (isSaving) {
    Button(
        onClick = {},
        enabled = false,
        modifier = Modifier.fillMaxWidth().testTag(testTag),
    ) {
      CircularProgressIndicator(modifier = Modifier.size(20.dp).testTag("${testTag}_progress"))
    }
  } else {
    Button(
        onClick = onSave,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().testTag(testTag),
    ) {
      Text(stringResource(if (isSaved) R.string.edit_file_saved else R.string.common_save))
    }
  }
}

@Composable
internal fun EditFileError.text(): String =
    stringResource(
        when (this) {
          EditFileError.ACTION_NOT_FOUND_ERROR -> R.string.edit_file_error_action_not_found_error
          EditFileError.ACTION_NAME_ERROR -> R.string.edit_file_error_action_name_error
          EditFileError.CHARACTER_REQUIRED_ERROR ->
              R.string.edit_file_error_character_required_error
          EditFileError.CURRENT_HP_ERROR -> R.string.edit_file_error_current_hp_error
          EditFileError.CURRENT_HP_EXCEEDS_MAX_ERROR ->
              R.string.edit_file_error_current_hp_exceeds_max_error
          EditFileError.FILE_NOT_FOUND -> R.string.edit_file_error_file_not_found
          EditFileError.FOLDER_ERROR -> R.string.edit_file_error_folder_error
          EditFileError.INVALID_JSON_ERROR -> R.string.edit_file_error_invalid_json_error
          EditFileError.LOAD_BEFORE_SAVE_ERROR -> R.string.edit_file_error_load_before_save_error
          EditFileError.LOAD_ERROR -> R.string.edit_file_error_load_error
          EditFileError.LORE_REQUIRED_ERROR -> R.string.edit_file_error_lore_required_error
          EditFileError.MAX_HP_ERROR -> R.string.edit_file_error_max_hp_error
          EditFileError.SAVE_ERROR -> R.string.edit_file_error_save_error
          EditFileError.READ_ONLY_ERROR -> R.string.edit_file_error_read_only_error
          EditFileError.SECTION_NOT_FOUND_ERROR -> R.string.edit_file_error_section_not_found_error
          EditFileError.STAT_NOT_FOUND_ERROR -> R.string.edit_file_error_stat_not_found_error
          EditFileError.STAT_NAME_ERROR -> R.string.edit_file_error_stat_name_error
          EditFileError.STAT_VALUE_ERROR -> R.string.edit_file_error_stat_value_error
          EditFileError.LORE_SECTION_TITLE_ERROR ->
              R.string.edit_file_error_lore_section_title_error
          EditFileError.SERIALIZATION_FAILED -> R.string.edit_file_error_serialization_failed
          EditFileError.OFFLINE -> R.string.connection_lost
        }
    )
