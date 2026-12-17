// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.soundboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.soundboard.Soundboard
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.AppTopBar
import com.github.se.jdrnexus.ui.components.ConfirmItemDialog
import com.github.se.jdrnexus.ui.components.ConfirmItemDialogTags
import com.github.se.jdrnexus.ui.components.ScreenBottomBar

/** Size of the music note tile on the left of each card. */
private val ICON_TILE_SIZE = 56.dp

/** Space under the last card, so the "+" button never covers its open arrow. */
private val FAB_CLEARANCE = 88.dp

/** Size of the edit and delete icons, smaller than the open arrow as in the mockup. */
private val SMALL_ICON_SIZE = 20.dp

/** Test tags of the delete confirmation dialog. */
private val DELETE_DIALOG_TAGS =
    ConfirmItemDialogTags(
        dialog = C.Tag.soundboard_list_delete_dialog,
        message = C.Tag.soundboard_list_delete_message,
        confirm = C.Tag.soundboard_list_delete_confirm,
        progress = C.Tag.soundboard_list_delete_progress,
        cancel = C.Tag.soundboard_list_delete_cancel,
        needsConnection = C.Tag.soundboard_list_delete_needs_connection,
    )

// ============ Screen entry ============

/**
 * The list of the Game Master's soundboards: one card per board, to open it, edit it or delete it
 * after a confirmation, and a "+" button to create a new one.
 *
 * The screen holds no state: everything it shows comes from
 * [SoundboardListViewModelInterface.uiState], and every action calls the ViewModel or a navigation
 * callback. The "+" button is shown only when the list is shown: the empty state has its own New
 * soundboard button, and creating a board makes no sense while the list loads or failed to load.
 *
 * @param viewModel Lists and deletes the soundboards and exposes their state.
 * @param onBack Leaves the screen.
 * @param onOpen Opens the soundboard with the given id for playing.
 * @param onEdit Opens the editor on the soundboard with the given id, or on a new one when null.
 * @param onTabSelected Receives the shared bottom bar's tab selections.
 */
@Composable
fun SoundboardListScreen(
    viewModel: SoundboardListViewModelInterface,
    onBack: () -> Unit,
    onOpen: (soundboardId: String) -> Unit,
    onEdit: (soundboardId: String?) -> Unit,
    onTabSelected: (String) -> Unit,
) {
  val uiState by viewModel.uiState.collectAsState()

  Scaffold(
      topBar = {
        AppTopBar(title = stringResource(R.string.soundboard_list_title), onBack = onBack)
      },
      bottomBar = { ScreenBottomBar(selectedTab = "Campaigns", onTabSelected = onTabSelected) },
      floatingActionButton = {
        if (uiState.loadState == SoundboardLoadState.Ready) {
          AddSoundboardButton(onClick = { onEdit(null) })
        }
      },
      contentColor = MaterialTheme.colorScheme.onSurface,
  ) { padding ->
    val contentModifier = Modifier.fillMaxSize().padding(padding)
    when (val loadState = uiState.loadState) {
      SoundboardLoadState.Loading -> SoundboardLoading(contentModifier)
      is SoundboardLoadState.Failed ->
          SoundboardMessage(
              message = stringResource(soundboardErrorText(loadState.reason)),
              messageTag = C.Tag.soundboard_error,
              buttonText = stringResource(R.string.soundboard_retry),
              buttonTag = C.Tag.soundboard_retry,
              onClick = viewModel::retry,
              modifier = contentModifier,
          )
      SoundboardLoadState.Empty ->
          SoundboardMessage(
              message = stringResource(R.string.soundboard_list_empty),
              messageTag = C.Tag.soundboard_list_empty,
              buttonText = stringResource(R.string.soundboard_list_new),
              buttonTag = C.Tag.soundboard_list_new,
              onClick = { onEdit(null) },
              modifier = contentModifier,
          )
      SoundboardLoadState.Ready ->
          SoundboardListContent(
              soundboards = uiState.soundboards,
              actionsEnabled = !uiState.isDeleting,
              onOpen = onOpen,
              onEdit = onEdit,
              onDelete = viewModel::requestDelete,
              modifier = contentModifier,
          )
    }
  }

  uiState.pendingDeletion?.let { board ->
    ConfirmItemDialog(
        title = stringResource(R.string.soundboard_list_delete_title),
        message = stringResource(R.string.soundboard_list_delete_message, board.name),
        confirmLabel = stringResource(R.string.soundboard_list_delete_confirm),
        errorMessage = uiState.deleteError?.let { stringResource(soundboardErrorText(it)) } ?: "",
        isInProgress = uiState.isDeleting,
        onConfirm = viewModel::confirmDelete,
        onCancel = viewModel::dismissDelete,
        tags = DELETE_DIALOG_TAGS,
    )
  }
}

/**
 * The "+" button that opens the editor on a new soundboard, styled as the app's other FABs. While a
 * deletion runs, the confirmation dialog covers it.
 */
@Composable
private fun AddSoundboardButton(onClick: () -> Unit) {
  val colors = MaterialTheme.colorScheme
  FloatingActionButton(
      onClick = onClick,
      modifier = Modifier.testTag(C.Tag.soundboard_list_add),
      shape = RoundedCornerShape(50),
      containerColor = colors.primary,
      contentColor = colors.onPrimary,
  ) {
    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.soundboard_list_new))
  }
}

// ============ Ready content ============

/** The scrolling list: the number of boards, then one card per board. */
@Composable
private fun SoundboardListContent(
    soundboards: List<Soundboard>,
    actionsEnabled: Boolean,
    onOpen: (String) -> Unit,
    onEdit: (String) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier,
) {
  LazyColumn(
      modifier = modifier.testTag(C.Tag.soundboard_list_content),
      contentPadding =
          PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = FAB_CLEARANCE),
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text(
          pluralStringResource(R.plurals.soundboard_list_count, soundboards.size, soundboards.size),
          modifier = Modifier.testTag(C.Tag.soundboard_list_count),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          style = MaterialTheme.typography.labelMedium,
      )
    }
    items(soundboards, key = { it.id }) { board ->
      SoundboardCard(
          board = board,
          enabled = actionsEnabled,
          onOpen = { onOpen(board.id) },
          onEdit = { onEdit(board.id) },
          onDelete = { onDelete(board.id) },
      )
    }
  }
}

/**
 * One board's card: a music note tile, the board's name and contents with its edit and delete
 * buttons, and an arrow. Tapping the card or the arrow opens the board. Nothing reacts unless
 * [enabled].
 */
@Composable
private fun SoundboardCard(
    board: Soundboard,
    enabled: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Card(
      onClick = onOpen,
      enabled = enabled,
      modifier = Modifier.fillMaxWidth().testTag(C.Tag.soundboardListItem(board.id)),
      shape = RoundedCornerShape(16.dp),
      colors =
          CardDefaults.cardColors(
              containerColor = colors.surface,
              disabledContainerColor = colors.surface,
          ),
      border = BorderStroke(1.dp, colors.outline),
  ) {
    Row(
        modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      SoundboardIconTile()
      Column(Modifier.weight(1f)) {
        Text(
            stringResource(R.string.soundboard_list_label),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
        )
        Text(
            board.name,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            stringResource(
                R.string.soundboard_list_summary,
                pluralStringResource(
                    R.plurals.soundboard_list_playlists,
                    board.playlists.size,
                    board.playlists.size,
                ),
                pluralStringResource(
                    R.plurals.soundboard_list_effects,
                    board.effects.size,
                    board.effects.size,
                ),
            ),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Row {
          CardAction(
              icon = Icons.Filled.Edit,
              contentDescription = stringResource(R.string.soundboard_list_edit_cd, board.name),
              enabled = enabled,
              onClick = onEdit,
              tag = C.Tag.soundboardListEdit(board.id),
              iconSize = SMALL_ICON_SIZE,
          )
          CardAction(
              icon = Icons.Filled.Delete,
              contentDescription = stringResource(R.string.soundboard_list_delete_cd, board.name),
              enabled = enabled,
              onClick = onDelete,
              tag = C.Tag.soundboardListDelete(board.id),
              iconSize = SMALL_ICON_SIZE,
          )
        }
      }
      CardAction(
          icon = Icons.AutoMirrored.Filled.ArrowForward,
          contentDescription = stringResource(R.string.soundboard_list_open_cd, board.name),
          enabled = enabled,
          onClick = onOpen,
          tag = C.Tag.soundboardListOpen(board.id),
      )
    }
  }
}

/** An icon button of a card, drawn in the accent colour, and dimmed when not [enabled]. */
@Composable
private fun CardAction(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    tag: String,
    iconSize: Dp = 24.dp,
) {
  IconButton(
      onClick = onClick,
      enabled = enabled,
      modifier = Modifier.testTag(tag),
      colors =
          IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.primary),
  ) {
    Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(iconSize))
  }
}

/** The decorative rounded tile with a music note on the left of a card. */
@Composable
private fun SoundboardIconTile() {
  Box(
      modifier =
          Modifier.size(ICON_TILE_SIZE)
              .background(
                  MaterialTheme.colorScheme.surfaceContainerLowest,
                  RoundedCornerShape(12.dp),
              ),
      contentAlignment = Alignment.Center,
  ) {
    Icon(
        Icons.Filled.MusicNote,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
    )
  }
}
