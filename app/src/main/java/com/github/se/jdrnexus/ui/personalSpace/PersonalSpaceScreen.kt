// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.github.se.jdrnexus.ui.personalSpace

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.isContainer
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.AppTopBar
import com.github.se.jdrnexus.ui.components.ConfirmItemDialog
import com.github.se.jdrnexus.ui.components.ConfirmItemDialogTags
import com.github.se.jdrnexus.ui.components.EditItemDialog
import com.github.se.jdrnexus.ui.components.FileCard
import com.github.se.jdrnexus.ui.components.FileNameSupportingText
import com.github.se.jdrnexus.ui.components.FolderCard
import com.github.se.jdrnexus.ui.components.LoadState
import com.github.se.jdrnexus.ui.components.ScreenBottomBar
import com.github.se.jdrnexus.ui.components.SortAndSearchActions
import com.github.se.jdrnexus.ui.components.text
import com.github.se.jdrnexus.ui.image.ImageUploadErrorEffect
import com.github.se.jdrnexus.ui.image.ImageUploadProgress
import com.github.se.jdrnexus.ui.image.LeaveWhileUploadingDialog
import com.github.se.jdrnexus.ui.image.rememberImageFilePicker

/**
 * Shows the user's personal files and folders.
 *
 * @param renderDialogsAsWindow Whether the image name dialog opens in its own window; tests render
 *   it inline.
 */
@Composable
fun PersonalSpaceScreen(
    onBackButton: () -> Unit,
    personalSpaceViewModel: PersonalSpaceViewModel,
    onDocumentClicked: (JDRFile) -> Unit,
    onCreateFile: (JDRFile) -> Unit,
    onTabSelected: (String) -> Unit,
    onSearchClicked: () -> Unit = {},
    renderDialogsAsWindow: Boolean = true,
) {
  val uiState by personalSpaceViewModel.uiState.collectAsState()
  val isOnline by personalSpaceViewModel.isOnline.collectAsState()
  val personalSpaceItems = uiState.items

  val themeColors = MaterialTheme.colorScheme
  val primaryText = themeColors.onSurface
  val secondaryText = themeColors.onSurfaceVariant
  val borderColor = themeColors.outline
  val accentColor = themeColors.primary

  // Back at the root and every bottom-bar tab pop this screen (`NavigationHelper.navigateToTab`
  // opens a fresh entry even for "Files"), which clears its ViewModel and so cancels a running
  // image
  // upload: those exits ask first. pendingExit is the exit waiting for that answer, BACK_EXIT or a
  // tab; saveable so the dialog survives rotation.
  var pendingExit by rememberSaveable { mutableStateOf<String?>(null) }
  val isUploading = uiState.imageUpload.isUploading
  LaunchedEffect(isUploading) { if (!isUploading) pendingExit = null }
  val leave = { exit: String -> if (exit == BACK_EXIT) onBackButton() else onTabSelected(exit) }
  val requestExit = { exit: String ->
    if (personalSpaceViewModel.uiState.value.imageUpload.isUploading) pendingExit = exit
    else leave(exit)
  }
  val handleBack = {
    if (personalSpaceViewModel.uiState.value.canNavigateUp) {
      personalSpaceViewModel.onNavigateUp()
    } else {
      requestExit(BACK_EXIT)
    }
  }
  BackHandler(onBack = handleBack)

  val pickImage =
      rememberImageFilePicker(renderDialogsAsWindow, onPicked = personalSpaceViewModel::uploadImage)
  val snackbarHostState = remember { SnackbarHostState() }
  ImageUploadErrorEffect(
      error = uiState.imageUpload.error,
      snackbarHostState = snackbarHostState,
      enabled = !uiState.isNewFolderDialogOpen && uiState.renamingItemId == null,
      onShown = personalSpaceViewModel::onImageUploadErrorShown,
  )

  Scaffold(
      containerColor = themeColors.background,
      snackbarHost = { SnackbarHost(snackbarHostState) },
      topBar = {
        AppTopBar(
            title =
                uiState.folderPath.lastOrNull() ?: stringResource(R.string.personal_space_title),
            onBack = handleBack,
            trailingContent = {
              SortAndSearchActions(
                  sortOrder = uiState.sortOrder,
                  onSortOrderSelected = personalSpaceViewModel::onSortOrderSelected,
                  onSearchClicked = onSearchClicked,
              )
            },
        )
      },
      bottomBar = {
        ScreenBottomBar(
            selectedTab = "Files",
            onTabSelected = requestExit,
        )
      },
      floatingActionButton = {
        if (uiState.loadState != LoadState.SignedOut) {
          Box {
            FloatingActionButton(
                onClick = personalSpaceViewModel::onAddClicked,
                shape = RoundedCornerShape(50),
                containerColor = accentColor,
                contentColor = themeColors.onPrimary,
            ) {
              Icon(
                  imageVector = Icons.Filled.Add,
                  contentDescription = stringResource(R.string.personal_space_add_item),
                  tint = themeColors.onPrimary,
              )
            }
            DropdownMenu(
                expanded = uiState.isAddMenuExpanded,
                onDismissRequest = personalSpaceViewModel::onAddMenuDismissed,
            ) {
              val characterName = stringResource(R.string.workspace_new_character)
              val loreName = stringResource(R.string.workspace_new_lore)
              DropdownMenuItem(
                  text = { Text(stringResource(R.string.personal_space_new_folder)) },
                  onClick = personalSpaceViewModel::onNewFolderSelected,
              )
              DropdownMenuItem(
                  text = { Text(stringResource(R.string.personal_space_new_character)) },
                  onClick = {
                    personalSpaceViewModel.onNewFileSelected(
                        DocumentType.CHARACTER,
                        characterName,
                        onCreateFile,
                    )
                  },
                  enabled = !uiState.isCreatingFile,
                  modifier = Modifier.testTag(C.Tag.personal_space_new_character),
              )
              DropdownMenuItem(
                  text = { Text(stringResource(R.string.personal_space_new_lore)) },
                  onClick = {
                    personalSpaceViewModel.onNewFileSelected(
                        DocumentType.TEXT,
                        loreName,
                        onCreateFile,
                    )
                  },
                  enabled = !uiState.isCreatingFile,
                  modifier = Modifier.testTag(C.Tag.personal_space_new_lore),
              )
              DropdownMenuItem(
                  text = { Text(stringResource(R.string.image_new)) },
                  onClick = {
                    personalSpaceViewModel.onAddMenuDismissed()
                    pickImage()
                  },
                  enabled = !uiState.imageUpload.isUploading,
                  modifier = Modifier.testTag(C.Tag.personal_new_image),
              )
            }
          }
        }
      },
  ) { contentPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(contentPadding)) {
      Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        Spacer(modifier = Modifier.height(8.dp))
        if (uiState.folderPath.isNotEmpty()) {
          Text(
              text =
                  (listOf(stringResource(R.string.personal_space_root_name)) +
                          uiState.folderPath.dropLast(1))
                      .joinToString(" / "),
              color = secondaryText,
              fontSize = 12.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
          )
        }
        Text(
            text =
                uiState.folderPath.lastOrNull()
                    ?: stringResource(R.string.personal_space_root_name),
            color = primaryText,
            fontFamily = FontFamily.Serif,
            fontSize = 30.sp,
            letterSpacing = 1.5.sp,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
              text =
                  pluralStringResource(
                      R.plurals.personal_space_item_count,
                      personalSpaceItems.size,
                      personalSpaceItems.size,
                  ),
              color = secondaryText,
              fontSize = 12.sp,
              modifier = Modifier.weight(1f),
          )
          Box(
              modifier = Modifier.width(20.dp).height(1.dp).background(borderColor),
          )
          Text(
              text = "◆",
              color = accentColor,
              fontSize = 8.sp,
              modifier = Modifier.padding(start = 8.dp),
          )
        }
        uiState.imageUpload.progress?.let {
          ImageUploadProgress(progress = it, modifier = Modifier.padding(bottom = 12.dp))
        }
      }

      when (val loadState = uiState.loadState) {
        LoadState.Loading -> {
          Box(
              modifier = Modifier.fillMaxWidth().weight(1f),
              contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator(color = accentColor)
          }
        }
        LoadState.SignedOut -> {
          Text(
              text = stringResource(R.string.personal_space_signed_out),
              color = secondaryText,
              modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
          )
        }
        is LoadState.Error -> {
          Column(
              modifier = Modifier.fillMaxWidth().weight(1f).padding(24.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
          ) {
            Text(text = loadState.error.text(), color = secondaryText)
            TextButton(
                onClick = { personalSpaceViewModel.fetchItems(uiState.currentFolderId) },
            ) {
              Text(stringResource(R.string.common_retry))
            }
          }
        }
        LoadState.Success ->
            if (personalSpaceItems.isEmpty()) {
              Text(
                  text =
                      if (uiState.currentFolderId.isEmpty()) {
                        stringResource(R.string.personal_space_empty_root)
                      } else {
                        stringResource(R.string.personal_space_empty_folder)
                      },
                  color = secondaryText,
                  modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
              )
            } else {
              LazyColumn(
                  modifier = Modifier.fillMaxWidth().weight(1f),
                  contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 20.dp),
                  verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                items(personalSpaceItems, key = { it.id }) { item ->
                  val open = { personalSpaceViewModel.onItemClicked(item, onDocumentClicked) }
                  // The same cards and buttons as the Group Workspace: every folder and file can be
                  // deleted, a folder or an image is renamed and a sheet opens in its editor. Group
                  // roots have no actions.
                  val delete =
                      if (item.type != DocumentType.GROUP_ROOT) {
                        { personalSpaceViewModel.onDeleteSelected(item) }
                      } else {
                        null
                      }
                  val actionsEnabled = !uiState.isRenaming && !uiState.isDeleting
                  if (item.isContainer()) {
                    FolderCard(
                        folder = item,
                        onOpen = open,
                        onEdit =
                            if (item.type == DocumentType.FOLDER) {
                              { personalSpaceViewModel.onRenameSelected(item) }
                            } else {
                              null
                            },
                        onRemove = delete,
                        actionsEnabled = actionsEnabled,
                        removeDescription = R.string.personal_space_delete_description,
                    )
                  } else {
                    FileCard(
                        file = item,
                        onOpen = open,
                        onEdit =
                            if (item.type == DocumentType.IMAGE) {
                              { personalSpaceViewModel.onRenameSelected(item) }
                            } else {
                              open
                            },
                        onRemove = delete,
                        removeDescription = R.string.personal_space_delete_description,
                        onToggleVisibility = null,
                        isHidden = false,
                        actionsEnabled = actionsEnabled,
                    )
                  }
                }
              }
            }
      }
    }
  }

  if (uiState.isNewFolderDialogOpen) {
    AlertDialog(
        onDismissRequest = personalSpaceViewModel::onNewFolderDialogDismissed,
        title = { Text(stringResource(R.string.personal_space_new_folder)) },
        text = {
          Column {
            OutlinedTextField(
                value = uiState.newFolderName,
                onValueChange = personalSpaceViewModel::onNewFolderNameChanged,
                label = { Text(stringResource(R.string.personal_space_folder_name)) },
                keyboardOptions =
                    KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                singleLine = true,
                supportingText = { FileNameSupportingText(uiState.newFolderName) },
            )
            if (uiState.newFolderError != null) {
              Text(
                  text = uiState.newFolderError?.text().orEmpty(),
                  color = MaterialTheme.colorScheme.error,
              )
            }
          }
        },
        confirmButton = {
          TextButton(
              onClick = personalSpaceViewModel::createFolder,
              enabled = !uiState.isCreatingFolder,
          ) {
            Text(stringResource(R.string.common_create))
          }
        },
        dismissButton = {
          TextButton(onClick = personalSpaceViewModel::onNewFolderDialogDismissed) {
            Text(stringResource(R.string.common_cancel))
          }
        },
    )
  }

  pendingExit?.let { exit ->
    LeaveWhileUploadingDialog(
        onLeave = {
          pendingExit = null
          leave(exit)
        },
        onStay = { pendingExit = null },
    )
  }

  // Same rename dialog as the Group Workspace.
  uiState.renamingItemId?.let { itemId ->
    EditItemDialog(
        isFolder = uiState.items.any { it.id == itemId && it.type == DocumentType.FOLDER },
        name = uiState.renameName,
        onNameChange = personalSpaceViewModel::onRenameNameChanged,
        errorMessage = uiState.renameError?.text().orEmpty(),
        isInProgress = uiState.isRenaming,
        onSave = personalSpaceViewModel::renameItem,
        onCancel = personalSpaceViewModel::onRenameDialogDismissed,
    )
  }

  // Same confirmation dialog as removing an item from a Group Workspace. Deleting needs the
  // server: offline, the dialog only says so, and shows what will be deleted once back online.
  uiState.deleteRequest?.let { request ->
    val groupNames = request.groupNames
    val isFolder = request.item.isContainer()
    val message =
        when {
          !isOnline -> stringResource(R.string.personal_space_delete_offline)
          groupNames == null -> stringResource(R.string.personal_space_delete_loading_groups)
          else -> {
            val unknownGroup = stringResource(R.string.personal_space_unknown_group)
            val names = groupNames.joinToString(", ") { it ?: unknownGroup }
            val sharing =
                when {
                  groupNames.isEmpty() && isFolder ->
                      stringResource(R.string.personal_space_delete_folder_not_shared)
                  groupNames.isEmpty() -> stringResource(R.string.personal_space_delete_not_shared)
                  isFolder ->
                      stringResource(
                          R.string.personal_space_delete_folder_shared,
                          names,
                      )
                  else ->
                      stringResource(
                          R.string.personal_space_delete_shared,
                          names,
                      )
                }
            if (isFolder) {
              sharing + " " + stringResource(R.string.personal_space_delete_folder_content)
            } else {
              sharing
            }
          }
        }
    ConfirmItemDialog(
        title = stringResource(R.string.personal_space_delete_title, request.item.name),
        message = message,
        confirmLabel = stringResource(R.string.personal_space_delete),
        errorMessage = uiState.deleteError?.text().orEmpty(),
        isInProgress = uiState.isDeleting,
        confirmEnabled = isOnline && groupNames != null,
        isOnline = isOnline,
        onConfirm = personalSpaceViewModel::confirmDelete,
        onCancel = personalSpaceViewModel::onDeleteDialogDismissed,
        tags =
            ConfirmItemDialogTags(
                dialog = C.Tag.personal_space_delete_dialog,
                message = C.Tag.personal_space_delete_message,
                confirm = C.Tag.personal_space_delete_confirm,
                progress = C.Tag.personal_space_delete_progress,
                cancel = C.Tag.personal_space_delete_cancel,
                needsConnection = C.Tag.personal_space_delete_needs_connection,
            ),
    )
  }
}

/** [PersonalSpaceScreen]'s pending exit for back at the root folder (top-bar or system back). */
private const val BACK_EXIT = "back"
