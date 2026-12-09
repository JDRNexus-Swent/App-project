// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.personalSpace

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthRepositoryFirebase
import com.github.se.jdrnexus.model.connectivity.ConnectivityRepository
import com.github.se.jdrnexus.model.connectivity.NEEDS_CONNECTION
import com.github.se.jdrnexus.model.connectivity.failWhenOffline
import com.github.se.jdrnexus.model.connectivity.isOnlineIn
import com.github.se.jdrnexus.model.group.GroupRepository
import com.github.se.jdrnexus.model.group.GroupRepositoryProvider
import com.github.se.jdrnexus.model.image.ImageError
import com.github.se.jdrnexus.model.image.ImageRepository
import com.github.se.jdrnexus.model.image.ImageRepositoryProvider
import com.github.se.jdrnexus.model.image.toImageError
import com.github.se.jdrnexus.model.sheet.DEFAULT_CHARACTER_NAME
import com.github.se.jdrnexus.model.sheet.DEFAULT_LORE_NAME
import com.github.se.jdrnexus.model.sheet.codec.JDRFileJsonCodec
import com.github.se.jdrnexus.model.workspace.DEFAULT_FILE_SORT_ORDER
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.FileSortOrder
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.PERSONAL_ROOT_ID
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import com.github.se.jdrnexus.model.workspace.WorkspaceRepositoryProvider
import com.github.se.jdrnexus.model.workspace.isContainer
import com.github.se.jdrnexus.model.workspace.sortedFor
import com.github.se.jdrnexus.model.workspace.toEdit
import com.github.se.jdrnexus.ui.components.ItemErrors
import com.github.se.jdrnexus.ui.components.LoadState
import com.github.se.jdrnexus.ui.image.ImageUploadState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// ============ Some useful data classes ============

/**
 * UI state of the Personal Space screen.
 * - currentFolderId == "" means the user is at the Root.
 * - canNavigateUp is true when there is a previous folder to go back to (Back goes up a folder);
 *   false means Back should leave the screen.
 * - renamingItemId is the folder whose rename dialog is open, or null when it is closed.
 * - isCreatingFile is true while a character or lore sheet is being created; the add menu's sheet
 *   entries are disabled meanwhile.
 * - deleteRequest is the item whose delete dialog is open, or null when it is closed; isDeleting is
 *   true while it is being deleted, and deleteError holds why the last attempt failed.
 * - sortOrder is the order of items; it stays the same across folders.
 * - imageUpload is the image being added by [PersonalSpaceViewModel.uploadImage].
 */
data class PersonalSpaceUiState(
    val items: List<JDRFile> = emptyList(),
    val currentFolderId: String = "",
    val folderPath: List<String> = emptyList(),
    val loadState: LoadState = LoadState.Loading,
    val canNavigateUp: Boolean = false,
    val isAddMenuExpanded: Boolean = false,
    val isNewFolderDialogOpen: Boolean = false,
    val newFolderName: String = "",
    val newFolderError: String = "",
    val isCreatingFolder: Boolean = false,
    val renamingItemId: String? = null,
    val renameName: String = "",
    val renameError: String = "",
    val isRenaming: Boolean = false,
    val isCreatingFile: Boolean = false,
    val deleteRequest: DeleteRequest? = null,
    val isDeleting: Boolean = false,
    val deleteError: String = "",
    val sortOrder: FileSortOrder = DEFAULT_FILE_SORT_ORDER,
    val imageUpload: ImageUploadState = ImageUploadState(),
)

/**
 * An item the user asked to delete, waiting for confirmation.
 *
 * @property groupNames The names of the groups the item is shared with, in the order of its
 *   `sharedGroupsIds`: empty when it is shared with none, null until the device is online and they
 *   have been read.
 */
data class DeleteRequest(val item: JDRFile, val groupNames: List<String>?)

// ============ Definition of the ViewModel ============
/**
 * ViewModel of the Personal Space screen.
 *
 * @param imageRepository Stores added images and deletes items with their pictures; null uses
 *   [ImageRepositoryProvider.repository], resolved at the first upload or delete so that a
 *   ViewModel built without Firebase never touches it.
 */
class PersonalSpaceViewModel(
    private val repository: WorkspaceRepository = WorkspaceRepositoryProvider.repository,
    private val authRepository: AuthRepository = AuthRepositoryFirebase(),
    private val connectivityRepository: ConnectivityRepository,
    private val groupRepository: GroupRepository = GroupRepositoryProvider.repository,
    imageRepository: ImageRepository? = null,
) : ViewModel() {

  private val images: ImageRepository by lazy {
    imageRepository ?: ImageRepositoryProvider.repository
  }

  /**
   * Whether the device is online. Deleting needs the server, so the screen disables the delete
   * dialog's confirmation and shows why while it is not; everything else works offline.
   */
  val isOnline: StateFlow<Boolean> = connectivityRepository.isOnlineIn(viewModelScope)

  // ============ Internal variables/functions ============
  private val _uiState = MutableStateFlow(PersonalSpaceUiState())
  val uiState: StateFlow<PersonalSpaceUiState> = _uiState.asStateFlow()

  /** Folders visited before the current one, used to go back up. "" = Root. */
  private val navigationPath = ArrayDeque<String>()
  private val folderNames = ArrayDeque<String>()

  /**
   * The fetch currently running. It is cancelled when a new fetch starts, so a slow response for a
   * previous folder can never overwrite the contents of the folder the user is now in.
   */
  private var fetchJob: Job? = null

  /** Write actions that must stop when the authenticated user changes. */
  private val actionJobs = mutableSetOf<Job>()

  private fun cancelActions() {
    val jobs = actionJobs.toList()
    actionJobs.clear()
    jobs.forEach(Job::cancel)
  }

  private fun launchAction(action: suspend () -> Unit): Job {
    val job = viewModelScope.launch(start = CoroutineStart.LAZY) { action() }
    actionJobs.add(job)
    job.invokeOnCompletion { actionJobs.remove(job) }
    job.start()
    return job
  }

  /** Waits for the device to be online, then reads what the delete dialog shows. */
  private var deleteDetailsJob: Job? = null

  /** UID of the signed-in user, read from the auth repository. */
  private suspend fun requireUid(): String =
      authRepository.authState.first()?.uid ?: throw IllegalStateException("You must be signed in.")

  // ============ Fetching functions ============

  init {
    viewModelScope.launch {
      authRepository.authState
          .map { it?.uid }
          .distinctUntilChanged()
          .catch { failure ->
            cancelActions()
            fetchJob?.cancel()
            navigationPath.clear()
            folderNames.clear()
            val message = failure.message?.takeIf(String::isNotBlank) ?: "Unable to load items."
            _uiState.value = PersonalSpaceUiState(loadState = LoadState.Error(message))
          }
          .collect { userId ->
            cancelActions()
            fetchJob?.cancel()
            navigationPath.clear()
            folderNames.clear()
            if (userId == null) {
              fetchJob = null
              _uiState.value = PersonalSpaceUiState(loadState = LoadState.SignedOut)
            } else {
              fetchItems(personalParentId = "")
            }
          }
    }
  }

  /**
   * Loads the items whose parent is [personalParentId]. Can also be used as a "retry".
   *
   * canNavigateUp is recomputed here from the back stack. Every change to [navigationPath] is
   * followed by a call to this function, so the flag is always in sync with the stack.
   */
  fun fetchItems(personalParentId: String) {
    fetchJob?.cancel()

    _uiState.update {
      it.copy(
          items = emptyList(),
          currentFolderId = personalParentId,
          loadState = LoadState.Loading,
          canNavigateUp = navigationPath.isNotEmpty(),
          folderPath = folderNames.toList(),
      )
    }

    fetchJob = viewModelScope.launch {
      try {
        val files =
            repository.getPersonalFolderFiles(
                if (personalParentId.isEmpty()) PERSONAL_ROOT_ID else personalParentId,
                requireUid(),
            )
        files.collect { items ->
          _uiState.update {
            it.copy(items = items.sortedFor(it.sortOrder), loadState = LoadState.Success)
          }
        }
      } catch (e: CancellationException) {
        throw e // never swallow cancellation
      } catch (e: Exception) {
        val message = e.message?.takeIf(String::isNotBlank) ?: "Unable to load items."
        _uiState.update { it.copy(loadState = LoadState.Error(message)) }
      }
    }
  }

  // ============ Sorting functions ============

  /** Orders the items by [order] right away; the folders opened next follow it too. */
  fun onSortOrderSelected(order: FileSortOrder) {
    _uiState.update { it.copy(sortOrder = order, items = it.items.sortedFor(order)) }
  }

  // ============ Seelction/Navigation functions ============

  /** Folders open in this screen; every other JDR file is opened as a document. */
  fun onItemClicked(item: JDRFile, navigateToDocument: (document: JDRFile) -> Unit) {
    if (item.isContainer()) {
      if (_uiState.value.loadState == LoadState.Loading) return
      navigationPath.addLast(_uiState.value.currentFolderId)
      folderNames.addLast(item.name)
      fetchItems(personalParentId = item.id)
    } else {
      navigateToDocument(item)
    }
  }

  /**
   * Opens [folder] directly, for example from a search result, as if the user had opened each of
   * the folders above it from the Root: Back then goes up through them.
   *
   * @param ancestors the folders from the Root (excluded) down to the one holding [folder].
   */
  fun openFolderAt(folder: JDRFile, ancestors: List<JDRFile>) {
    require(folder.isContainer()) { "Only a folder can be opened." }
    navigationPath.clear()
    folderNames.clear()
    navigationPath.addLast(PERSONAL_ROOT_ID)
    ancestors.forEach {
      navigationPath.addLast(it.id)
      folderNames.addLast(it.name)
    }
    folderNames.addLast(folder.name)
    fetchItems(personalParentId = folder.id)
  }

  /**
   * Goes back to the parent folder. Does nothing when [PersonalSpaceUiState.canNavigateUp] is
   * false.
   */
  fun onNavigateUp() {
    if (navigationPath.isEmpty()) return
    folderNames.removeLast()
    fetchItems(personalParentId = navigationPath.removeLast())
  }

  // ============ Addition handling functions (when "+" is clicked) ============

  /**
   * Handles the screen's "+" action. Call this from its click handler, then show the add menu when
   * [PersonalSpaceUiState.isAddMenuExpanded] becomes true.
   */
  fun onAddClicked() {
    _uiState.update { it.copy(isAddMenuExpanded = true) }
  }

  /** Call when the add menu is dismissed without choosing an action. */
  fun onAddMenuDismissed() {
    _uiState.update { it.copy(isAddMenuExpanded = false) }
  }

  /**
   * Call when the user chooses "New folder" from the add menu. Closes the menu and opens a fresh
   * folder-name dialog, clearing any previous name or error.
   */
  fun onNewFolderSelected() {
    _uiState.update {
      it.copy(
          isAddMenuExpanded = false,
          isNewFolderDialogOpen = true,
          newFolderName = "",
          newFolderError = "",
      )
    }
  }

  /**
   * Call from the folder-name field's text-change callback. The latest name is exposed in
   * [PersonalSpaceUiState.newFolderName]; editing also clears the previous validation or creation
   * error.
   */
  fun onNewFolderNameChanged(name: String) {
    _uiState.update { it.copy(newFolderName = name, newFolderError = "") }
  }

  /**
   * Call when the user dismisses or cancels the new-folder dialog. Closes it and clears the draft
   * name and error so the next time it opens it starts clean.
   */
  fun onNewFolderDialogDismissed() {
    _uiState.update {
      it.copy(isNewFolderDialogOpen = false, newFolderName = "", newFolderError = "")
    }
  }

  // ============ Creation functions ============

  /**
   * Call when the user confirms the new-folder dialog. The ViewModel creates the folder under the
   * currently viewed directory (an empty parent list at the root). A blank name sets
   * [PersonalSpaceUiState.newFolderError] without making a repository call.
   *
   * Creation runs asynchronously: on success the dialog closes and the item-list flow loaded by
   * [fetchItems] supplies the updated contents; on failure the dialog stays open and the error is
   * exposed in [PersonalSpaceUiState.newFolderError].
   */
  fun createFolder() {
    val state = _uiState.value
    if (state.isCreatingFolder) return
    val name = state.newFolderName.trim()
    if (name.isEmpty()) {
      _uiState.update { it.copy(newFolderError = "Folder name cannot be empty.") }
      return
    }
    _uiState.update { it.copy(isCreatingFolder = true) }

    launchAction {
      try {
        val folder =
            JDRFile(
                id = repository.getNewUid(),
                name = name,
                ownerId = requireUid(),
                personalParentId =
                    if (state.currentFolderId.isEmpty()) "" else state.currentFolderId,
                type = DocumentType.FOLDER,
            )
        repository.createFile(folder).getOrThrow()
        currentCoroutineContext().ensureActive()
        _uiState.update {
          it.copy(isNewFolderDialogOpen = false, newFolderName = "", newFolderError = "")
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        currentCoroutineContext().ensureActive()
        val message = e.message?.takeIf(String::isNotBlank) ?: "Unable to create the folder."
        _uiState.update { it.copy(newFolderError = message) }
      } finally {
        _uiState.update { it.copy(isCreatingFolder = false) }
      }
    }
  }

  // ============ Renaming functions ============

  /**
   * Opens the rename dialog for [item], filled with its current name. Only folders can be renamed
   * from the Personal Space; other items are ignored.
   */
  fun onRenameSelected(item: JDRFile) {
    if (item.type != DocumentType.FOLDER) return
    _uiState.update { it.copy(renamingItemId = item.id, renameName = item.name, renameError = "") }
  }

  /** Call from the rename field's text-change callback. */
  fun onRenameNameChanged(name: String) {
    _uiState.update { it.copy(renameName = name) }
  }

  /** Closes the rename dialog and clears its draft, unless a rename is running. */
  fun onRenameDialogDismissed() {
    if (_uiState.value.isRenaming) return
    _uiState.update { it.copy(renamingItemId = null, renameName = "", renameError = "") }
  }

  /**
   * Call when the user confirms the rename dialog. Saves the trimmed name through
   * [WorkspaceRepository.updateFile], with the same rules as the Group Workspace: the name cannot
   * be blank and only the folder's owner may rename it. Only the name changes, so the folder keeps
   * its content, children and place.
   *
   * On success the dialog closes and the item-list flow loaded by [fetchItems] shows the new name;
   * on failure the dialog stays open and the error is exposed in
   * [PersonalSpaceUiState.renameError].
   */
  fun renameFolder() {
    val state = _uiState.value
    val itemId = state.renamingItemId ?: return
    if (state.isRenaming) return
    val name = state.renameName.trim()
    if (name.isEmpty()) {
      _uiState.update { it.copy(renameError = ItemErrors.BLANK_NAME) }
      return
    }
    _uiState.update { it.copy(isRenaming = true, renameError = "") }

    launchAction {
      try {
        val uid = requireUid()
        val existing =
            repository.getFile(itemId).getOrThrow()
                ?: throw IllegalStateException(ItemErrors.ITEM_NOT_FOUND)
        check(existing.type == DocumentType.FOLDER) { NOT_A_FOLDER_ERROR }
        check(existing.ownerId == uid) { ItemErrors.NOT_OWNER }

        repository.updateFile(existing.copy(name = name).toEdit()).getOrThrow()
        currentCoroutineContext().ensureActive()
        _uiState.update { it.copy(renamingItemId = null, renameName = "", renameError = "") }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        currentCoroutineContext().ensureActive()
        val message = e.message?.takeIf(String::isNotBlank) ?: RENAME_ERROR
        _uiState.update { it.copy(renameError = message) }
      } finally {
        _uiState.update { it.copy(isRenaming = false) }
      }
    }
  }

  /**
   * Creates an empty sheet in the current folder, then passes it to the UI to open its editor:
   * [DocumentType.CHARACTER] creates a character sheet, [DocumentType.TEXT] a lore sheet, each with
   * its default name and the codec's empty template.
   *
   * A call while [PersonalSpaceUiState.isCreatingFile] is true is ignored, so a double tap creates
   * one sheet. On failure the error is exposed in [PersonalSpaceUiState.loadState] and nothing
   * opens.
   *
   * @throws IllegalArgumentException if [type] is not a sheet type.
   */
  fun onNewFileSelected(type: DocumentType, navigateToEditFile: (file: JDRFile) -> Unit) {
    require(type == DocumentType.CHARACTER || type == DocumentType.TEXT) { NOT_A_SHEET_ERROR }
    val state = _uiState.value
    if (state.isCreatingFile) return
    _uiState.update { it.copy(isAddMenuExpanded = false, isCreatingFile = true) }
    launchAction {
      val file =
          try {
            JDRFile(
                    id = repository.getNewUid(),
                    name =
                        if (type == DocumentType.TEXT) DEFAULT_LORE_NAME
                        else DEFAULT_CHARACTER_NAME,
                    ownerId = requireUid(),
                    personalParentId = state.currentFolderId,
                    type = type,
                    content =
                        if (type == DocumentType.TEXT) JDRFileJsonCodec.serializeLore(null)
                        else JDRFileJsonCodec.serializeCharacter(null),
                )
                .also { repository.createFile(it).getOrThrow() }
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            val message = e.message?.takeIf(String::isNotBlank) ?: CREATE_FILE_ERROR
            _uiState.update { it.copy(loadState = LoadState.Error(message)) }
            return@launchAction
          } finally {
            _uiState.update { it.copy(isCreatingFile = false) }
          }
      currentCoroutineContext().ensureActive()
      navigateToEditFile(file)
    }
  }

  // ============ Deletion functions ============

  /**
   * Opens the delete dialog for [item]. Deleting needs the server, so nothing is read before the
   * device is online: until then [DeleteRequest.groupNames] stays null and the screen says a
   * connection is needed. Once online, the names of the groups the item is shared with are read
   * from the user's groups (empty when it is shared with none); a group that cannot be found is
   * named [UNKNOWN_GROUP]. Group roots cannot be deleted, and a call while an item is being deleted
   * is ignored.
   */
  fun onDeleteSelected(item: JDRFile) {
    if (item.type == DocumentType.GROUP_ROOT || _uiState.value.isDeleting) return
    deleteDetailsJob?.cancel()
    _uiState.update { it.copy(deleteRequest = DeleteRequest(item, null), deleteError = "") }

    deleteDetailsJob = launchAction {
      connectivityRepository.isOnline.first { it }
      val groupIds = item.sharedGroupsIds
      val names =
          if (groupIds.isEmpty()) {
            emptyList()
          } else {
            try {
              val nameOf =
                  groupRepository.getUserGroups(requireUid()).first().associate { it.id to it.name }
              groupIds.map { nameOf[it]?.takeIf(String::isNotBlank) ?: UNKNOWN_GROUP }
            } catch (e: CancellationException) {
              throw e
            } catch (e: Exception) {
              // The user must still be told that the item is shared, even without the names.
              groupIds.map { UNKNOWN_GROUP }
            }
          }
      currentCoroutineContext().ensureActive()
      _uiState.update { state ->
        val request = state.deleteRequest
        // The dialog may have been closed, or opened for another item, meanwhile.
        if (request?.item?.id == item.id) {
          state.copy(deleteRequest = request.copy(groupNames = names))
        } else {
          state
        }
      }
    }
  }

  /** Closes the delete dialog without deleting anything, unless a delete is running. */
  fun onDeleteDialogDismissed() {
    if (_uiState.value.isDeleting) return
    deleteDetailsJob?.cancel()
    _uiState.update { it.copy(deleteRequest = null, deleteError = "") }
  }

  /**
   * Call when the user confirms the delete dialog. Deletes the item through
   * [ImageRepository.deleteItemAndPictures]: it leaves every group it is shared with, a folder is
   * deleted with its content (the items other members put in it stay in their groups) and the
   * pictures of deleted images leave Storage. Only the item's owner may delete it.
   *
   * Ignored until the group names are known (which needs the device online) and while a delete is
   * running. Offline, or if the connection drops before the delete starts, it fails with
   * [NEEDS_CONNECTION]. On success the dialog closes and the item-list flow loaded by [fetchItems]
   * drops the item; on failure the dialog stays open and the error is exposed in
   * [PersonalSpaceUiState.deleteError].
   */
  fun confirmDelete() {
    val state = _uiState.value
    val request = state.deleteRequest ?: return
    if (state.isDeleting || request.groupNames == null) return
    _uiState.update { it.copy(isDeleting = true, deleteError = "") }

    launchAction {
      try {
        check(request.item.ownerId == requireUid()) { DELETE_NOT_OWNER_ERROR }
        connectivityRepository.isOnline.failWhenOffline {
          images.deleteItemAndPictures(request.item.id).getOrThrow()
        }
        currentCoroutineContext().ensureActive()
        _uiState.update { it.copy(deleteRequest = null, deleteError = "") }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        currentCoroutineContext().ensureActive()
        val message = e.message?.takeIf(String::isNotBlank) ?: DELETE_ERROR
        _uiState.update { it.copy(deleteError = message) }
      } finally {
        _uiState.update { it.copy(isDeleting = false) }
      }
    }
  }

  // ============ Image functions ============

  /**
   * Call when the user picked the picture [image] from "New image". Closes the add menu and adds
   * the picture as an image file named [name] to the current folder, through
   * [ImageRepository.uploadImage]. Does nothing while another upload runs, so a double tap uploads
   * once.
   *
   * [PersonalSpaceUiState.imageUpload] holds the progress while it runs; on failure it holds the
   * [ImageError] until [onImageUploadErrorShown]. On success the item-list flow loaded by
   * [fetchItems] shows the new file. Signing out, or leaving the Personal Space screen for an
   * earlier screen (back at the root or any bottom-bar tab: this clears the ViewModel;
   * `PersonalSpaceScreen` asks first), cancels the upload, and the repository then deletes the
   * partial picture. Opening a file keeps it running.
   */
  fun uploadImage(image: Uri, name: String) {
    if (_uiState.value.imageUpload.isUploading) return
    val parentFolderId = _uiState.value.currentFolderId
    _uiState.update {
      it.copy(isAddMenuExpanded = false, imageUpload = ImageUploadState(progress = 0f))
    }
    launchAction {
      var error: ImageError? = null
      try {
        // A blank owner makes uploadImage fail with NOT_SIGNED_IN.
        val file =
            JDRFile(
                id = repository.getNewUid(),
                name = name,
                ownerId = authRepository.authState.first()?.uid.orEmpty(),
                personalParentId = parentFolderId,
                type = DocumentType.IMAGE,
            )
        error =
            images
                .uploadImage(file, image) { progress ->
                  _uiState.update { it.copy(imageUpload = ImageUploadState(progress = progress)) }
                }
                .exceptionOrNull()
                ?.toImageError()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        error = e.toImageError()
      } finally {
        _uiState.update { it.copy(imageUpload = ImageUploadState(error = error)) }
      }
    }
  }

  /** Call once the screen has shown [PersonalSpaceUiState.imageUpload]'s error. */
  fun onImageUploadErrorShown() {
    _uiState.update { it.copy(imageUpload = it.imageUpload.copy(error = null)) }
  }

  internal companion object {
    const val UNKNOWN_GROUP = "Unknown group"
    const val DELETE_ERROR = "Unable to delete the item."
    const val DELETE_NOT_OWNER_ERROR = "You cannot delete an item that you do not own."
    const val NOT_A_FOLDER_ERROR = "Only folders can be renamed here."
    const val RENAME_ERROR = "Unable to rename the folder."
    const val CREATE_FILE_ERROR = "Unable to create the file."
    const val NOT_A_SHEET_ERROR = "Only character and lore sheets can be created here."
  }
}
