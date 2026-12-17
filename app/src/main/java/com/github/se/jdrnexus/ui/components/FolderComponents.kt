// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.sheet.characterSheetSummary
import com.github.se.jdrnexus.model.text.cutToLength
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.FileSortOrder
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.resources.C

/**
 * The folder card shared by the Group Workspace, the Personal Space and the document search, so
 * folders look and behave the same in all three. Each screen decides which actions the user may
 * take: an action is shown only when its callback is given, so an unavailable action is neither
 * displayed nor reachable.
 *
 * @param folder The folder to show; its name is the title.
 * @param onOpen Called when the card is clicked, to open the folder.
 * @param modifier Applied to the card; a test tag given here replaces the card's own.
 * @param description The line under the name: the folder's content by default, the folder's path in
 *   search. When blank, the card says to open the folder to view its contents.
 * @param onEdit Renames the folder, or null when the user may not rename it.
 * @param onRemove Removes the folder, or null when the user may not remove it.
 * @param onToggleVisibility Hides or shows the folder, or null when the user may not change it.
 * @param isHidden Whether the folder is hidden, which picks the visibility icon.
 * @param actionsEnabled Whether the actions can be clicked; false while an operation runs.
 * @param removeDescription Accessibility label of the remove action, taking the folder's name. It
 *   defaults to the Group Workspace's "Remove"; the Personal Space passes its "Delete".
 */
@Composable
fun FolderCard(
    folder: JDRFile,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    description: String = folder.content,
    onEdit: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    onToggleVisibility: (() -> Unit)? = null,
    isHidden: Boolean = false,
    actionsEnabled: Boolean = true,
    @StringRes removeDescription: Int = R.string.workspace_remove_description,
) {
  WorkspaceItemCard(
      file = folder,
      icon = workspaceItemIcon(folder.type),
      typeLabel = stringResource(workspaceItemTypeLabel(folder.type)),
      title = folder.name,
      description = description,
      emptyDescription = stringResource(R.string.workspace_open_folder_description),
      showOpenArrow = true,
      onOpen = onOpen,
      modifier = modifier,
      onEdit = onEdit,
      onRemove = onRemove,
      onToggleVisibility = onToggleVisibility,
      isHidden = isHidden,
      actionsEnabled = actionsEnabled,
      removeDescription = removeDescription,
  )
}

/**
 * The card of a file (character sheet, lore or image), shared by the Group Workspace, the Personal
 * Space and the document search so their files look like their folders ([FolderCard]): same layout,
 * icon and buttons. A character shows the name and HP read from its sheet, never its JSON; other
 * files show their name. An action is shown only when its callback is given.
 *
 * @param file The file to show.
 * @param onOpen Called when the card is clicked, to open the file.
 * @param modifier Applied to the card; a test tag given here replaces the card's own.
 * @param description The line under the name, or null for the default: a character's HP, nothing
 *   for other files. Search passes the file's path. When blank, the card says there is no
 *   description.
 * @param onEdit Edits the file, or null when the user may not edit it.
 * @param onRemove Removes or deletes the file, or null when the user may not.
 * @param removeDescription Accessibility label of the remove action, taking the file's name. It
 *   defaults to the Group Workspace's "Remove"; the Personal Space passes its "Delete".
 * @param onToggleVisibility Hides or shows the file, or null when the user may not change it.
 * @param isHidden Whether the file is hidden, which picks the visibility icon.
 * @param actionsEnabled Whether the actions can be clicked; false while an operation runs.
 */
@Composable
fun FileCard(
    file: JDRFile,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    onEdit: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    @StringRes removeDescription: Int = R.string.workspace_remove_description,
    onToggleVisibility: (() -> Unit)? = null,
    isHidden: Boolean = false,
    actionsEnabled: Boolean = true,
) {
  // A character's content is its sheet JSON: show what it holds, never the JSON itself.
  val character =
      if (file.type == DocumentType.CHARACTER) {
        remember(file.content) { characterSheetSummary(file.content) }
      } else {
        null
      }
  WorkspaceItemCard(
      file = file,
      icon = workspaceItemIcon(file.type),
      typeLabel = stringResource(workspaceItemTypeLabel(file.type)),
      title =
          if (character == null) file.name
          else character.name ?: stringResource(R.string.workspace_new_character),
      // Only a character's HP is shown: a lore's content is JSON and an image's a storage path.
      description =
          description
              ?: character?.hp?.let {
                stringResource(R.string.workspace_character_hp, it.current, it.max)
              }
              ?: "",
      emptyDescription = stringResource(R.string.workspace_no_description),
      showOpenArrow = false,
      onOpen = onOpen,
      modifier = modifier,
      onEdit = onEdit,
      onRemove = onRemove,
      onToggleVisibility = onToggleVisibility,
      isHidden = isHidden,
      actionsEnabled = actionsEnabled,
      removeDescription = removeDescription,
  )
}

/**
 * The icon of a workspace item of [type], used by the cards of both workspaces and by the Group
 * Workspace's share dialog. Every type is listed, so a new one does not compile until it has its
 * own icon. A group root is shown as the folder it is.
 */
fun workspaceItemIcon(type: DocumentType): ImageVector =
    when (type) {
      DocumentType.FOLDER,
      DocumentType.GROUP_ROOT -> Icons.Filled.Folder
      DocumentType.TEXT -> Icons.Filled.Description
      DocumentType.CHARACTER -> Icons.Filled.People
      DocumentType.IMAGE -> Icons.Filled.Image
    }

/**
 * The type label of a workspace item of [type], shown on its card above the name. Every type is
 * listed, as in [workspaceItemIcon].
 */
@StringRes
fun workspaceItemTypeLabel(type: DocumentType): Int =
    when (type) {
      DocumentType.FOLDER,
      DocumentType.GROUP_ROOT -> R.string.workspace_folder_type
      DocumentType.TEXT -> R.string.workspace_text_type
      DocumentType.CHARACTER -> R.string.workspace_character_type
      DocumentType.IMAGE -> R.string.image_type
    }

/**
 * The layout shared by the cards of both workspaces and the search: folders ([FolderCard]) and
 * files ([FileCard]). It shows the item's type icon in a lighter square, the type label, title and
 * description, the allowed actions ([ItemActions]) and, for a folder, the open arrow. An action is
 * shown only when its callback is not null.
 *
 * [removeDescription] is the accessibility label of the remove action, taking the item's name.
 * [FolderCard] and [FileCard] default it to the Group Workspace's "Remove": a screen whose remove
 * action deletes (the Personal Space) must pass its "Delete". [modifier] comes before the card's
 * own test tag, so a tag it holds replaces that one.
 */
@Composable
private fun WorkspaceItemCard(
    file: JDRFile,
    icon: ImageVector,
    typeLabel: String,
    title: String,
    description: String,
    emptyDescription: String,
    showOpenArrow: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier,
    onEdit: (() -> Unit)?,
    onRemove: (() -> Unit)?,
    onToggleVisibility: (() -> Unit)?,
    isHidden: Boolean,
    actionsEnabled: Boolean,
    @StringRes removeDescription: Int,
) {
  val colors = MaterialTheme.colorScheme
  Card(
      modifier =
          modifier.fillMaxWidth().clickable(onClick = onOpen).testTag(C.Tag.workspaceItem(file.id)),
      shape = RoundedCornerShape(17.dp),
      border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.65f)),
      colors = CardDefaults.cardColors(containerColor = colors.surface),
  ) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      // Icon inside a lighter square
      Surface(
          modifier = Modifier.size(62.dp),
          shape = RoundedCornerShape(13.dp),
          color = colors.background,
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
              imageVector = icon,
              contentDescription = null,
              tint = colors.primary,
              modifier = Modifier.size(30.dp).testTag(C.Tag.workspaceItemIcon(file.id)),
          )
        }
      }

      Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
            text = typeLabel,
            style = MaterialTheme.typography.labelSmall,
            color = colors.tertiary,
        )
        Text(
            text = title,
            modifier = Modifier.testTag(C.Tag.workspaceItemTitle(file.id)),
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = description.replace("\n", " ").ifBlank { emptyDescription },
            modifier = Modifier.testTag(C.Tag.workspaceItemDescription(file.id)),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            color = colors.tertiary,
        )

        ItemActions(
            file = file,
            onEdit = onEdit,
            onRemove = onRemove,
            onToggleVisibility = onToggleVisibility,
            isHidden = isHidden,
            actionsEnabled = actionsEnabled,
            removeDescription = removeDescription,
        )
      }

      if (showOpenArrow) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = stringResource(R.string.workspace_open_description, file.name),
            tint = colors.primary,
        )
      }
    }
  }
}

/**
 * The action buttons of a workspace card, shared by every card of the Group Workspace and the
 * Personal Space so their buttons look and behave the same. An action is shown only when its
 * callback is not null; nothing is shown when all are null.
 *
 * @param file The item the actions apply to; its name labels them for accessibility.
 * @param onEdit Edits the item, or null when the user may not edit it.
 * @param onRemove Removes or deletes the item, or null when the user may not.
 * @param onToggleVisibility Hides or shows the item, or null when the user may not change it.
 * @param isHidden Whether the item is hidden, which picks the visibility icon.
 * @param actionsEnabled Whether the actions can be clicked; false while an operation runs.
 * @param removeDescription Accessibility label of the remove action, taking the item's name.
 */
@Composable
fun ItemActions(
    file: JDRFile,
    onEdit: (() -> Unit)?,
    onRemove: (() -> Unit)?,
    @StringRes removeDescription: Int,
    onToggleVisibility: (() -> Unit)? = null,
    isHidden: Boolean = false,
    actionsEnabled: Boolean = true,
) {
  if (onEdit == null && onRemove == null && onToggleVisibility == null) return
  Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    onEdit?.let {
      CardAction(
          icon = Icons.Default.Edit,
          description = stringResource(R.string.workspace_edit_description, file.name),
          tag = C.Tag.workspaceEdit(file.id),
          enabled = actionsEnabled,
          onClick = it,
      )
    }
    onRemove?.let {
      CardAction(
          icon = Icons.Default.Delete,
          description = stringResource(removeDescription, file.name),
          tag = C.Tag.workspaceRemove(file.id),
          enabled = actionsEnabled,
          onClick = it,
      )
    }
    onToggleVisibility?.let {
      CardAction(
          icon = if (isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
          description =
              if (isHidden) {
                stringResource(R.string.workspace_show_description, file.name)
              } else {
                stringResource(R.string.workspace_hide_description, file.name)
              },
          tag = C.Tag.workspaceVisibility(file.id),
          enabled = actionsEnabled,
          onClick = it,
      )
    }
  }
}

/** One of the card's action buttons. */
@Composable
private fun CardAction(
    icon: ImageVector,
    description: String,
    tag: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
  IconButton(
      onClick = onClick,
      enabled = enabled,
      modifier = Modifier.size(36.dp).testTag(tag),
  ) {
    Icon(icon, contentDescription = description, tint = MaterialTheme.colorScheme.onSecondary)
  }
}

/**
 * The dialog that renames a file or folder, shared by the Group Workspace and the Personal Space so
 * both look and behave the same. It cannot be dismissed while [isInProgress].
 *
 * @param isFolder Whether the item is a folder, which picks the dialog title.
 * @param name Current text of the name field.
 * @param onNameChange Called with the new text when the user edits the name.
 * @param errorMessage Error to show under the field, or blank for none.
 * @param isInProgress Whether the rename is running: disables the field and buttons.
 * @param onSave Called when the user confirms the new name.
 * @param onCancel Called when the user cancels or dismisses the dialog.
 * @param isOnline Whether the device is online. The group workspace passes it, since renaming there
 *   needs the server: offline, Save is disabled with a "Needs a connection" line. The personal
 *   space keeps the default, as it renames offline.
 */
@Composable
fun EditItemDialog(
    isFolder: Boolean,
    name: String,
    onNameChange: (String) -> Unit,
    errorMessage: String,
    isInProgress: Boolean,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    isOnline: Boolean = true,
) {
  AlertDialog(
      modifier = Modifier.testTag(C.Tag.workspace_edit_item_dialog),
      containerColor = color().surface,
      onDismissRequest = {
        if (!isInProgress) {
          onCancel()
        }
      },
      title = {
        Text(
            if (isFolder) {
              stringResource(R.string.workspace_edit_folder)
            } else {
              stringResource(R.string.workspace_edit_file)
            },
            color = color().tertiary,
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
              modifier = Modifier.testTag(C.Tag.workspace_edit_item_name_input),
              value = name,
              // Both workspaces rename through this dialog, so the length limit lives here.
              onValueChange = { onNameChange(it.cutToLength(JDRFile.MAX_NAME_LENGTH)) },
              label = { Text(stringResource(R.string.workspace_name), color = color().primary) },
              keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
              singleLine = true,
              enabled = !isInProgress,
              colors = appFieldColors(),
              isError = errorMessage.isNotBlank(),
              supportingText = {
                FileNameSupportingText(name) {
                  if (errorMessage.isNotBlank()) {
                    Text(text = errorMessage)
                  }
                }
              },
          )
          NeedsConnectionHint(isOnline = isOnline, tag = C.Tag.workspace_dialog_needs_connection)
        }
      },
      confirmButton = {
        TextButton(
            modifier = Modifier.testTag(C.Tag.workspace_edit_item_save),
            enabled = isOnline && !isInProgress,
            onClick = onSave,
        ) {
          OperationButtonContent(
              isInProgress = isInProgress,
              progressTag = C.Tag.workspace_edit_item_progress,
              label = stringResource(R.string.workspace_save),
          )
        }
      },
      dismissButton = {
        TextButton(
            modifier = Modifier.testTag(C.Tag.workspace_edit_item_cancel),
            enabled = !isInProgress,
            onClick = onCancel,
        ) {
          Text(stringResource(R.string.workspace_cancel), color = color().primary)
        }
      },
  )
}

/** Test tags of a [ConfirmItemDialog], so each screen's dialog keeps its own. */
data class ConfirmItemDialogTags(
    val dialog: String,
    val message: String,
    val confirm: String,
    val progress: String,
    val cancel: String,
    val needsConnection: String,
)

/**
 * The dialog asking to confirm an action on an item, shared by the Group Workspace (removing an
 * item from the group) and the Personal Space (deleting an item) so both look and behave the same.
 * It cannot be dismissed while [isInProgress].
 *
 * @param title Title of the dialog.
 * @param message What the action will do.
 * @param confirmLabel Label of the confirm button.
 * @param errorMessage Error of the last attempt, shown above the message, or blank for none.
 * @param isInProgress Whether the action is running: shows a progress in the confirm button and
 *   disables cancelling.
 * @param confirmEnabled Whether the confirm button can be clicked; never while [isInProgress].
 * @param onConfirm Called when the user confirms.
 * @param onCancel Called when the user cancels or dismisses the dialog.
 * @param tags Test tags of the dialog and its parts.
 * @param isOnline Whether the device is online. A screen whose action needs the server passes it:
 *   offline, a "Needs a connection" line tagged [ConfirmItemDialogTags.needsConnection] is shown.
 */
@Composable
fun ConfirmItemDialog(
    title: String,
    message: String,
    confirmLabel: String,
    errorMessage: String,
    isInProgress: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    tags: ConfirmItemDialogTags,
    confirmEnabled: Boolean = !isInProgress,
    isOnline: Boolean = true,
) {
  AlertDialog(
      modifier = Modifier.testTag(tags.dialog),
      containerColor = color().surface,
      onDismissRequest = {
        if (!isInProgress) {
          onCancel()
        }
      },
      title = { Text(title, color = color().tertiary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          if (errorMessage.isNotBlank()) {
            Text(text = errorMessage, color = MaterialTheme.colorScheme.error)
          }
          Text(message, modifier = Modifier.testTag(tags.message), color = color().onSecondary)
          NeedsConnectionHint(isOnline = isOnline, tag = tags.needsConnection)
        }
      },
      confirmButton = {
        TextButton(
            modifier = Modifier.testTag(tags.confirm),
            enabled = confirmEnabled && !isInProgress,
            onClick = onConfirm,
        ) {
          OperationButtonContent(
              isInProgress = isInProgress,
              progressTag = tags.progress,
              label = confirmLabel,
          )
        }
      },
      dismissButton = {
        TextButton(
            modifier = Modifier.testTag(tags.cancel),
            enabled = !isInProgress,
            onClick = onCancel,
        ) {
          Text(stringResource(R.string.workspace_cancel), color = color().primary)
        }
      },
  )
}

@Composable
internal fun OperationButtonContent(
    isInProgress: Boolean,
    progressTag: String,
    label: String,
) {
  Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (isInProgress) {
      CircularProgressIndicator(
          modifier = Modifier.size(16.dp).testTag(progressTag),
          strokeWidth = 2.dp,
      )
    }
    Text(label, color = color().primary)
  }
}

@Composable
internal fun color(): ColorScheme {
  return MaterialTheme.colorScheme
}

/**
 * The sort button shared by the Personal space and the Group workspace: it opens a menu of every
 * [FileSortOrder], the current one checked, and calls [onSortOrderSelected] with the one chosen.
 *
 * @param sortOrder The order the list follows now.
 * @param onSortOrderSelected Called with the chosen order; the menu closes.
 */
@Composable
fun SortOrderButton(
    sortOrder: FileSortOrder,
    onSortOrderSelected: (FileSortOrder) -> Unit,
) {
  // Saveable, so the menu stays open across a rotation.
  var expanded by rememberSaveable { mutableStateOf(false) }
  Box {
    IconButton(
        onClick = { expanded = true },
        modifier = Modifier.testTag(C.Tag.sort_order_button),
    ) {
      Icon(
          imageVector = Icons.AutoMirrored.Filled.Sort,
          contentDescription = stringResource(R.string.sort_order_button),
      )
    }
    // Same rounded corners, thin border and surface as the workspace cards.
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = { expanded = false },
        shape = RoundedCornerShape(12.dp),
        containerColor = color().surface,
        border = BorderStroke(1.dp, color().outline.copy(alpha = 0.65f)),
    ) {
      FileSortOrder.entries.forEach { order ->
        val isCurrent = order == sortOrder
        DropdownMenuItem(
            text = {
              Text(
                  stringResource(order.labelResource),
                  color = if (isCurrent) color().primary else color().onSurface,
              )
            },
            onClick = {
              expanded = false
              onSortOrderSelected(order)
            },
            trailingIcon = {
              if (isCurrent) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = stringResource(R.string.sort_order_selected),
                    tint = color().primary,
                )
              }
            },
            modifier = Modifier.testTag(C.Tag.sortOrderOption(order.name)),
        )
      }
    }
  }
}

/**
 * The actions of the Personal space and Group workspace top bars: the [SortOrderButton], then the
 * search button. Meant for `AppTopBar`'s `trailingContent`.
 *
 * @param sortOrder The order the list follows now.
 * @param onSortOrderSelected Called with the order chosen in the sort menu.
 * @param onSearchClicked Called when the search button is pressed.
 */
@Composable
fun SortAndSearchActions(
    sortOrder: FileSortOrder,
    onSortOrderSelected: (FileSortOrder) -> Unit,
    onSearchClicked: () -> Unit,
) {
  SortOrderButton(sortOrder = sortOrder, onSortOrderSelected = onSortOrderSelected)
  IconButton(onClick = onSearchClicked, modifier = Modifier.testTag(C.Tag.search_open)) {
    Icon(
        imageVector = Icons.Filled.Search,
        contentDescription = stringResource(R.string.search_open),
    )
  }
}

/** Menu label of this order. */
private val FileSortOrder.labelResource: Int
  get() =
      when (this) {
        FileSortOrder.NAME -> R.string.sort_order_name
        FileSortOrder.NAME_FOLDERS_FIRST -> R.string.sort_order_name_folders_first
        FileSortOrder.TYPE -> R.string.sort_order_type
      }
