// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.personalSpace

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.isContainer
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.AppTopBar
import com.github.se.jdrnexus.ui.components.ScreenBottomBar
import com.github.se.jdrnexus.ui.groupWorkspace.EditItemDialog
import com.github.se.jdrnexus.ui.groupWorkspace.FolderCard
import com.github.se.jdrnexus.ui.image.ImageUploadErrorEffect
import com.github.se.jdrnexus.ui.image.ImageUploadProgress
import com.github.se.jdrnexus.ui.image.LeaveWhileUploadingDialog
import com.github.se.jdrnexus.ui.image.rememberImageFilePicker

@Composable
fun PersonalSpaceScreen(
    onBackButton: () -> Unit,
    personalSpaceViewModel: PersonalSpaceViewModel = viewModel(),
    onDocumentClicked: (JDRFile) -> Unit,
    onCreateFile: (JDRFile) -> Unit,
    onTabSelected: (String) -> Unit,
    onSearchClicked: () -> Unit = {},
) {
  val uiState by personalSpaceViewModel.uiState.collectAsState()
  val personalSpaceItems = uiState.items

  val themeColors = MaterialTheme.colorScheme
  val cardColor = themeColors.surface
  val iconBackground = themeColors.surfaceContainerLowest
  val primaryText = themeColors.onSurface
  val secondaryText = themeColors.onSurfaceVariant
  val borderColor = themeColors.outline
  val accentColor = themeColors.primary

  // Leaving for an earlier screen (back at the root, or the Home tab) pops this screen: that clears
  // its ViewModel and so cancels a running image upload: those exits ask first. pendingExit is the
  // exit waiting for that answer, BACK_EXIT or HOME_TAB; saveable so the dialog survives rotation.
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

  val pickImage = rememberImageFilePicker(personalSpaceViewModel::uploadImage)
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
            title = uiState.folderPath.lastOrNull() ?: "Personal Space",
            onBack = handleBack,
            trailingContent = {
              IconButton(
                  onClick = onSearchClicked,
                  modifier = Modifier.testTag(C.Tag.search_open),
              ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = stringResource(R.string.search_open),
                )
              }
            },
        )
      },
      bottomBar = {
        ScreenBottomBar(
            selectedTab = "Files",
            onTabSelected = { tab ->
              if (tab == HOME_TAB) requestExit(tab) else onTabSelected(tab)
            },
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
                  contentDescription = "Add item",
                  tint = themeColors.onPrimary,
              )
            }
            DropdownMenu(
                expanded = uiState.isAddMenuExpanded,
                onDismissRequest = personalSpaceViewModel::onAddMenuDismissed,
            ) {
              DropdownMenuItem(
                  text = { Text("New folder") },
                  onClick = personalSpaceViewModel::onNewFolderSelected,
              )
              DropdownMenuItem(
                  text = { Text(stringResource(R.string.personal_space_new_character)) },
                  onClick = {
                    personalSpaceViewModel.onNewFileSelected(DocumentType.CHARACTER, onCreateFile)
                  },
                  enabled = !uiState.isCreatingFile,
                  modifier = Modifier.testTag(C.Tag.personal_space_new_character),
              )
              DropdownMenuItem(
                  text = { Text(stringResource(R.string.personal_space_new_lore)) },
                  onClick = {
                    personalSpaceViewModel.onNewFileSelected(DocumentType.TEXT, onCreateFile)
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
              text = (listOf("My Space") + uiState.folderPath.dropLast(1)).joinToString(" / "),
              color = secondaryText,
              fontSize = 12.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
          )
        }
        Text(
            text = uiState.folderPath.lastOrNull() ?: "My Space",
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
              text = "${personalSpaceItems.size} items",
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
              text = "Sign in to view your files.",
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
            Text(text = loadState.message, color = secondaryText)
            TextButton(
                onClick = { personalSpaceViewModel.fetchItems(uiState.currentFolderId) },
            ) {
              Text("Retry")
            }
          }
        }
        LoadState.Success ->
            if (personalSpaceItems.isEmpty()) {
              Text(
                  text =
                      if (uiState.currentFolderId.isEmpty()) {
                        "Your personal space is empty."
                      } else {
                        "This folder is empty."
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
                  if (item.isContainer()) {
                    // Same folder card as the Group Workspace. Personal Space folders can only be
                    // renamed: there is no delete or visibility here, and group roots have no
                    // actions at all.
                    FolderCard(
                        folder = item,
                        onOpen = open,
                        onEdit =
                            if (item.type == DocumentType.FOLDER) {
                              { personalSpaceViewModel.onRenameSelected(item) }
                            } else {
                              null
                            },
                        actionsEnabled = !uiState.isRenaming,
                    )
                  } else {
                    FolderItem(
                        folder = item,
                        onFolderClicked = open,
                        cardColor = cardColor,
                        iconBackground = iconBackground,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        borderColor = borderColor,
                        accentColor = accentColor,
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
        title = { Text("New folder") },
        text = {
          Column {
            OutlinedTextField(
                value = uiState.newFolderName,
                onValueChange = personalSpaceViewModel::onNewFolderNameChanged,
                label = { Text("Folder name") },
                singleLine = true,
            )
            if (uiState.newFolderError.isNotEmpty()) {
              Text(text = uiState.newFolderError, color = MaterialTheme.colorScheme.error)
            }
          }
        },
        confirmButton = {
          TextButton(
              onClick = personalSpaceViewModel::createFolder,
              enabled = !uiState.isCreatingFolder,
          ) {
            Text("Create")
          }
        },
        dismissButton = {
          TextButton(onClick = personalSpaceViewModel::onNewFolderDialogDismissed) {
            Text("Cancel")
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
  if (uiState.renamingItemId != null) {
    EditItemDialog(
        isFolder = true,
        name = uiState.renameName,
        onNameChange = personalSpaceViewModel::onRenameNameChanged,
        errorMessage = uiState.renameError,
        isInProgress = uiState.isRenaming,
        onSave = personalSpaceViewModel::renameFolder,
        onCancel = personalSpaceViewModel::onRenameDialogDismissed,
    )
  }
}

/**
 * Card of one item in a file list: its type label, name and an optional one-line description.
 *
 * @param description The line under the name, hidden when blank. By default a folder's content, and
 *   nothing for a file: a file's content is its saved JSON (character, lore) or a storage path
 *   (image), never text to show.
 */
@Composable
fun FolderItem(
    folder: JDRFile,
    onFolderClicked: () -> Unit,
    modifier: Modifier = Modifier,
    description: String = if (folder.isContainer()) folder.content else "",
    cardColor: Color = MaterialTheme.colorScheme.surface,
    iconBackground: Color = MaterialTheme.colorScheme.surfaceVariant,
    primaryText: Color = MaterialTheme.colorScheme.onSurface,
    secondaryText: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    accentColor: Color = MaterialTheme.colorScheme.primary,
) {
  Card(
      onClick = onFolderClicked,
      modifier = modifier.fillMaxWidth().height(96.dp),
      shape = RoundedCornerShape(12.dp),
      colors = CardDefaults.cardColors(containerColor = cardColor),
      border = BorderStroke(1.dp, borderColor),
  ) {
    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
          modifier =
              Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(iconBackground),
          contentAlignment = Alignment.Center,
      ) {
        Icon(
            imageVector =
                when (folder.type) {
                  DocumentType.FOLDER,
                  DocumentType.GROUP_ROOT -> Icons.Filled.Folder
                  DocumentType.CHARACTER -> Icons.Filled.Person
                  DocumentType.TEXT -> Icons.AutoMirrored.Filled.MenuBook
                  DocumentType.IMAGE -> Icons.Filled.Image
                },
            contentDescription =
                when (folder.type) {
                  DocumentType.FOLDER,
                  DocumentType.GROUP_ROOT -> "Folder"
                  DocumentType.CHARACTER -> "Character"
                  DocumentType.TEXT -> "Text document"
                  DocumentType.IMAGE -> stringResource(R.string.image_default_name)
                },
            tint = accentColor,
            modifier = Modifier.size(24.dp),
        )
      }
      Column(modifier = Modifier.weight(1f).padding(start = 14.dp, end = 10.dp)) {
        Text(
            text =
                when (folder.type) {
                  DocumentType.FOLDER,
                  DocumentType.GROUP_ROOT -> "FOLDER"
                  DocumentType.CHARACTER -> "CHARACTER SHEET"
                  DocumentType.TEXT -> "TEXT DOCUMENT"
                  DocumentType.IMAGE -> stringResource(R.string.image_type)
                },
            color = secondaryText,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.2.sp,
        )
        Text(
            text = folder.name,
            color = primaryText,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
        if (description.isNotBlank()) {
          Text(
              text = description,
              color = secondaryText,
              fontSize = 12.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(top = 3.dp),
          )
        }
      }

      if (folder.isContainer()) {
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = secondaryText,
            modifier = Modifier.size(16.dp),
        )
      }
    }
  }
}

/** [PersonalSpaceScreen]'s pending exit for back at the root folder (top-bar or system back). */
private const val BACK_EXIT = "back"

/** The bottom-bar tab whose navigation pops [PersonalSpaceScreen] (see `JDRNexusApp`). */
private const val HOME_TAB = "Home"
