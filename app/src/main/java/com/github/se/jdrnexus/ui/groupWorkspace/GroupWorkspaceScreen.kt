// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.groupWorkspace

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.sheet.characterSheetSummary
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.EditItemDialog
import com.github.se.jdrnexus.ui.components.FolderCard
import com.github.se.jdrnexus.ui.components.JdrNexusLogo
import com.github.se.jdrnexus.ui.components.LoadState
import com.github.se.jdrnexus.ui.components.NeedsConnectionHint
import com.github.se.jdrnexus.ui.components.OfflineBanner
import com.github.se.jdrnexus.ui.components.OperationButtonContent
import com.github.se.jdrnexus.ui.components.ScreenBottomBar
import com.github.se.jdrnexus.ui.components.SortOrderButton
import com.github.se.jdrnexus.ui.components.WorkspaceItemCard
import com.github.se.jdrnexus.ui.components.color
import com.github.se.jdrnexus.ui.components.workspaceFieldColors
import com.github.se.jdrnexus.ui.image.ImageUploadErrorEffect
import com.github.se.jdrnexus.ui.image.ImageUploadProgress
import com.github.se.jdrnexus.ui.image.LeaveWhileUploadingDialog
import com.github.se.jdrnexus.ui.image.rememberImageFilePicker
import kotlin.collections.emptyList
import kotlinx.coroutines.launch

/**
 * Displays a group's workspace and its files and folders.
 *
 * @param gwViewModel ViewModel that provides and updates the workspace state.
 * @param groupId Group identifier; must match the group ID used by the ViewModel.
 * @param groupName Name displayed for the group.
 * @param onBack Called when the user navigates back from the workspace root.
 * @param onTabSelected Called when a shared bottom-navigation tab is selected.
 * @param onItemClicked Called when the user opens an item; the Boolean indicates whether the user
 *   can edit the clicked item.
 * @param personalItems Personal files available to add to the group.
 * @param onFileCreated Called with a character or lore sheet created in this workspace, to open it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupWorkspaceScreen(
    gwViewModel: GroupWorkspaceViewModel,
    groupId: String,
    groupName: String,
    onBack: () -> Unit = {},
    onTabSelected: (String) -> Unit = {},
    onItemClicked: ((JDRFile, Boolean) -> Unit)? = null,
    personalItems: List<JDRFile> = emptyList(),
    onSearchClicked: () -> Unit = {},
    onFileCreated: (JDRFile) -> Unit = {},
) {
  val uiState by gwViewModel.uiState.collectAsState()
  // Every action of the group workspace needs the server: offline they are disabled, and the
  // content already loaded stays visible.
  val isOnline by gwViewModel.isOnline.collectAsState()
  val actionsEnabled = isOnline && !uiState.isOperationInProgress
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }

  var showCreateItemDialog by rememberSaveable { mutableStateOf(false) }
  var showCreateFolderDialog by rememberSaveable { mutableStateOf(false) }
  var showAddFilesDialog by rememberSaveable { mutableStateOf(false) }
  var itemToEditId by rememberSaveable { mutableStateOf<String?>(null) }
  var itemToRemoveId by rememberSaveable { mutableStateOf<String?>(null) }
  var itemToViewId by rememberSaveable { mutableStateOf<String?>(null) }

  var folderName by rememberSaveable { mutableStateOf("") }
  var editedName by rememberSaveable { mutableStateOf("") }
  val isDialogOpen =
      showCreateItemDialog ||
          showCreateFolderDialog ||
          showAddFilesDialog ||
          itemToEditId != null ||
          itemToRemoveId != null ||
          itemToViewId != null

  LaunchedEffect(uiState.errorMessage, isDialogOpen) {
    val message = uiState.errorMessage
    if (message.isNotBlank() && !isDialogOpen) {
      snackbarHostState.showSnackbar(message)
      if (gwViewModel.uiState.value.errorMessage == message) {
        gwViewModel.clearError()
      }
    }
  }
  ImageUploadErrorEffect(
      error = uiState.imageUpload.error,
      snackbarHostState = snackbarHostState,
      enabled = !isDialogOpen,
      onShown = gwViewModel::clearImageUploadError,
  )
  val pickImage = rememberImageFilePicker { image, name -> gwViewModel.uploadImage(image, name) }

  // Close a dialog after a successful operation.
  // An error leaves the dialog open so the user can correct or retry.

  // Back at the root and every bottom-bar tab pop this screen (`NavigationHelper.navigateToTab`
  // opens a fresh entry for each tab), which clears its ViewModel and so cancels a running image
  // upload: those exits ask first. pendingExit is the exit waiting for that answer, BACK_EXIT or a
  // tab; saveable so the dialog survives rotation.
  var pendingExit by rememberSaveable { mutableStateOf<String?>(null) }
  val isUploading = uiState.imageUpload.isUploading
  LaunchedEffect(isUploading) { if (!isUploading) pendingExit = null }
  val leave = { exit: String -> if (exit == BACK_EXIT) onBack() else onTabSelected(exit) }
  val requestExit = { exit: String ->
    if (gwViewModel.uiState.value.imageUpload.isUploading) pendingExit = exit else leave(exit)
  }

  fun navigateBack() {
    if (!gwViewModel.navigateBack()) {
      requestExit(BACK_EXIT)
    }
  }

  // At the root, system back is left to the navigation unless an upload needs the dialog.
  BackHandler(enabled = uiState.folderHistory.isNotEmpty() || isUploading) { navigateBack() }

  Box(Modifier.fillMaxSize().background(color().background)) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
      JdrNexusLogo(Modifier.size(320.dp))
    }

    Scaffold(
        containerColor = Color.Transparent,
        floatingActionButton = {
          if (uiState.loadState == LoadState.Success) {
            WorkspaceFab(
                enabled = isOnline,
                onCreateItem = {
                  gwViewModel.clearError()
                  showCreateItemDialog = true
                },
                onAddFile = {
                  gwViewModel.clearError()
                  showAddFilesDialog = true
                },
            )
          }
        },
        bottomBar = {
          ScreenBottomBar(
              selectedTab = "Campaigns",
              onTabSelected = requestExit,
          )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
      Column(modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 14.dp)) {
        WorkspaceHeader(
            groupName =
                if (uiState.currentFolderId.isEmpty()) groupName else uiState.currentFolderName,
            itemCount = uiState.items.size,
            onBack = { navigateBack() },
            onSearchClicked = onSearchClicked,
            sortButton = {
              SortOrderButton(
                  sortOrder = uiState.sortOrder,
                  onSortOrderSelected = gwViewModel::onSortOrderSelected,
                  tint = color().primary,
              )
            },
            roleLabel =
                if (uiState.loadState == LoadState.Success) {
                  if (uiState.isGameMaster) {
                    stringResource(R.string.workspace_role_game_master)
                  } else {
                    stringResource(R.string.workspace_role_player)
                  }
                } else {
                  null
                },
        )
        OfflineBanner()
        NeedsConnectionHint(
            isOnline = isOnline,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp),
        )

        Spacer(Modifier.height(16.dp))

        WorkspaceContent(
            uiState = uiState,
            groupId = groupId,
            onItemClick = { file ->
              if (file.type == DocumentType.FOLDER) {
                gwViewModel.openFolder(file.id)
              } else {
                val canEdit = file.ownerId == uiState.currentUserId

                if (onItemClicked != null) {
                  onItemClicked(file, canEdit)
                } else {
                  itemToViewId = file.id
                }
              }
            },
            onEdit = {
              gwViewModel.clearError()
              itemToEditId = it.id
              // A character is renamed from the name its card shows: the sheet's.
              editedName =
                  if (it.type == DocumentType.CHARACTER) {
                    characterSheetSummary(it.content).name ?: it.name
                  } else {
                    it.name
                  }
            },
            onRemove = {
              gwViewModel.clearError()
              itemToRemoveId = it.id
            },
            currentUserId = uiState.currentUserId,
            viewModel = gwViewModel,
            isOnline = isOnline,
        )
      }
    }
  }

  // Choose the type of item to create
  if (showCreateItemDialog) {
    CreateItemDialog(
        isOnline = isOnline,
        optionsEnabled = actionsEnabled,
        onFolderSelected = {
          showCreateItemDialog = false
          folderName = ""
          showCreateFolderDialog = true
        },
        onCharacterSelected = {
          showCreateItemDialog = false
          gwViewModel.createSheet(DocumentType.CHARACTER, onFileCreated)
        },
        onLoreSelected = {
          showCreateItemDialog = false
          gwViewModel.createSheet(DocumentType.TEXT, onFileCreated)
        },
        onImageSelected = {
          showCreateItemDialog = false
          pickImage()
        },
        onDismiss = { showCreateItemDialog = false },
    )
  }

  // Create folder
  if (showCreateFolderDialog) {
    AlertDialog(
        modifier = Modifier.testTag(C.Tag.workspace_create_folder_dialog),
        containerColor = color().surface,
        onDismissRequest = {
          if (!uiState.isOperationInProgress) {
            showCreateFolderDialog = false
            gwViewModel.clearError()
          }
        },
        title = { Text(stringResource(R.string.workspace_new_folder), color = color().tertiary) },
        text = {
          OutlinedTextField(
              modifier = Modifier.testTag(C.Tag.workspace_create_folder_name_input),
              value = folderName,
              onValueChange = { folderName = it },
              label = { Text(stringResource(R.string.workspace_folder_name)) },
              singleLine = true,
              enabled = !uiState.isOperationInProgress,
              colors = workspaceFieldColors(),
              isError = uiState.errorMessage.isNotBlank(),
              supportingText = {
                if (uiState.errorMessage.isNotBlank()) {
                  Text(
                      text = uiState.errorMessage,
                  )
                } else if (!isOnline) {
                  NeedsConnectionHint(
                      isOnline = false,
                      tag = C.Tag.workspace_dialog_needs_connection,
                  )
                }
              },
          )
        },
        confirmButton = {
          TextButton(
              modifier = Modifier.testTag(C.Tag.workspace_create_folder_confirm),
              enabled = actionsEnabled,
              onClick = {
                gwViewModel.clearError()

                scope.launch {
                  val job = gwViewModel.createFolder(folderName.trim())
                  job?.join()

                  if (gwViewModel.uiState.value.errorMessage.isEmpty()) {
                    showCreateFolderDialog = false
                    folderName = ""
                  }
                }
              },
          ) {
            OperationButtonContent(
                isInProgress = uiState.isOperationInProgress,
                progressTag = C.Tag.workspace_create_folder_progress,
                label = stringResource(R.string.workspace_create),
            )
          }
        },
        dismissButton = {
          TextButton(
              modifier = Modifier.testTag(C.Tag.workspace_create_folder_cancel),
              enabled = !uiState.isOperationInProgress,
              onClick = {
                showCreateFolderDialog = false
                gwViewModel.clearError()
              },
          ) {
            Text(stringResource(R.string.workspace_cancel), color = color().primary)
          }
        },
    )
  }

  // Add existing personnel files
  if (showAddFilesDialog) {

    val availableItems =
        availableItemsToShare(
            personalItems = personalItems,
            groupId = groupId,
            ownerId = uiState.currentUserId,
        )

    AlertDialog(
        modifier = Modifier.testTag(C.Tag.workspace_add_files_dialog),
        onDismissRequest = {
          if (!uiState.isOperationInProgress) {
            showAddFilesDialog = false
            gwViewModel.clearError()
          }
        },
        title = {
          Text(stringResource(R.string.workspace_share_item_title), color = color().tertiary)
        },
        text = {
          Column {
            // Display any error from the ViewModel.
            if (uiState.errorMessage.isNotBlank()) {
              Text(
                  text = uiState.errorMessage,
                  color = MaterialTheme.colorScheme.error,
                  modifier = Modifier.padding(bottom = 8.dp),
              )
            }
            NeedsConnectionHint(
                isOnline = isOnline,
                modifier = Modifier.padding(bottom = 8.dp),
                tag = C.Tag.workspace_dialog_needs_connection,
            )

            if (availableItems.isEmpty()) {
              Text(stringResource(R.string.workspace_no_personal_items))
            } else {
              LazyColumn(
                  modifier =
                      Modifier.size(
                              width = 300.dp,
                              height = 280.dp,
                          )
                          .testTag(C.Tag.workspace_add_files_list)
              ) {
                items(availableItems, key = { it.id }) { item ->
                  Row(
                      modifier =
                          Modifier.fillMaxWidth()
                              .clickable(enabled = actionsEnabled) {
                                gwViewModel.clearError()

                                scope.launch {
                                  val job = gwViewModel.shareItem(item.id)
                                  job?.join()

                                  if (gwViewModel.uiState.value.errorMessage.isEmpty()) {
                                    showAddFilesDialog = false
                                  }
                                }
                              }
                              .padding(vertical = 12.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(12.dp),
                  ) {
                    Icon(
                        imageVector =
                            when (item.type) {
                              DocumentType.FOLDER -> Icons.Default.Folder
                              DocumentType.TEXT -> Icons.Default.Description
                              DocumentType.IMAGE -> Icons.Filled.Image
                              DocumentType.CHARACTER -> Icons.Default.People
                              DocumentType.GROUP_ROOT -> Icons.Default.Folder
                            },
                        contentDescription = null,
                        tint = color().primary,
                    )
                    Text(item.name)
                  }
                }
              }
            }
          }
        },
        containerColor = color().surface,
        confirmButton = {
          TextButton(
              modifier = Modifier.testTag(C.Tag.workspace_add_files_done),
              enabled = !uiState.isOperationInProgress,
              onClick = {
                showAddFilesDialog = false
                gwViewModel.clearError()
              },
          ) {
            Text(stringResource(R.string.workspace_done), color = color().primary)
          }
        },
    )
  }

  // Edit file or folder
  itemToEditId?.let { itemId ->
    uiState.items
        .firstOrNull { it.id == itemId }
        ?.let { file ->
          EditItemDialog(
              isFolder = file.type == DocumentType.FOLDER,
              name = editedName,
              onNameChange = { editedName = it },
              errorMessage = uiState.errorMessage,
              isInProgress = uiState.isOperationInProgress,
              isOnline = isOnline,
              onSave = {
                gwViewModel.clearError()

                scope.launch {
                  val job = gwViewModel.editItem(file.copy(name = editedName.trim()))

                  job?.join()

                  if (gwViewModel.uiState.value.errorMessage.isEmpty()) {
                    itemToEditId = null
                  }
                }
              },
              onCancel = {
                itemToEditId = null
                gwViewModel.clearError()
              },
          )
        }
  }

  // Remove item from this group's workspace
  itemToRemoveId?.let { itemId ->
    uiState.items
        .firstOrNull { it.id == itemId }
        ?.let { file ->
          AlertDialog(
              modifier = Modifier.testTag(C.Tag.workspace_remove_item_dialog),
              containerColor = color().surface,
              onDismissRequest = {
                if (!uiState.isOperationInProgress) {
                  itemToRemoveId = null
                  gwViewModel.clearError()
                }
              },
              title = {
                Text(stringResource(R.string.workspace_remove_title), color = color().tertiary)
              },
              text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  if (uiState.errorMessage.isNotBlank()) {
                    Text(
                        text = uiState.errorMessage,
                        color = MaterialTheme.colorScheme.error,
                    )
                  }
                  Text(
                      stringResource(R.string.workspace_remove_message, file.name),
                      color = color().onSecondary,
                  )
                  NeedsConnectionHint(
                      isOnline = isOnline,
                      tag = C.Tag.workspace_dialog_needs_connection,
                  )
                }
              },
              confirmButton = {
                TextButton(
                    modifier = Modifier.testTag(C.Tag.workspace_remove_item_confirm),
                    enabled = actionsEnabled,
                    onClick = {
                      gwViewModel.clearError()

                      scope.launch {
                        val job = gwViewModel.removeItem(file)
                        job.join()

                        if (gwViewModel.uiState.value.errorMessage.isEmpty()) {
                          itemToRemoveId = null
                        }
                      }
                    },
                ) {
                  OperationButtonContent(
                      isInProgress = uiState.isOperationInProgress,
                      progressTag = C.Tag.workspace_remove_item_progress,
                      label = stringResource(R.string.workspace_remove),
                  )
                }
              },
              dismissButton = {
                TextButton(
                    modifier = Modifier.testTag(C.Tag.workspace_remove_item_cancel),
                    enabled = !uiState.isOperationInProgress,
                    onClick = {
                      itemToRemoveId = null
                      gwViewModel.clearError()
                    },
                ) {
                  Text(stringResource(R.string.workspace_cancel), color = color().primary)
                }
              },
          )
        }
  }

  itemToViewId?.let { itemId ->
    uiState.items
        .firstOrNull { it.id == itemId }
        ?.let {
          AlertDialog(
              onDismissRequest = { itemToViewId = null },
              title = {
                Text(
                    stringResource(R.string.workspace_file_viewing_unavailable),
                    color = color().tertiary,
                )
              },
              text = {
                Text(
                    stringResource(R.string.workspace_file_viewing_unavailable_message),
                    color = color().onSecondary,
                )
              },
              confirmButton = {
                TextButton(onClick = { itemToViewId = null }) {
                  Text(stringResource(R.string.workspace_ok), color = color().primary)
                }
              },
          )
        }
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
}

/**
 * Displays a file or folder in the workspace. A folder is shown with the shared [FolderCard].
 *
 * @param file File or folder to display.
 * @param canEdit Whether the item can be edited.
 * @param canRemove Whether the item can be removed.
 * @param isHidden Whether the item is hidden from the group.
 * @param canChangeVisibility Whether the user can change the item's visibility.
 * @param onOpen Called when the item is opened.
 * @param onEdit Called when the item is edited.
 * @param onRemove Called when the item is removed.
 * @param onToggleVisibility Called when the item's visibility is toggled.
 * @param isOnline Whether the device is online; offline the actions are disabled, as they need the
 *   server, but the item can still be opened.
 */
@Composable
fun WorkspaceCard(
    file: JDRFile,
    canEdit: Boolean,
    canRemove: Boolean,
    isHidden: Boolean,
    canChangeVisibility: Boolean,
    operationInProgress: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    onToggleVisibility: () -> Unit,
    isOnline: Boolean = true,
) {
  val actionsEnabled = isOnline && !operationInProgress

  // Every action is shown only when the user may take it.
  val edit = onEdit.takeIf { canEdit }
  val remove = onRemove.takeIf { canRemove }
  // The visibility action sits in the action row, which is only shown to an editor or remover.
  val toggleVisibility = onToggleVisibility.takeIf { canChangeVisibility && (canEdit || canRemove) }

  if (file.type == DocumentType.FOLDER) {
    FolderCard(
        folder = file,
        onOpen = onOpen,
        onEdit = edit,
        onRemove = remove,
        onToggleVisibility = toggleVisibility,
        isHidden = isHidden,
        actionsEnabled = actionsEnabled,
    )
    return
  }

  // A character's content is its sheet JSON: show what it holds, never the JSON itself.
  val character =
      if (file.type == DocumentType.CHARACTER) {
        remember(file.content) { characterSheetSummary(file.content) }
      } else {
        null
      }
  WorkspaceItemCard(
      file = file,
      icon =
          when (file.type) {
            DocumentType.IMAGE -> Icons.Filled.Image
            DocumentType.TEXT -> Icons.Default.Description
            else -> Icons.Default.People
          },
      typeLabel = stringResource(file.type.labelResource),
      title =
          if (character == null) file.name
          else character.name ?: stringResource(R.string.workspace_new_character),
      // Only a character's HP is shown: a lore's content is JSON and an image's a storage path.
      description =
          character?.hp?.let { stringResource(R.string.workspace_character_hp, it.current, it.max) }
              ?: "",
      emptyDescription = stringResource(R.string.workspace_no_description),
      showOpenArrow = false,
      onOpen = onOpen,
      onEdit = edit,
      onRemove = remove,
      onToggleVisibility = toggleVisibility,
      isHidden = isHidden,
      actionsEnabled = actionsEnabled,
  )
}

/**
 * Displays the workspace breadcrumb header and back navigation.
 *
 * @param groupName Current group or folder name.
 * @param itemCount Number of items in the current folder.
 * @param onBack Called when the back button is pressed.
 * @param roleLabel Role label associated with the current user.
 * @param onSearchClicked Called when the search action is pressed.
 * @param sortButton Shown just before the search action, to change the order of the items.
 */
@Composable
fun WorkspaceHeader(
    groupName: String,
    itemCount: Int,
    onBack: () -> Unit,
    roleLabel: String?,
    onSearchClicked: () -> Unit = {},
    sortButton: @Composable () -> Unit = {},
) {

  Column(modifier = Modifier.fillMaxWidth().testTag(C.Tag.workspace_header)) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
      IconButton(onClick = onBack) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.workspace_back_description),
            tint = color().primary,
        )
      }

      Text(
          stringResource(R.string.workspace_groups),
          color = color().tertiary,
          style = MaterialTheme.typography.bodyMedium,
      )

      Text(
          stringResource(
              R.string.workspace_breadcrumb,
              stringResource(R.string.workspace_breadcrumb_separator),
              groupName,
          ),
          color = color().onSecondary,
          style = MaterialTheme.typography.bodyMedium,
          maxLines = 1,
      )

      Spacer(Modifier.weight(1f))

      sortButton()

      IconButton(
          onClick = onSearchClicked,
          modifier = Modifier.testTag(C.Tag.search_open),
      ) {
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = stringResource(R.string.search_open),
            tint = color().primary,
        )
      }
    }

    Text(
        text = groupName,
        style = MaterialTheme.typography.headlineMedium,
        color = color().onSecondary,
        fontFamily = FontFamily.Serif,
        fontSize = 30.sp,
    )

    Spacer(Modifier.height(8.dp))

    Text(
        text = pluralStringResource(R.plurals.workspace_item_count, itemCount, itemCount),
        style = MaterialTheme.typography.bodyMedium,
        color = color().tertiary,
    )

    Spacer(Modifier.height(10.dp))

    roleLabel?.let { role ->
      Surface(
          shape = RoundedCornerShape(8.dp),
          color = color().surfaceContainerHighest,
      ) {
        Text(
            text = role,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelMedium,
            color = color().primary,
        )
      }
    }

    Spacer(Modifier.height(16.dp))
  }
}

@Composable
private fun WorkspaceContent(
    uiState: GroupWorkspaceUiState,
    groupId: String,
    onItemClick: (JDRFile) -> Unit,
    onEdit: (JDRFile) -> Unit,
    onRemove: (JDRFile) -> Unit,
    currentUserId: String,
    viewModel: GroupWorkspaceViewModel,
    isOnline: Boolean,
) {

  when (uiState.loadState) {
    LoadState.Loading -> {

      Box(
          Modifier.fillMaxSize().testTag(C.Tag.workspace_loading),
          contentAlignment = Alignment.Center,
      ) {
        CircularProgressIndicator()
      }
    }

    LoadState.SignedOut -> {
      Box(
          Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center,
      ) {
        Text("Sign in to view this workspace.")
      }
    }

    is LoadState.Error -> {

      Box(
          Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center,
      ) {
        val message = uiState.errorMessage.ifBlank { (uiState.loadState).message }
        Text(message.ifBlank { stringResource(R.string.workspace_load_error) })
      }
    }

    LoadState.Success -> {
      Column(modifier = Modifier.fillMaxSize()) {
        val imageUploadProgress = uiState.imageUpload.progress
        if (imageUploadProgress != null) {
          ImageUploadProgress(
              progress = imageUploadProgress,
              modifier = Modifier.padding(bottom = 10.dp),
          )
        } else if (uiState.isOperationInProgress) {
          Row(
              modifier =
                  Modifier.fillMaxWidth()
                      .padding(bottom = 10.dp)
                      .testTag(C.Tag.workspace_operation_progress),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
            )
            Text(stringResource(R.string.workspace_operation_in_progress))
          }
        }

        if (uiState.items.isEmpty()) {
          EmptyWorkspace()
        } else {
          LazyColumn(
              modifier = Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.spacedBy(14.dp),
              contentPadding = PaddingValues(bottom = 100.dp),
          ) {
            items(
                uiState.items,
                key = { it.id },
            ) { file ->
              val isHidden = file.placements[groupId]?.isHidden ?: false
              val canChangeVisibility = uiState.isGameMaster || currentUserId == file.ownerId
              val canEdit = file.ownerId == currentUserId
              val canRemove = canEdit || uiState.isGameMaster

              WorkspaceCard(
                  file = file,
                  canEdit = canEdit,
                  canRemove = canRemove,
                  isHidden = isHidden,
                  canChangeVisibility = canChangeVisibility,
                  operationInProgress = uiState.isOperationInProgress,
                  isOnline = isOnline,
                  onOpen = { onItemClick(file) },
                  onEdit = { onEdit(file) },
                  onRemove = { onRemove(file) },
                  onToggleVisibility = {
                    viewModel.setItemHidden(
                        item = file,
                        isHidden = !isHidden,
                    )
                  },
              )
            }
          }
        }
      }
    }
  }
}

/** Displays the empty state for a workspace with no items. */
@Composable
fun EmptyWorkspace() {

  Box(
      modifier = Modifier.fillMaxSize().testTag(C.Tag.workspace_empty),
      contentAlignment = Alignment.Center,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Icon(
          Icons.Default.FolderOpen,
          contentDescription = null,
          modifier = Modifier.size(72.dp),
          tint = color().tertiary,
      )

      Spacer(Modifier.height(12.dp))

      Text(
          stringResource(R.string.workspace_empty_title),
          style = MaterialTheme.typography.titleLarge,
          color = color().tertiary,
      )

      Text(
          stringResource(R.string.workspace_empty_message),
          color = color().tertiary,
      )
    }
  }
}

/**
 * Lets the user choose the type of item to create in the current workspace, and warns that the item
 * is also added to the root of their personal Files.
 *
 * @param isOnline Whether the device is online; offline a "Needs a connection" line explains why
 *   the options are disabled.
 * @param optionsEnabled Whether the options can be chosen: false offline or while a workspace
 *   operation is running.
 * @param onFolderSelected Called when the folder option is selected.
 * @param onCharacterSelected Called when the character option is selected.
 * @param onLoreSelected Called when the lore option is selected.
 * @param onImageSelected Called when the image option is selected.
 * @param onDismiss Called when the dialog is closed without a selection.
 */
@Composable
private fun CreateItemDialog(
    isOnline: Boolean,
    optionsEnabled: Boolean,
    onFolderSelected: () -> Unit,
    onCharacterSelected: () -> Unit,
    onLoreSelected: () -> Unit,
    onImageSelected: () -> Unit,
    onDismiss: () -> Unit,
) {
  AlertDialog(
      modifier = Modifier.testTag(C.Tag.workspace_create_item_dialog),
      containerColor = color().surface,
      onDismissRequest = onDismiss,
      title = {
        Text(stringResource(R.string.workspace_create_item_title), color = color().tertiary)
      },
      text = {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
              stringResource(R.string.workspace_create_item_description),
              color = color().onSecondary,
          )
          PersonalRootHint()
          NeedsConnectionHint(isOnline = isOnline, tag = C.Tag.workspace_dialog_needs_connection)
          CreateItemOption(
              label = stringResource(R.string.workspace_folder_action),
              icon = Icons.Filled.Folder,
              enabled = optionsEnabled,
              onClick = onFolderSelected,
              modifier = Modifier.testTag(C.Tag.workspace_create_item_folder),
          )
          CreateItemOption(
              label = stringResource(R.string.workspace_character_action),
              icon = Icons.Default.People,
              enabled = optionsEnabled,
              onClick = onCharacterSelected,
              modifier = Modifier.testTag(C.Tag.workspace_create_item_character),
          )
          CreateItemOption(
              label = stringResource(R.string.image_action),
              icon = Icons.Filled.Image,
              enabled = optionsEnabled,
              onClick = onImageSelected,
              modifier = Modifier.testTag(C.Tag.workspace_create_item_image),
          )
          CreateItemOption(
              label = stringResource(R.string.workspace_lore_action),
              icon = Icons.Default.Description,
              enabled = optionsEnabled,
              onClick = onLoreSelected,
              modifier = Modifier.testTag(C.Tag.workspace_create_item_text),
          )
        }
      },
      confirmButton = {
        TextButton(
            modifier = Modifier.testTag(C.Tag.workspace_create_item_cancel),
            onClick = onDismiss,
        ) {
          Text(stringResource(R.string.workspace_cancel), color = color().primary)
        }
      },
  )
}

/**
 * Tells the user that an item created in the group workspace is also placed at the root of their
 * personal Files (`GroupWorkspaceViewModel` creates it there), then, on its own line, suggests
 * creating it in a folder of their Files and adding it to the group with Share instead.
 */
@Composable
private fun PersonalRootHint() {
  val colors = color()
  Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.Top,
  ) {
    Icon(
        Icons.Outlined.Info,
        contentDescription = null,
        tint = colors.onSurfaceVariant,
        modifier = Modifier.size(16.dp),
    )
    Column {
      Text(
          stringResource(R.string.workspace_create_item_personal_root_hint),
          color = colors.onSurfaceVariant,
          style = MaterialTheme.typography.labelMedium,
          modifier = Modifier.testTag(C.Tag.workspace_create_item_personal_root_hint),
      )
      Text(
          stringResource(R.string.workspace_create_item_share_tip),
          color = colors.onSurfaceVariant,
          style = MaterialTheme.typography.labelMedium,
          modifier = Modifier.testTag(C.Tag.workspace_create_item_share_tip),
      )
    }
  }
}

@Composable
private fun CreateItemOption(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val contentAlpha = if (enabled) 1f else DISABLED_CONTENT_ALPHA

  Card(
      onClick = onClick,
      enabled = enabled,
      modifier = modifier.fillMaxWidth(),
      shape = RoundedCornerShape(12.dp),
      border = BorderStroke(1.dp, color().outline.copy(alpha = 0.65f)),
      colors =
          CardDefaults.cardColors(
              containerColor = color().background,
              disabledContainerColor = color().background,
          ),
  ) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
          imageVector = icon,
          contentDescription = null,
          tint = color().primary.copy(alpha = contentAlpha),
      )
      Text(
          text = label,
          modifier = Modifier.weight(1f),
          style = MaterialTheme.typography.titleMedium,
          color = color().onSecondary.copy(alpha = contentAlpha),
      )
    }
  }
}

/**
 * Displays actions for creating an item in the workspace or adding a personal file to it.
 *
 * @param onCreateItem Called when the user wants to create a new item.
 * @param onAddFile Called when a file should be added.
 * @param enabled Whether the actions can be used. Both need the server, so the workspace passes
 *   false offline: the button and its menu are hidden until it is true again.
 */
@Composable
fun WorkspaceFab(
    onCreateItem: () -> Unit,
    onAddFile: () -> Unit,
    enabled: Boolean = true,
) {

  var expanded by remember { mutableStateOf(false) }

  Column(horizontalAlignment = Alignment.End) {
    AnimatedVisibility(expanded && enabled) {
      Column {
        ExtendedFloatingActionButton(
            containerColor = color().surface,
            text = { Text(stringResource(R.string.workspace_create), color = color().primary) },
            icon = {
              Icon(
                  Icons.Default.CreateNewFolder,
                  null,
                  tint = color().primary,
              )
            },
            onClick = {
              expanded = false
              onCreateItem()
            },
            modifier = Modifier.width(120.dp).testTag(C.Tag.workspace_create_item),
        )

        Spacer(Modifier.height(8.dp))

        ExtendedFloatingActionButton(
            containerColor = color().surface,
            text = {
              Text(stringResource(R.string.workspace_share_item_action), color = color().primary)
            },
            icon = {
              Icon(
                  Icons.Default.Share,
                  null,
                  tint = color().primary,
              )
            },
            onClick = {
              expanded = false
              onAddFile()
            },
            modifier = Modifier.width(120.dp).testTag(C.Tag.workspace_add_file),
        )

        Spacer(Modifier.height(8.dp))
      }
    }

    // A FloatingActionButton cannot be disabled, so it is hidden while its actions are unavailable.
    if (enabled) {
      FloatingActionButton(
          containerColor = color().primary,
          onClick = { expanded = !expanded },
          shape = RoundedCornerShape(50),
          modifier = Modifier.testTag(C.Tag.workspace_actions_fab),
      ) {
        Icon(
            Icons.Default.Add,
            null,
        )
      }
    }
  }
}

private const val DISABLED_CONTENT_ALPHA = 0.38f

/**
 * Returns personal items that can be shared with the specified group.
 *
 * @param personalItems Personal items to filter.
 * @param groupId Group identifier whose existing shares should be excluded.
 * @param ownerId Required owner identifier.
 */
fun availableItemsToShare(
    personalItems: List<JDRFile>,
    groupId: String,
    ownerId: String,
): List<JDRFile> {
  return personalItems.filter { item ->
    item.ownerId == ownerId &&
        item.type != DocumentType.GROUP_ROOT &&
        groupId !in item.sharedGroupsIds
  }
}

private val DocumentType.labelResource: Int
  get() =
      when (this) {
        DocumentType.FOLDER -> R.string.workspace_folder_type
        DocumentType.TEXT -> R.string.workspace_text_type
        DocumentType.IMAGE -> R.string.image_type
        DocumentType.CHARACTER -> R.string.workspace_character_type
        DocumentType.GROUP_ROOT -> R.string.workspace_group_root_type
      }

/** [GroupWorkspaceScreen]'s pending exit for back at the group root (top-bar or system back). */
private const val BACK_EXIT = "back"
