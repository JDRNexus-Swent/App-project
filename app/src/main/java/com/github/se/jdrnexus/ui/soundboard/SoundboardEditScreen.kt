// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.github.se.jdrnexus.ui.soundboard

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.soundboard.Soundboard
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.AppTopBar
import com.github.se.jdrnexus.ui.components.ScreenBottomBar
import sh.calvin.reorderable.ReorderableColumn
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.ReorderableListItemScope
import sh.calvin.reorderable.rememberReorderableLazyListState

/** MIME type of the files the Game Master can import: the soundboard only plays mp3. */
private const val MP3_MIME_TYPE = "audio/mpeg"

// ============ Screen entry ============

/**
 * The soundboard editor: the soundboard's name, its ambience playlists and tracks, and its sound
 * effects, saved together with Save soundboard.
 *
 * The draft comes from [SoundboardEditViewModelInterface.uiState]. Names are edited in place, one
 * ViewModel call per keystroke. Errors are shown inline, next to the control that caused them. Back
 * and bottom navigation call [SoundboardEditViewModelInterface.requestLeave], which asks before
 * discarding unsaved changes. Completion is forwarded once the screen's lifecycle is resumed.
 *
 * @param viewModel Edits the draft and exposes its state.
 * @param soundboardId The soundboard to edit, or null to create a new one.
 * @param onDone Returns to playback after saving or leaving via Back.
 * @param onTabSelected Navigates to the selected tab after discarding the draft.
 */
@Composable
fun SoundboardEditScreen(
    viewModel: SoundboardEditViewModelInterface,
    soundboardId: String?,
    onDone: () -> Unit,
    onTabSelected: (String) -> Unit,
) {
  val uiState by viewModel.uiState.collectAsState()
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  LaunchedEffect(viewModel, soundboardId) { viewModel.loadSoundboard(soundboardId) }
  LaunchedEffect(lifecycle, uiState.status) {
    val leave: () -> Unit =
        when (uiState.status) {
          SoundboardEditStatus.SAVED -> onDone
          SoundboardEditStatus.DISCARDED -> {
            val tab = uiState.leaveTab
            if (tab == null) onDone else ({ onTabSelected(tab) })
          }
          else -> return@LaunchedEffect
        }
    lifecycle.withResumed(leave)
  }
  BackHandler { viewModel.requestLeave() }

  Scaffold(
      topBar = {
        AppTopBar(
            title = stringResource(R.string.soundboard_edit_title),
            titleContent = {
              SoundboardHeader(
                  label = stringResource(R.string.soundboard_edit_header_label),
                  title = stringResource(R.string.soundboard_edit_title),
              )
            },
            onBack = { viewModel.requestLeave() },
        )
      },
      bottomBar = {
        ScreenBottomBar(
            selectedTab = "Campaigns",
            onTabSelected = { viewModel.requestLeave(it) },
            enabled =
                uiState.status == SoundboardEditStatus.IDLE && !uiState.isDiscardDialogVisible,
        )
      },
      contentColor = MaterialTheme.colorScheme.onSurface,
  ) { padding ->
    val draft = uiState.draft
    // enableEdgeToEdge() keeps the window from resizing for the keyboard: imePadding lifts the
    // content above it, and consuming the bars' padding first keeps them from counting twice.
    val contentModifier =
        Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()
    when (val loadState = uiState.loadState) {
      SoundboardEditLoadState.Loading ->
          Box(contentModifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.testTag(C.Tag.soundboard_edit_loading))
          }
      is SoundboardEditLoadState.Failed ->
          Column(
              modifier = contentModifier.padding(24.dp),
              verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
              horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
                stringResource(soundboardErrorText(loadState.reason)),
                modifier = Modifier.testTag(C.Tag.soundboard_edit_error),
                style = MaterialTheme.typography.bodyLarge,
            )
            Button(
                onClick = { viewModel.loadSoundboard(soundboardId) },
                modifier = Modifier.testTag(C.Tag.soundboard_edit_retry),
            ) {
              Text(stringResource(R.string.soundboard_retry))
            }
          }
      SoundboardEditLoadState.Ready ->
          if (draft != null) {
            SoundboardEditContent(draft, uiState, viewModel, contentModifier)
          }
    }
  }

  if (uiState.isDiscardDialogVisible) {
    DiscardDialog(onConfirm = viewModel::discard, onDismiss = viewModel::dismissDiscardDialog)
  }
}

// ============ Draft content ============

/**
 * The draft, top to bottom as in the mockup: the name field, the ambience card, the sound effects
 * card and Save soundboard.
 *
 * While the draft is being saved or discarded, nothing can be edited. While a file is imported, the
 * draft stays editable but no second import or save can start.
 */
@Composable
private fun SoundboardEditContent(
    draft: Soundboard,
    uiState: SoundboardEditUiState,
    viewModel: SoundboardEditViewModelInterface,
    modifier: Modifier,
) {
  val status = uiState.status
  val isIdle = status == SoundboardEditStatus.IDLE
  val canEdit =
      isIdle ||
          status == SoundboardEditStatus.IMPORTING_TRACK ||
          status == SoundboardEditStatus.IMPORTING_EFFECT

  LazyColumn(
      modifier = modifier.testTag(C.Tag.soundboard_edit_content),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      OutlinedTextField(
          value = draft.name,
          onValueChange = viewModel::renameSoundboard,
          enabled = canEdit,
          label = { Text(stringResource(R.string.soundboard_edit_name_label)) },
          isError = uiState.nameError != null,
          supportingText = uiState.nameError?.let { { Text(nameErrorText(it)) } },
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag(C.Tag.soundboard_edit_name),
      )
    }
    item { AmbienceEditor(draft, uiState, viewModel, canEdit, isIdle) }
    item { EffectsEditor(draft, uiState, viewModel, canEdit, isIdle) }
    item {
      if (uiState.error is SoundboardEditError.Save) {
        InlineError(
            soundboardErrorText((uiState.error as SoundboardEditError.Save).reason),
            C.Tag.soundboard_edit_save_error,
        )
      }
      Button(
          onClick = viewModel::save,
          enabled = uiState.canSave && isIdle,
          modifier = Modifier.fillMaxWidth().testTag(C.Tag.soundboard_edit_save),
          shape = RoundedCornerShape(12.dp),
      ) {
        if (status == SoundboardEditStatus.SAVING) {
          CircularProgressIndicator(
              modifier = Modifier.size(18.dp).testTag(C.Tag.soundboard_edit_save_progress),
              color = LocalContentColor.current,
              strokeWidth = 2.dp,
          )
        } else {
          Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
        }
        Text(stringResource(R.string.soundboard_edit_save), Modifier.padding(start = 8.dp))
      }
    }
  }
}

/** The message shown under the name field for [error]. */
@Composable
private fun nameErrorText(error: SoundboardNameError): String =
    when (error) {
      SoundboardNameError.EMPTY -> stringResource(R.string.soundboard_edit_name_empty)
      SoundboardNameError.TOO_LONG ->
          pluralStringResource(
              R.plurals.soundboard_edit_name_too_long,
              SoundboardEditViewModelInterface.MAX_NAME_LENGTH,
              SoundboardEditViewModelInterface.MAX_NAME_LENGTH,
          )
    }

// ============ Ambience ============

/**
 * The ambience card: the playlist tabs, Add playlist, the selected playlist's name and remove
 * button, its tracks (or a hint when it has none) and Add track. Add track opens the system file
 * picker for an mp3 and imports it into the selected playlist; it is disabled until a playlist
 * exists. A long press drags a tab to reorder the playlists, and a track's handle drags it within
 * the playlist; both also offer move actions to accessibility services.
 *
 * Known limits of the track drag: it only reaches rows on screen (the card doesn't scroll while
 * dragging), and a track import that finishes mid-drag cancels the drag without moving the track.
 */
@Composable
private fun AmbienceEditor(
    draft: Soundboard,
    uiState: SoundboardEditUiState,
    viewModel: SoundboardEditViewModelInterface,
    canEdit: Boolean,
    isIdle: Boolean,
) {
  val selected = draft.playlists.firstOrNull { it.id == uiState.selectedPlaylistId }
  val newPlaylistName = stringResource(R.string.soundboard_edit_new_playlist)
  val picker =
      rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val playlistId = uiState.selectedPlaylistId
        if (uri != null && playlistId != null) viewModel.importTrack(playlistId, uri)
      }
  val trackCount = selected?.tracks?.size ?: 0
  val tabsState = rememberLazyListState()
  val reorderableTabs =
      rememberReorderableLazyListState(tabsState) { from, to ->
        viewModel.movePlaylist(from.key as String, to.index)
      }
  val moveLeft = stringResource(R.string.soundboard_edit_move_left)
  val moveRight = stringResource(R.string.soundboard_edit_move_right)

  SoundboardSection(
      title = stringResource(R.string.soundboard_ambience),
      trailing =
          pluralStringResource(R.plurals.soundboard_edit_tracks_count, trackCount, trackCount),
  ) {
    LazyRow(
        state = tabsState,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      itemsIndexed(draft.playlists, key = { _, playlist -> playlist.id }) { index, playlist ->
        ReorderableItem(reorderableTabs, key = playlist.id) {
          PlaylistTab(
              playlist = playlist,
              isSelected = playlist.id == uiState.selectedPlaylistId,
              isPlaying = false,
              onClick = { viewModel.selectPlaylist(playlist.id) },
              enabled = canEdit,
              modifier =
                  Modifier.longPressDraggableHandle(enabled = canEdit).moveActions(
                      index,
                      draft.playlists.lastIndex,
                      canEdit,
                      moveLeft,
                      moveRight,
                  ) {
                    viewModel.movePlaylist(playlist.id, it)
                  },
          )
        }
      }
    }
    // Under the tabs rather than after them, so it stays visible however many playlists exist.
    TextButton(
        onClick = { viewModel.addPlaylist(newPlaylistName) },
        enabled = canEdit,
        modifier = Modifier.testTag(C.Tag.soundboard_edit_add_playlist),
    ) {
      Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
      Text(stringResource(R.string.soundboard_edit_add_playlist))
    }
    if (draft.playlists.isEmpty()) EmptyHint(R.string.soundboard_edit_no_playlist)
    if (selected != null) {
      Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        // Keyed by playlist: switching to another playlist, new or existing, starts a fresh field
        // (cursor at the start, no focus) instead of keeping the previous playlist's cursor.
        key(selected.id) {
          OutlinedTextField(
              value = selected.name,
              onValueChange = { viewModel.renamePlaylist(selected.id, it) },
              enabled = canEdit,
              label = { Text(stringResource(R.string.soundboard_edit_playlist_name)) },
              isError = selected.name.isBlank(),
              supportingText =
                  if (selected.name.isBlank()) {
                    { Text(stringResource(R.string.soundboard_edit_name_required)) }
                  } else null,
              keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
              singleLine = true,
              modifier = Modifier.weight(1f).testTag(C.Tag.soundboard_edit_playlist_name),
          )
        }
        RemoveButton(
            contentDescription =
                if (selected.name.isBlank()) {
                  stringResource(R.string.soundboard_edit_remove_unnamed_playlist_cd)
                } else stringResource(R.string.soundboard_edit_remove_playlist_cd, selected.name),
            enabled = canEdit,
            onClick = { viewModel.removePlaylist(selected.id) },
            tag = C.Tag.soundboard_edit_remove_playlist,
        )
      }
      if (selected.tracks.isEmpty()) {
        EmptyHint(R.string.soundboard_no_tracks)
      } else {
        ReorderableColumn(
            list = selected.tracks,
            onSettle = { from, to ->
              selected.tracks.getOrNull(from)?.let {
                viewModel.moveTrack(selected.id, it.audio.id, to)
              }
            },
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) { index, track, _ ->
          // ReorderableColumn places rows by position. Keyed by sound, so a row that takes the
          // position of a removed one starts unfocused instead of inheriting its focus; a row
          // that shifts up loses its own.
          key(track.audio.id) {
            ReorderableItem {
              SoundRow(
                  icon = Icons.Outlined.MusicNote,
                  name = track.name,
                  subtitle =
                      stringResource(
                          R.string.soundboard_edit_track_subtitle,
                          formatDuration(track.audio.durationMs),
                      ),
                  enabled = canEdit,
                  onRename = { viewModel.renameTrack(selected.id, track.audio.id, it) },
                  onRemove = { viewModel.removeTrack(selected.id, track.audio.id) },
                  index = index,
                  lastIndex = selected.tracks.lastIndex,
                  onMove = { viewModel.moveTrack(selected.id, track.audio.id, it) },
                  dragTag = C.Tag.soundboardEditTrackDrag(track.audio.id),
                  nameTag = C.Tag.soundboardEditTrackName(track.audio.id),
                  removeTag = C.Tag.soundboardEditTrackRemove(track.audio.id),
              )
            }
          }
        }
      }
    }
    AddButton(
        text = stringResource(R.string.soundboard_edit_add_track),
        enabled = isIdle && selected != null,
        isImporting = uiState.status == SoundboardEditStatus.IMPORTING_TRACK,
        onClick = { picker.launch(MP3_MIME_TYPE) },
        tag = C.Tag.soundboard_edit_add_track,
        progressTag = C.Tag.soundboard_edit_add_track_progress,
    )
    (uiState.error as? SoundboardEditError.ImportTrack)?.let {
      InlineError(soundboardErrorText(it.reason), C.Tag.soundboard_edit_track_error)
    }
  }
}

// ============ Sound effects ============

/**
 * The sound effects card: one row per effect (or a hint when there are none) and Add sound, which
 * opens the system file picker for an mp3 and imports it as an effect with the default icon. A
 * row's handle drags it to reorder the effects, and offers move actions to accessibility services.
 *
 * Known limits of the drag: it only reaches rows on screen (the card doesn't scroll while
 * dragging), and an effect import that finishes mid-drag cancels the drag without moving the
 * effect.
 */
@Composable
private fun EffectsEditor(
    draft: Soundboard,
    uiState: SoundboardEditUiState,
    viewModel: SoundboardEditViewModelInterface,
    canEdit: Boolean,
    isIdle: Boolean,
) {
  val picker =
      rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let(viewModel::importSoundEffect)
      }

  SoundboardSection(
      title = stringResource(R.string.soundboard_effects),
      trailing =
          pluralStringResource(
              R.plurals.soundboard_edit_sounds_count,
              draft.effects.size,
              draft.effects.size,
          ),
  ) {
    if (draft.effects.isEmpty()) {
      EmptyHint(R.string.soundboard_edit_no_effects)
    } else {
      ReorderableColumn(
          list = draft.effects,
          onSettle = { from, to ->
            draft.effects.getOrNull(from)?.let { viewModel.moveSoundEffect(it.audio.id, to) }
          },
          verticalArrangement = Arrangement.spacedBy(10.dp),
      ) { index, effect, _ ->
        key(effect.audio.id) {
          ReorderableItem {
            SoundRow(
                icon = effect.icon.imageVector(),
                name = effect.name,
                subtitle =
                    stringResource(
                        R.string.soundboard_edit_effect_subtitle,
                        formatDuration(effect.audio.durationMs),
                    ),
                enabled = canEdit,
                onRename = { viewModel.renameSoundEffect(effect.audio.id, it) },
                onRemove = { viewModel.removeSoundEffect(effect.audio.id) },
                index = index,
                lastIndex = draft.effects.lastIndex,
                onMove = { viewModel.moveSoundEffect(effect.audio.id, it) },
                dragTag = C.Tag.soundboardEditEffectDrag(effect.audio.id),
                nameTag = C.Tag.soundboardEditEffectName(effect.audio.id),
                removeTag = C.Tag.soundboardEditEffectRemove(effect.audio.id),
            )
          }
        }
      }
    }
    AddButton(
        text = stringResource(R.string.soundboard_edit_add_sound),
        enabled = isIdle,
        isImporting = uiState.status == SoundboardEditStatus.IMPORTING_EFFECT,
        onClick = { picker.launch(MP3_MIME_TYPE) },
        tag = C.Tag.soundboard_edit_add_sound,
        progressTag = C.Tag.soundboard_edit_add_sound_progress,
    )
    (uiState.error as? SoundboardEditError.ImportEffect)?.let {
      InlineError(soundboardErrorText(it.reason), C.Tag.soundboard_edit_effect_error)
    }
  }
}

// ============ Rows and buttons shared by both cards ============

/** A one-line hint, in the muted text colour, that stands in for an empty list in a card. */
@Composable
private fun EmptyHint(@StringRes message: Int) {
  Text(
      stringResource(message),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      style = MaterialTheme.typography.bodySmall,
  )
}

/**
 * One track or effect: a drag handle, its [icon], its [name] edited in place, its [subtitle] and a
 * remove button. Tapping the name edits it; each keystroke calls [onRename]. A blank name is shown
 * as "Name required" in the error colour, since the draft cannot be saved with it.
 *
 * The handle drags the row within its [ReorderableColumn], and offers Move up/down to accessibility
 * services: they call [onMove] with the row's new [index], up to [lastIndex].
 */
@Composable
private fun ReorderableListItemScope.SoundRow(
    icon: ImageVector,
    name: String,
    subtitle: String,
    enabled: Boolean,
    onRename: (String) -> Unit,
    onRemove: () -> Unit,
    index: Int,
    lastIndex: Int,
    onMove: (Int) -> Unit,
    dragTag: String,
    nameTag: String,
    removeTag: String,
) {
  val colors = MaterialTheme.colorScheme
  val moveUp = stringResource(R.string.soundboard_edit_move_up)
  val moveDown = stringResource(R.string.soundboard_edit_move_down)
  Row(
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
        Icons.Filled.DragIndicator,
        contentDescription =
            if (name.isBlank()) stringResource(R.string.soundboard_edit_reorder_unnamed_cd)
            else stringResource(R.string.soundboard_edit_reorder_cd, name),
        tint = colors.onSurfaceVariant,
        modifier =
            Modifier.draggableHandle(enabled = enabled)
                .moveActions(index, lastIndex, enabled, moveUp, moveDown, onMove)
                .testTag(dragTag)
                .minimumInteractiveComponentSize(),
    )
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = colors.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
      Icon(
          icon,
          contentDescription = null,
          tint = colors.primary,
          modifier = Modifier.padding(8.dp),
      )
    }
    Column(Modifier.weight(1f)) {
      BasicTextField(
          value = name,
          onValueChange = onRename,
          enabled = enabled,
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
          singleLine = true,
          textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
          cursorBrush = SolidColor(colors.primary),
          modifier = Modifier.fillMaxWidth().testTag(nameTag),
          decorationBox = { field ->
            Box {
              if (name.isBlank()) {
                Text(
                    stringResource(R.string.soundboard_edit_name_required),
                    color = colors.error,
                    style = MaterialTheme.typography.bodyLarge,
                )
              }
              field()
            }
          },
      )
      Text(subtitle, color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
    }
    RemoveButton(
        contentDescription =
            if (name.isBlank()) stringResource(R.string.soundboard_edit_remove_unnamed_cd)
            else stringResource(R.string.soundboard_edit_remove_cd, name),
        enabled = enabled,
        onClick = onRemove,
        tag = removeTag,
    )
  }
}

/** The small outlined remove button of a sound or playlist, its icon in the error colour. */
@Composable
private fun RemoveButton(
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    tag: String,
) {
  val colors = MaterialTheme.colorScheme
  OutlinedIconButton(
      onClick = onClick,
      enabled = enabled,
      modifier = Modifier.size(32.dp).testTag(tag),
      border = BorderStroke(1.dp, colors.outlineVariant),
  ) {
    Icon(
        Icons.Filled.Remove,
        contentDescription = contentDescription,
        tint = colors.error,
        modifier = Modifier.size(16.dp),
    )
  }
}

/**
 * Accessibility actions that move an item one step, the non-drag way to reorder it: [previousLabel]
 * calls [onMove] with `index - 1`, [nextLabel] with `index + 1`. Each is left out at its end of the
 * list, and both while not [enabled].
 */
private fun Modifier.moveActions(
    index: Int,
    lastIndex: Int,
    enabled: Boolean,
    previousLabel: String,
    nextLabel: String,
    onMove: (Int) -> Unit,
): Modifier = semantics {
  customActions = buildList {
    if (enabled && index > 0) {
      add(
          CustomAccessibilityAction(previousLabel) {
            onMove(index - 1)
            true
          }
      )
    }
    if (enabled && index < lastIndex) {
      add(
          CustomAccessibilityAction(nextLabel) {
            onMove(index + 1)
            true
          }
      )
    }
  }
}

/**
 * Add track or Add sound: opens the file picker. Shows a spinner while its own import runs
 * ([isImporting]), and is disabled while any import or save runs.
 */
@Composable
private fun AddButton(
    text: String,
    enabled: Boolean,
    isImporting: Boolean,
    onClick: () -> Unit,
    tag: String,
    progressTag: String,
) {
  OutlinedButton(
      onClick = onClick,
      enabled = enabled,
      modifier = Modifier.fillMaxWidth().testTag(tag),
      shape = RoundedCornerShape(10.dp),
  ) {
    if (isImporting) {
      CircularProgressIndicator(
          modifier = Modifier.size(16.dp).testTag(progressTag),
          color = LocalContentColor.current,
          strokeWidth = 2.dp,
      )
    } else {
      Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
    }
    Text(text, Modifier.padding(start = 8.dp))
  }
}

// ============ Discard dialog ============

/**
 * Asks the Game Master to confirm leaving without saving. [onConfirm] discards the draft;
 * [onDismiss] keeps editing.
 */
@Composable
private fun DiscardDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
  AlertDialog(
      onDismissRequest = onDismiss,
      modifier = Modifier.testTag(C.Tag.soundboard_edit_discard_dialog),
      title = { Text(stringResource(R.string.soundboard_edit_discard_title)) },
      text = { Text(stringResource(R.string.soundboard_edit_discard_body)) },
      confirmButton = {
        TextButton(
            onClick = onConfirm,
            modifier = Modifier.testTag(C.Tag.soundboard_edit_discard_confirm),
        ) {
          Text(stringResource(R.string.soundboard_edit_discard_confirm))
        }
      },
      dismissButton = {
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.testTag(C.Tag.soundboard_edit_discard_cancel),
        ) {
          Text(stringResource(R.string.soundboard_edit_discard_cancel))
        }
      },
  )
}
