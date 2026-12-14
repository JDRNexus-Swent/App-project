// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.github.se.jdrnexus.R

/** Test tags of a [DiscardChangesDialog], so each editor's dialog keeps its own. */
data class DiscardDialogTags(val dialog: String, val confirm: String, val cancel: String)

/**
 * Asks to confirm leaving an editor without saving its changes. Shared by the soundboard and
 * character sheet editors: the title and buttons are the same, and [body] says what that editor
 * loses. Back or a tap outside the dialog keeps editing, like the Keep editing button.
 *
 * @param body What will be lost, in the editor's own words.
 * @param tags Test tags of the dialog and its buttons.
 * @param onConfirm Called when the user discards the changes.
 * @param onDismiss Called when the user keeps editing.
 */
@Composable
fun DiscardChangesDialog(
    body: String,
    tags: DiscardDialogTags,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
  AlertDialog(
      onDismissRequest = onDismiss,
      modifier = Modifier.testTag(tags.dialog),
      title = { Text(stringResource(R.string.discard_changes_title)) },
      text = { Text(body) },
      confirmButton = {
        TextButton(onClick = onConfirm, modifier = Modifier.testTag(tags.confirm)) {
          Text(stringResource(R.string.discard_changes_confirm))
        }
      },
      dismissButton = {
        TextButton(onClick = onDismiss, modifier = Modifier.testTag(tags.cancel)) {
          Text(stringResource(R.string.discard_changes_cancel))
        }
      },
  )
}
