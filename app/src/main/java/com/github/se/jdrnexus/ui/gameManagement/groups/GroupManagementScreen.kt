// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.groups

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.AppTopBar
import com.github.se.jdrnexus.ui.components.DialogFrame
import com.github.se.jdrnexus.ui.components.NeedsConnectionHint
import com.github.se.jdrnexus.ui.components.ScreenBottomBar
import com.github.se.jdrnexus.ui.gameManagement.campaigns.RoleBadge
import com.github.se.jdrnexus.ui.gameManagement.campaigns.gameManagementColors
import com.github.se.jdrnexus.ui.gameManagement.campaigns.gameManagementFieldColors

/**
 * Shows the members of a campaign group and, for its Game Master, the buttons that remove a player
 * or delete the group, each behind a confirmation dialog, the one that edits the group's
 * description in a dialog, and its cover line, which opens the cover picker ([GroupCoverDialog]); a
 * player gets a button to leave the group instead, also behind a confirmation. All of them need the
 * server: offline they are disabled, and a "Needs a connection" line explains why. While an action
 * runs, a progress indicator shows it, and back and the tabs do nothing: leaving the screen would
 * cancel the request, or hide its failure.
 *
 * @param viewModel Provides the members, runs the removal, the departure and the deletion, holds
 *   and saves the description being edited, chooses or removes the cover, and retries a failed
 *   load.
 * @param onBack Called by the top bar's back button when no action is running.
 * @param onGroupDeleted Called once the group no longer exists or the user has left it, to leave
 *   the screen.
 * @param onTabSelected Called with the label of the bottom bar tab the user selects.
 * @param renderDialogsAsWindow Whether the description and cover dialogs open in their own window;
 *   tests render them inline, because a text field in a dialog window never lets Robolectric go
 *   idle.
 */
@Composable
fun GroupManagementScreen(
    viewModel: GroupManagementInterfaceVM,
    onBack: () -> Unit,
    onGroupDeleted: () -> Unit,
    onTabSelected: (String) -> Unit,
    renderDialogsAsWindow: Boolean = true,
) {
  val state by viewModel.uiState.collectAsState()
  val isOnline by viewModel.isOnline.collectAsState()
  val actionsEnabled = isOnline && !state.isWorking
  // Saveable, so an open dialog survives a rotation.
  var playerToRemove by rememberSaveable { mutableStateOf<String?>(null) }
  var confirmDelete by rememberSaveable { mutableStateOf(false) }
  var confirmLeave by rememberSaveable { mutableStateOf(false) }
  val isGone = state.isGroupDeleted || state.hasLeft
  LaunchedEffect(isGone) { if (isGone) onGroupDeleted() }
  // Consumes system back while an action runs; otherwise the navigation handles it.
  BackHandler(enabled = state.isWorking) {}

  Scaffold(
      topBar = {
        val title =
            if (state.canManage) R.string.group_management_title else R.string.group_members_title
        AppTopBar(stringResource(title), onBack = { if (!state.isWorking) onBack() })
      },
      bottomBar = {
        ScreenBottomBar(
            selectedTab = "Campaigns",
            onTabSelected = onTabSelected,
            enabled = !state.isWorking,
        )
      },
  ) { padding ->
    // The header scrolls with the members, so on a short screen (a phone in landscape) every
    // member can still be reached.
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(Modifier.weight(1f)) {
              Text(
                  state.groupName,
                  style = MaterialTheme.typography.titleLarge,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
              )
              // A group always has its Game Master: no members means they are not known yet.
              if (state.members.isNotEmpty()) {
                val count = state.members.size
                Text(pluralStringResource(R.plurals.group_management_member_count, count, count))
              }
            }
            if (state.isWorking) {
              CircularProgressIndicator(
                  Modifier.size(18.dp).testTag(C.Tag.group_management_working),
                  strokeWidth = 2.dp,
              )
            }
            if (state.canManage) {
              DestructiveButton(
                  label = stringResource(R.string.group_management_delete),
                  enabled = actionsEnabled,
                  tag = C.Tag.group_management_delete,
                  onClick = { confirmDelete = true },
              )
            } else if (state.canLeave) {
              DestructiveButton(
                  label = stringResource(R.string.group_management_leave),
                  enabled = actionsEnabled,
                  tag = C.Tag.group_management_leave,
                  onClick = { confirmLeave = true },
              )
            }
          }
          if (state.canManage || state.canLeave) {
            NeedsConnectionHint(isOnline = isOnline, tag = C.Tag.group_management_needs_connection)
          }
          if (state.canManage) {
            OutlinedButton(
                onClick = viewModel::openDescriptionEditor,
                enabled = actionsEnabled,
                modifier = Modifier.testTag(C.Tag.group_management_edit_description),
            ) {
              Text(stringResource(R.string.group_management_edit_description))
            }
            GroupCoverRow(
                groupId = state.groupId,
                cover = state.currentCover,
                enabled = actionsEnabled,
                onChoose = viewModel::openCoverPicker,
            )
          }
          // A failed save is shown in the edit dialog, which stays open. Offline, the hint above
          // already says the connection is missing.
          state.error
              ?.takeIf { it != GroupManagementError.EDIT_FAILED }
              ?.takeUnless { it == GroupManagementError.NEEDS_CONNECTION && !isOnline }
              ?.let { error ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(
                      stringResource(error.messageId()),
                      // A change that finishes once back online is news, not a failure.
                      color =
                          if (error == GroupManagementError.FINISHES_ONLINE) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                          } else {
                            MaterialTheme.colorScheme.error
                          },
                      modifier = Modifier.weight(1f).testTag(C.Tag.group_management_error),
                  )
                  if (error == GroupManagementError.LOAD_FAILED) {
                    TextButton(
                        onClick = viewModel::retry,
                        modifier = Modifier.testTag(C.Tag.group_management_retry),
                    ) {
                      Text(stringResource(R.string.group_management_retry))
                    }
                  }
                }
              }
        }
      }
      if (state.isLoading) {
        item { CircularProgressIndicator(Modifier.testTag(C.Tag.group_management_loading)) }
      } else {
        items(state.members, key = { it.uid }) { member ->
          MemberCard(
              member = member,
              canRemove = state.canManage && !member.isGameMaster,
              enabled = actionsEnabled,
              onRemove = { playerToRemove = member.uid },
          )
        }
      }
    }
  }

  playerToRemove?.let { uid ->
    // A player who left meanwhile is no longer in the list: they get the neutral label.
    val label = displayName(uid, state.members.firstOrNull { it.uid == uid }?.name)
    ConfirmDialog(
        title = stringResource(R.string.group_management_remove_title),
        message = stringResource(R.string.group_management_remove_message, label),
        confirmLabel = stringResource(R.string.group_management_remove),
        confirmEnabled = isOnline,
        onConfirm = { viewModel.removeMember(uid) },
        onDismiss = { playerToRemove = null },
    )
  }
  state.descriptionDraft
      ?.takeIf { state.canManage }
      ?.let { draft ->
        DescriptionDialog(
            draft = draft,
            isSaving = state.isWorking,
            saveFailed = state.error == GroupManagementError.EDIT_FAILED,
            isOnline = isOnline,
            renderAsWindow = renderDialogsAsWindow,
            onChange = viewModel::onDescriptionChange,
            onSave = viewModel::saveDescription,
            onDismiss = viewModel::closeDescriptionEditor,
        )
      }
  if (state.isCoverPickerOpen && state.canManage) {
    GroupCoverDialog(
        images = state.coverImages,
        current = state.currentCover,
        isOnline = isOnline,
        renderAsWindow = renderDialogsAsWindow,
        onChoose = viewModel::chooseCover,
        onRemove = viewModel::removeCover,
        onDismiss = viewModel::closeCoverPicker,
    )
  }
  if (confirmDelete) {
    ConfirmDialog(
        title = stringResource(R.string.group_management_delete_title, state.groupName),
        message = stringResource(R.string.group_management_delete_message),
        confirmLabel = stringResource(R.string.group_management_delete),
        confirmEnabled = isOnline,
        onConfirm = viewModel::deleteGroup,
        onDismiss = { confirmDelete = false },
    )
  }
  if (confirmLeave) {
    ConfirmDialog(
        title = stringResource(R.string.group_management_leave_title, state.groupName),
        message = stringResource(R.string.group_management_leave_message),
        confirmLabel = stringResource(R.string.group_management_leave),
        confirmEnabled = isOnline,
        onConfirm = viewModel::leaveGroup,
        onDismiss = { confirmLeave = false },
    )
  }
}

/** An outlined button in the error color, for an action that removes something; tagged [tag]. */
@Composable
private fun DestructiveButton(label: String, enabled: Boolean, tag: String, onClick: () -> Unit) {
  OutlinedButton(
      onClick = onClick,
      enabled = enabled,
      colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
      modifier = Modifier.testTag(tag),
  ) {
    Text(label)
  }
}

/** Number of characters of the user id shown in the label of a member without a username. */
private const val FALLBACK_ID_LENGTH = 4

/** Diameter of a member's avatar. */
private val AVATAR_SIZE = 40.dp

/** The member's [name], or "Member" and the start of their user id [uid] when it is not known. */
@Composable
private fun displayName(uid: String, name: String?): String =
    name ?: stringResource(R.string.group_member_fallback, uid.take(FALLBACK_ID_LENGTH))

/**
 * One member of the group, drawn like the group cards of the Campaigns screen: rounded card with an
 * outline, the member's avatar, and a role badge. [onRemove] is offered only when [canRemove].
 */
@Composable
private fun MemberCard(
    member: GroupMember,
    canRemove: Boolean,
    enabled: Boolean,
    onRemove: () -> Unit,
) {
  val colors = gameManagementColors()
  val shape = RoundedCornerShape(18.dp)
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .clip(shape)
              .background(colors.card)
              .border(1.dp, colors.outline, shape)
              .padding(horizontal = 12.dp, vertical = 10.dp)
              .testTag(C.Tag.groupManagementMember(member.uid)),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    MemberAvatar(member, Modifier.padding(end = 12.dp))
    Column(Modifier.weight(1f)) {
      Text(
          displayName(member.uid, member.name),
          color = colors.text,
          style = MaterialTheme.typography.titleMedium,
          // A sign-up name with no profile can be very long: one line keeps the card readable.
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
      )
      RoleBadge(member.isGameMaster, colors, Modifier.padding(top = 4.dp))
    }
    if (canRemove) {
      TextButton(
          onClick = onRemove,
          enabled = enabled,
          modifier = Modifier.testTag(C.Tag.groupManagementRemove(member.uid)),
      ) {
        Text(stringResource(R.string.group_management_remove))
      }
    }
  }
}

/**
 * The round avatar of [member], drawn like the profile button of the top bars. The default person
 * icon is always drawn; the profile picture, when the member has one, covers it once loaded, so the
 * icon stays while the picture loads and when it fails.
 */
@Composable
private fun MemberAvatar(member: GroupMember, modifier: Modifier = Modifier) {
  val colors = MaterialTheme.colorScheme
  Box(
      modifier =
          modifier
              .size(AVATAR_SIZE)
              .clip(CircleShape)
              .background(colors.surfaceContainerLowest)
              .border(1.dp, colors.outline, CircleShape)
              .testTag(C.Tag.groupManagementAvatar(member.uid)),
      contentAlignment = Alignment.Center,
  ) {
    // Decorative: the member's name is written next to it.
    Icon(Icons.Filled.Person, contentDescription = null, tint = colors.onSurfaceVariant)
    if (member.pictureUrl.isNotBlank()) {
      AsyncImage(
          model = member.pictureUrl,
          contentDescription = null,
          modifier = Modifier.fillMaxSize().testTag(C.Tag.groupManagementPicture(member.uid)),
          contentScale = ContentScale.Crop,
      )
    }
  }
}

/**
 * A dialog asking to confirm a destructive action; both buttons close it. The confirm button is
 * disabled while not [confirmEnabled], e.g. when the connection drops with the dialog open.
 */
@Composable
private fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    confirmEnabled: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
  AlertDialog(
      onDismissRequest = onDismiss,
      title = { Text(title) },
      text = { Text(message) },
      confirmButton = {
        TextButton(
            onClick = {
              onDismiss()
              onConfirm()
            },
            enabled = confirmEnabled,
            modifier = Modifier.testTag(C.Tag.group_management_confirm),
            colors =
                ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) {
          Text(confirmLabel)
        }
      },
      dismissButton = {
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.testTag(C.Tag.group_management_cancel),
        ) {
          Text(stringResource(R.string.group_management_cancel))
        }
      },
  )
}

/**
 * Lets the Game Master edit the group's description [draft], up to
 * [CampaignGroup.MAX_DESCRIPTION_LENGTH] characters. While [isSaving], nothing can be changed or
 * closed; [saveFailed] shows the failure under the field, with the text kept for a new try. Saving
 * needs the server: while not [isOnline], Save is disabled and a "Needs a connection" line says
 * why, also when the connection drops with the dialog open.
 *
 * @param renderAsWindow whether the dialog opens in its own window; tests render it inline.
 */
@Composable
private fun DescriptionDialog(
    draft: String,
    isSaving: Boolean,
    saveFailed: Boolean,
    isOnline: Boolean,
    renderAsWindow: Boolean,
    onChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
  val colors = gameManagementColors()
  DialogFrame(
      title = stringResource(R.string.group_management_edit_description),
      tag = C.Tag.group_management_description_dialog,
      closeTag = C.Tag.group_management_description_close,
      renderAsWindow = renderAsWindow,
      onDismiss = onDismiss,
      dismissEnabled = !isSaving,
  ) {
    // Scrolls when the window is too short, e.g. in landscape with the keyboard open.
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      OutlinedTextField(
          value = draft,
          onValueChange = onChange,
          enabled = !isSaving,
          label = { Text(stringResource(R.string.group_description_label)) },
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
          minLines = 3,
          maxLines = 6,
          isError = saveFailed,
          supportingText = {
            Text(
                stringResource(
                    R.string.group_description_counter,
                    draft.length,
                    CampaignGroup.MAX_DESCRIPTION_LENGTH,
                ),
                color = colors.secondaryText,
            )
          },
          colors = gameManagementFieldColors(colors),
          modifier = Modifier.fillMaxWidth().testTag(C.Tag.group_management_description_field),
      )
      if (saveFailed) {
        Text(
            stringResource(GroupManagementError.EDIT_FAILED.messageId()),
            color = MaterialTheme.colorScheme.error,
        )
      }
      NeedsConnectionHint(
          isOnline = isOnline,
          tag = C.Tag.group_management_description_needs_connection,
      )
      Row(modifier = Modifier.align(Alignment.End)) {
        TextButton(
            onClick = onDismiss,
            enabled = !isSaving,
            modifier = Modifier.testTag(C.Tag.group_management_description_cancel),
        ) {
          Text(stringResource(R.string.group_management_cancel))
        }
        TextButton(
            onClick = onSave,
            enabled = isOnline && !isSaving,
            modifier = Modifier.testTag(C.Tag.group_management_description_save),
        ) {
          Text(stringResource(R.string.group_management_save))
        }
      }
    }
  }
}

private fun GroupManagementError.messageId(): Int =
    when (this) {
      GroupManagementError.LOAD_FAILED -> R.string.group_management_load_failed
      GroupManagementError.REMOVE_FAILED -> R.string.group_management_remove_failed
      GroupManagementError.DELETE_FAILED -> R.string.group_management_delete_failed
      GroupManagementError.LEAVE_FAILED -> R.string.group_management_leave_failed
      GroupManagementError.TOO_MANY_DOCUMENTS -> R.string.group_management_too_many_documents
      GroupManagementError.EDIT_FAILED -> R.string.group_management_edit_failed
      GroupManagementError.COVER_FAILED -> R.string.group_cover_failed
      GroupManagementError.NEEDS_CONNECTION -> R.string.connection_lost
      GroupManagementError.FINISHES_ONLINE -> R.string.group_management_finishes_online
    }
