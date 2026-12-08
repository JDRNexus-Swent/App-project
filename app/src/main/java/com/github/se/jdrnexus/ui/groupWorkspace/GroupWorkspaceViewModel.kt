// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.groupWorkspace

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthRepositoryProvider
import com.github.se.jdrnexus.model.connectivity.ConnectivityRepository
import com.github.se.jdrnexus.model.connectivity.failWhenOffline
import com.github.se.jdrnexus.model.connectivity.isOnlineIn
import com.github.se.jdrnexus.model.group.GroupRepository
import com.github.se.jdrnexus.model.image.ImageError
import com.github.se.jdrnexus.model.image.ImageRepository
import com.github.se.jdrnexus.model.image.ImageRepositoryProvider
import com.github.se.jdrnexus.model.image.toImageError
import com.github.se.jdrnexus.model.sheet.DEFAULT_CHARACTER_NAME
import com.github.se.jdrnexus.model.sheet.DEFAULT_LORE_NAME
import com.github.se.jdrnexus.model.sheet.codec.JDRFileCodecException
import com.github.se.jdrnexus.model.sheet.codec.JDRFileJsonCodec
import com.github.se.jdrnexus.model.sheet.renameCharacterSheet
import com.github.se.jdrnexus.model.workspace.DEFAULT_FILE_SORT_ORDER
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.FileSortOrder
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.PERSONAL_ROOT_ID
import com.github.se.jdrnexus.model.workspace.Placement
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import com.github.se.jdrnexus.model.workspace.WorkspaceRepositoryProvider
import com.github.se.jdrnexus.model.workspace.isContainer
import com.github.se.jdrnexus.model.workspace.sortedFor
import com.github.se.jdrnexus.model.workspace.toEdit
import com.github.se.jdrnexus.ui.components.ItemErrors
import com.github.se.jdrnexus.ui.components.LoadState
import com.github.se.jdrnexus.ui.image.ImageUploadState
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One emission of the displayed folder: its items, whether it is still valid, and its name. */
private data class FolderUpdate(
    val items: List<JDRFile>,
    val folderValid: Boolean,
    val folderName: String,
)

enum class GroupWorkspaceRole {
  GAME_MASTER,
  PLAYER,
}

data class GroupWorkspaceUiState(
    val currentUserId: String = "",
    val items: List<JDRFile> = emptyList(),
    val currentFolderId: String = "",
    val loadState: LoadState = LoadState.Loading,
    val isOperationInProgress: Boolean = false,
    val errorMessage: String = "",
    val isGameMaster: Boolean = false,
    val canEditItems: Boolean = false,
    val currentFolderName: String = "",
    val folderHistory: List<String> = emptyList(),
    val groupId: String = "",
    val groupName: String = "",
    val personalFiles: List<JDRFile> = emptyList(),
    val personalFilesError: String = "",
    /** The image being added by [GroupWorkspaceViewModel.uploadImage]. */
    val imageUpload: ImageUploadState = ImageUploadState(),
    val sortOrder: FileSortOrder = DEFAULT_FILE_SORT_ORDER,
)

/**
 * State and actions of one group's workspace.
 *
 * The group workspace only works online: every operation that writes to it fails with
 * [com.github.se.jdrnexus.model.connectivity.NEEDS_CONNECTION] when [connectivityRepository]
 * reports the device offline, or when the connection drops while it runs. Content already loaded
 * stays visible offline.
 *
 * @param imageRepository Stores added images; null uses [ImageRepositoryProvider.repository],
 *   resolved at the first upload so that a ViewModel built without Firebase never touches it.
 */
class GroupWorkspaceViewModel(
    private val groupId: String,
    private val groupRepository: GroupRepository,
    private val repository: WorkspaceRepository = WorkspaceRepositoryProvider.repository,
    private val authRepository: AuthRepository = AuthRepositoryProvider.repository,
    private val connectivityRepository: ConnectivityRepository,
    imageRepository: ImageRepository? = null,
) : ViewModel() {

  private val images: ImageRepository by lazy {
    imageRepository ?: ImageRepositoryProvider.repository
  }

  private var role: GroupWorkspaceRole? = null
  private val _uiState = MutableStateFlow(GroupWorkspaceUiState())

  val uiState: StateFlow<GroupWorkspaceUiState> = _uiState.asStateFlow()

  /** Whether the device is online; the screen disables the workspace's actions while it is not. */
  val isOnline: StateFlow<Boolean> = connectivityRepository.isOnlineIn(viewModelScope)

  // Keeps track of the coroutine currently loading the workspace.
  private var fetchJob: Job? = null
  private var personalFilesJob: Job? = null
  private var fetchGeneration = 0L

  /**
   * A folder [openFolderAt] was asked to open before the user's role was known, with its ancestors:
   * it is opened once the role is known.
   */
  private var pendingFolderOpen: Pair<String, List<String>>? = null

  /** Whether the signed-in user has been read once, so a later read is a change of user. */
  private var userRead = false

  // Prevents two workspace modifications from running their critical sections simultaneously within
  // this ViewModel.
  private val operationMutex = Mutex()

  // Whether createSheet is creating a sheet; a second call meanwhile creates nothing.
  private var isCreatingSheet = false

  // Counts how many workspace operations have started but have not yet finished.
  private val pendingOperations = AtomicInteger(0)

  /**
   * Retrieves the ID of the currently authenticated user.
   *
   * @throws IllegalStateException if no user is signed in.
   */
  private suspend fun requireUid(): String =
      authRepository.authState.first()?.uid ?: throw IllegalStateException("You must be signed in.")

  /** Ensures that the current user is the Game Master or a player of this group. */
  private fun requireMember() {
    check(role != null) { "You are not a member of this group." }
  }

  /**
   * Retrieves an item by its ID.
   *
   * @throws IllegalStateException if the item does not exist.
   */
  private suspend fun getItem(folderId: String, error: String): JDRFile {
    return repository.getFile(folderId).getOrThrow() ?: throw IllegalStateException(error)
  }

  /** Ensures that the user is allowed to edit the specified item. */
  private fun requireCanEdit(item: JDRFile, uid: String) {
    requireMember()
    check(item.ownerId == uid) { ItemErrors.NOT_OWNER }
  }

  /** ensure that only the owner or the game master can perform a certain operation */
  private fun requireOwnerOrGameMaster(item: JDRFile, uid: String) {
    check(role == GroupWorkspaceRole.GAME_MASTER || item.ownerId == uid) {
      "You are not allowed to perform this operation."
    }
  }

  /**
   * Ensures that the item is shared with the current group and has a placement in that group's
   * workspace.
   */
  private fun requireBelongsToGroup(item: JDRFile) {
    check(groupId in item.sharedGroupsIds && item.placements.containsKey(groupId)) {
      "This item does not belong to the current group."
    }
  }

  private suspend fun hasOwnedDescendant(
      folderId: String,
      uid: String,
      visited: MutableSet<String> = mutableSetOf(),
  ): Boolean {
    if (!visited.add(folderId)) return false

    val children = repository.getGroupFolderFiles(folderId, groupId).first()

    for (child in children) {
      if (groupId !in child.sharedGroupsIds) continue
      if (child.placements[groupId] == null) continue

      if (child.ownerId == uid) return true

      if (child.isContainer() && hasOwnedDescendant(child.id, uid, visited)) {
        return true
      }
    }

    return false
  }

  private suspend fun canSeeItem(
      item: JDRFile,
      uid: String,
  ): Boolean {
    // The GM can see all items in the group workspace.
    when (role) {
      GroupWorkspaceRole.GAME_MASTER -> return true
      GroupWorkspaceRole.PLAYER -> Unit
      null -> return false
    }

    // A player can only see items that have a valid placement in this group.
    if (groupId !in item.sharedGroupsIds) return false

    val placement = item.placements[groupId] ?: return false

    // Players retain access to their own items, even when hidden.
    if (item.ownerId == uid) return true

    // A player can see a folder if it contains one of their own items,
    // even when the folder or one of its ancestors is hidden.
    if (item.isContainer() && hasOwnedDescendant(item.id, uid)) {
      return true
    }

    // Other items are invisible if they or any ancestor folder is hidden.
    if (placement.isHidden) return false

    var parentId = placement.folderId
    val visited = mutableSetOf<String>()

    while (parentId != groupId) {
      // Malformed or cyclic folder paths must not grant access.
      if (parentId.isBlank() || !visited.add(parentId)) return false

      val parent = repository.getFile(parentId).getOrThrow() ?: return false

      if (groupId !in parent.sharedGroupsIds) return false

      val parentPlacement = parent.placements[groupId] ?: return false

      if (!parent.isContainer()) return false
      if (parentPlacement.isHidden) return false

      parentId = parentPlacement.folderId
    }

    return true
  }

  /**
   * Retrieves and validates a folder before allowing the user to access it.
   *
   * The folder must exist, be a regular folder, belong to the current group, and be visible to the
   * user.
   */
  private suspend fun requireAccessibleFolder(folderId: String, uid: String): JDRFile {
    val folder = getItem(folderId, "Folder not found")
    check(folder.isContainer()) { "The requested item is not a folder." }

    requireBelongsToGroup(folder)
    check(canSeeItem(folder, uid)) { "You cannot access this folder." }
    return folder
  }

  /**
   * Ensures that an item belongs to the current group and is located directly inside the folder
   * currently being displayed.
   *
   * Also validates access to the current folder and visibility of the item.
   */
  private suspend fun requireItemInCurrentWorkspace(
      item: JDRFile,
      folderId: String,
  ) {
    requireBelongsToGroup(item)
    val uid = requireUid()
    val effectiveFolderId = folderId.ifEmpty { groupId }
    if (folderId.isNotEmpty()) requireAccessibleFolder(folderId, uid)

    val placement =
        item.placements[groupId] ?: error("This item does not belong to the current group.")

    check(placement.folderId == effectiveFolderId) {
      "This item is not in the current workspace folder."
    }
    check(canSeeItem(item, uid)) { "You cannot access this item." }
  }

  init {
    require(groupId.isNotBlank()) { "Group ID cannot be empty." }

    viewModelScope.launch {
      authRepository.authState
          .map { it?.uid }
          .distinctUntilChanged()
          .collectLatest { uid ->
            fetchJob?.cancel()
            fetchJob = null
            fetchGeneration++
            role = null
            // A folder asked for by a previous user is not opened for the next one. The first
            // user read is the one who asked, so the request is kept for them.
            if (userRead) pendingFolderOpen = null
            userRead = true

            if (uid == null) {
              _uiState.value = GroupWorkspaceUiState(loadState = LoadState.SignedOut)
              return@collectLatest
            }

            _uiState.value = GroupWorkspaceUiState(loadState = LoadState.Loading)
            observeMembership(uid)
          }
    }
  }

  private suspend fun observeMembership(uid: String) {
    try {
      groupRepository.getGroupFlow(groupId).collect { group ->
        val newRole =
            when {
              group?.gameMasterId == uid -> GroupWorkspaceRole.GAME_MASTER

              group?.participantIds?.contains(uid) == true -> GroupWorkspaceRole.PLAYER

              else -> null
            }

        if (newRole == null) {
          role = null
          pendingFolderOpen = null
          fetchJob?.cancel()
          fetchGeneration++

          _uiState.update {
            it.copy(
                items = emptyList(),
                currentFolderId = "",
                currentFolderName = "",
                folderHistory = emptyList(),
                isGameMaster = false,
                canEditItems = false,
                loadState = LoadState.Error("You are no longer a member of this group."),
                groupId = "",
                groupName = "",
            )
          }
          personalFilesJob?.cancel()
          personalFilesJob = null
          return@collect
        }

        val roleChanged = role != newRole
        role = newRole

        _uiState.update {
          it.copy(
              isGameMaster = newRole == GroupWorkspaceRole.GAME_MASTER,
              canEditItems = newRole == GroupWorkspaceRole.GAME_MASTER,
              groupId = groupId,
              groupName = group?.name.orEmpty(),
          )
        }

        if (personalFilesJob == null) {
          personalFilesJob = loadPersonalFiles(uid)
        }

        val pendingFolder = pendingFolderOpen
        pendingFolderOpen = null
        if (pendingFolder != null) {
          openFolderAt(pendingFolder.first, pendingFolder.second)
        } else if (roleChanged || fetchJob == null) {
          loadWorkspace()
        }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      role = null
      fetchJob?.cancel()
      fetchGeneration++
      _uiState.update {
        it.copy(
            currentUserId = "",
            items = emptyList(),
            currentFolderId = "",
            currentFolderName = "",
            folderHistory = emptyList(),
            isGameMaster = false,
            canEditItems = false,
            loadState = LoadState.Error(e.message ?: "Unable to verify group membership."),
        )
      }
    }
  }

  fun refreshPersonalFiles(userId: String) {
    personalFilesJob?.cancel()
    personalFilesJob = loadPersonalFiles(userId)
  }

  private fun loadPersonalFiles(uid: String): Job = viewModelScope.launch {
    try {
      personalFilesFlow(uid).collect { files ->
        _uiState.update {
          it.copy(
              personalFiles = files,
              personalFilesError = "",
              errorMessage = if (it.personalFilesError.isNotBlank()) "" else it.errorMessage,
          )
        }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      val message = e.message?.takeIf(String::isNotBlank) ?: "Unable to load personal files."
      _uiState.update {
        it.copy(
            personalFiles = emptyList(),
            personalFilesError = message,
            errorMessage = message,
        )
      }
    }
  }

  /**
   * Lists every personal item of [uid], folders included, each folder before its content.
   *
   * Keeps the traversal behind one repository-facing helper so it can be replaced by the shared
   * Personal Space traversal when that API is available.
   */
  private fun personalFilesFlow(uid: String) =
      repository.getPersonalFolderFiles(PERSONAL_ROOT_ID, uid).map { roots ->
        val files = mutableListOf<JDRFile>()
        val visited = mutableSetOf<String>()

        suspend fun collectFolder(folder: JDRFile) {
          if (!visited.add(folder.id)) {
            return
          }
          files += folder
          repository.getPersonalFolderFiles(folder.id, uid).first().forEach { child ->
            if (child.type == DocumentType.FOLDER) {
              collectFolder(child)
            } else if (child.type != DocumentType.GROUP_ROOT) {
              files += child
            }
          }
        }

        roots.forEach { root ->
          if (root.type == DocumentType.FOLDER) {
            collectFolder(root)
          } else if (root.type != DocumentType.GROUP_ROOT) {
            files += root
          }
        }
        files
      }

  /** Orders the items by [order] right away; the folders opened next follow it too. */
  fun onSortOrderSelected(order: FileSortOrder) {
    _uiState.update { it.copy(sortOrder = order, items = it.items.sortedFor(order)) }
  }

  /** Opens a child folder and records the current folder for back navigation. */
  fun openFolder(folderId: String) {
    val currentFolderId = _uiState.value.currentFolderId
    if (folderId == currentFolderId) return

    _uiState.update { state -> state.copy(folderHistory = state.folderHistory + currentFolderId) }
    loadWorkspace(folderId, preserveFolderHistory = true)
  }

  /**
   * Opens [folderId] directly, for example from a search result, as if the user had opened each of
   * the folders above it from the group root: Back then goes up through them.
   *
   * Called before the user's role in the group is known, the folder and its history are kept and
   * loaded once the role is known.
   *
   * @param ancestorIds ids of the folders from the group root (excluded) down to the one holding
   *   [folderId].
   */
  fun openFolderAt(folderId: String, ancestorIds: List<String>) {
    if (role == null) {
      // Opened once the role is known; loading now would do nothing.
      pendingFolderOpen = folderId to ancestorIds
      return
    }
    _uiState.update { it.copy(folderHistory = listOf("") + ancestorIds) }
    loadWorkspace(folderId, preserveFolderHistory = true)
  }

  /** Navigates to the previous folder, returning whether navigation occurred. */
  fun navigateBack(): Boolean {
    val history = _uiState.value.folderHistory
    if (history.isEmpty()) return false

    _uiState.update { it.copy(folderHistory = history.dropLast(1)) }
    loadWorkspace(history.last(), preserveFolderHistory = true)
    return true
  }

  /** Observes the current folder, or the group root when folderId is empty. */
  fun loadWorkspace(
      folderId: String = _uiState.value.currentFolderId,
      preserveFolderHistory: Boolean = false,
  ) {
    if (role == null) return
    val requestGeneration = ++fetchGeneration
    fetchJob?.cancel()

    _uiState.update {
      it.copy(
          currentFolderId = folderId,
          folderHistory = if (preserveFolderHistory) it.folderHistory else emptyList(),
          items = emptyList(),
          loadState = LoadState.Loading,
          errorMessage = it.personalFilesError.ifBlank { "" },
      )
    }

    fetchJob = viewModelScope.launch {
      try {
        val uid = requireUid()

        _uiState.update { it.copy(currentUserId = uid) }
        val folderName =
            if (folderId.isEmpty()) {
              ""
            } else {
              requireAccessibleFolder(folderId, uid).name
            }

        _uiState.update { it.copy(currentFolderName = folderName) }
        val effectiveFolderId = folderId.ifEmpty { groupId }
        val source = repository.getGroupFolderFiles(effectiveFolderId, groupId)

        val updates =
            if (folderId.isEmpty()) {
              source.map { items -> FolderUpdate(items, folderValid = true, folderName = "") }
            } else {
              // Observe both folder contents and changes to the selected folder, such as a rename.
              combine(source, repository.getFileFlow(folderId)) { items, folder ->
                val folderValid =
                    folder != null &&
                        folder.type == DocumentType.FOLDER &&
                        groupId in folder.sharedGroupsIds

                FolderUpdate(items, folderValid, folder?.name.orEmpty())
              }
            }

        updates.collect { (items, folderValid, latestFolderName) ->
          if (requestGeneration != fetchGeneration) return@collect

          // If the selected folder is no longer available, return to the group root.
          if (!folderValid) {
            loadWorkspace("")
            showError("This folder is no longer available.")
            return@collect
          }

          try {
            // Revalidate the selected folder when its contents or metadata change.
            if (folderId.isNotEmpty()) {
              requireAccessibleFolder(folderId, uid)
            }
            // Ignore this result if a newer request has started.
            if (requestGeneration != fetchGeneration) return@collect

            val visibleItems = buildList {
              for (item in items) {
                if (canSeeItem(item, uid)) {
                  add(item)
                }
              }
            }

            _uiState.update {
              it.copy(
                  items = visibleItems.sortedFor(it.sortOrder),
                  currentFolderName = latestFolderName,
                  loadState = LoadState.Success,
              )
            }
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            if (requestGeneration == fetchGeneration) {
              val message = e.message ?: "Unable to load workspace."

              _uiState.update {
                it.copy(
                    items = emptyList(),
                    loadState = LoadState.Error(message),
                    errorMessage = it.personalFilesError.ifBlank { message },
                )
              }
            }
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        if (requestGeneration == fetchGeneration) {
          if (folderId.isNotEmpty() && repository.getFile(folderId).getOrNull() == null) {
            loadWorkspace("")
            showError("This folder is no longer available.")
            return@launch
          }
          _uiState.update {
            it.copy(
                loadState = LoadState.Error(e.message ?: "Unable to load the group workspace."),
                items = emptyList(),
                currentFolderName = "",
                errorMessage =
                    it.personalFilesError.ifBlank {
                      e.message ?: "Unable to load the group workspace."
                    },
            )
          }
        }
      }
    }
  }

  /** Creates a folder in the currently displayed folder. Any group member may create one. */
  fun createFolder(name: String): Job? {
    val folderName = name.trim()
    if (folderName.isEmpty()) {
      showError("Folder name cannot be empty.")
      return null
    }

    val parentId = _uiState.value.currentFolderId
    return viewModelScope.launch {
      performOperation { createItemInFolder(parentId, folderName, DocumentType.FOLDER) }
    }
  }

  /**
   * Creates an empty sheet in the currently displayed folder: [DocumentType.CHARACTER] creates a
   * character sheet, [DocumentType.TEXT] a lore sheet, each with its default name and the codec's
   * empty template. Any group member may create one.
   *
   * While a sheet is being created, another call returns null and creates nothing, so a double tap
   * creates one sheet.
   *
   * @param onCreated Called with the stored file, only when the creation succeeds.
   * @throws IllegalArgumentException if [type] is not a sheet type.
   */
  fun createSheet(type: DocumentType, onCreated: (file: JDRFile) -> Unit): Job? {
    require(type == DocumentType.CHARACTER || type == DocumentType.TEXT) { NOT_A_SHEET }
    // Set before launching: two taps in one frame both reach this line before the job runs.
    if (isCreatingSheet) return null
    isCreatingSheet = true
    val parentId = _uiState.value.currentFolderId
    return viewModelScope.launch {
      var created: JDRFile? = null
      try {
        performOperation {
          created =
              createItemInFolder(
                  parentId = parentId,
                  name =
                      if (type == DocumentType.TEXT) DEFAULT_LORE_NAME else DEFAULT_CHARACTER_NAME,
                  type = type,
                  content =
                      if (type == DocumentType.TEXT) JDRFileJsonCodec.serializeLore(null)
                      else JDRFileJsonCodec.serializeCharacter(null),
              )
        }
      } finally {
        isCreatingSheet = false
      }
      created?.let(onCreated)
    }
  }

  /**
   * Creates an item owned by the current user directly in this group and returns it as stored. The
   * parent folder must be accessible to the user, and its hidden state is inherited.
   */
  private suspend fun createItemInFolder(
      parentId: String,
      name: String,
      type: DocumentType,
      content: String = "",
  ): JDRFile {
    val item = newItemInFolder(parentId, name, type, content)
    // The Group Workspace only works online: wait for the server so a refusal is shown.
    repository.createFile(item, waitForServer = true).getOrThrow()
    return item
  }

  /**
   * Builds, without saving it, an item owned by the current user placed directly in this group's
   * folder [parentId] ("" for the group root). The parent folder must be accessible to the user,
   * and its hidden state is inherited.
   */
  private suspend fun newItemInFolder(
      parentId: String,
      name: String,
      type: DocumentType,
      content: String = "",
  ): JDRFile {
    requireMember()
    val uid = requireUid()
    val parent =
        if (parentId.isNotEmpty()) {
          requireAccessibleFolder(parentId, uid)
        } else {
          null
        }

    val isHidden = parent?.placements?.get(groupId)?.isHidden == true
    return JDRFile(
            id = repository.getNewUid(),
            name = name,
            ownerId = uid,
            sharedGroupsIds = listOf(groupId),
            personalParentId = PERSONAL_ROOT_ID,
            type = type,
            content = content,
        )
        .withPlacement(groupId, Placement(parentId.ifEmpty { groupId }, isHidden))
  }

  /**
   * Call when the user picked the picture [image] from the "Image" option. Adds it as an image file
   * named [name] to the currently displayed folder through [ImageRepository.uploadImage], with the
   * same placement rules as [createFolder]. Does nothing while another upload runs, so a double tap
   * uploads once.
   *
   * [GroupWorkspaceUiState.imageUpload] holds the progress while it runs; an upload failure is kept
   * there as an [ImageError] until [clearImageUploadError], while a membership or folder failure is
   * shown through [GroupWorkspaceUiState.errorMessage] like the other operations. Leaving the Group
   * Workspace screen for an earlier screen (back at the root or any bottom-bar tab: this clears the
   * ViewModel; [GroupWorkspaceScreen] asks first) cancels the upload, and the repository then
   * deletes the partial picture. Opening a file keeps it running.
   */
  fun uploadImage(image: Uri, name: String): Job? {
    if (_uiState.value.imageUpload.isUploading) return null
    val parentId = _uiState.value.currentFolderId
    _uiState.update { it.copy(imageUpload = ImageUploadState(progress = 0f)) }
    return viewModelScope.launch {
      var error: ImageError? = null
      try {
        performOperation {
          val item = newItemInFolder(parentId, name, DocumentType.IMAGE)
          error =
              images
                  .uploadImage(item, image) { progress ->
                    _uiState.update { it.copy(imageUpload = ImageUploadState(progress = progress)) }
                  }
                  .exceptionOrNull()
                  ?.toImageError()
        }
      } finally {
        _uiState.update { it.copy(imageUpload = ImageUploadState(error = error)) }
      }
    }
  }

  /** Call once the screen has shown [GroupWorkspaceUiState.imageUpload]'s error. */
  fun clearImageUploadError() {
    _uiState.update { it.copy(imageUpload = it.imageUpload.copy(error = null)) }
  }

  /**
   * Shares an existing, user-owned Personal Space item into the selected group folder. A folder is
   * shared with all its personal content, keeping the same structure.
   */
  fun shareItem(fileId: String): Job? {
    if (fileId.isBlank()) {
      showError("File ID cannot be empty.")
      return null
    }

    val parentId = _uiState.value.currentFolderId
    val existingParent = parentId.ifEmpty { groupId }

    return viewModelScope.launch {
      performOperation {
        val uid = requireUid()

        if (parentId.isNotEmpty()) {
          requireAccessibleFolder(parentId, uid)
        }

        val file = getItem(fileId, "Item not found")

        check(file.type != DocumentType.GROUP_ROOT) { "A group root cannot be added here." }
        check(file.ownerId == uid) { "You can only share items that you own." }
        check(groupId !in file.sharedGroupsIds) { "This item is already in the group." }
        repository
            .addItemToGroup(
                itemId = file.id,
                groupId = groupId,
                folderId = existingParent,
                isHidden = false,
                includeContent = file.type == DocumentType.FOLDER,
            )
            .getOrThrow()
        refreshPersonalFiles(uid)
      }
    }
  }

  /** Removes this group's placement without deleting the underlying document. */
  fun removeItem(item: JDRFile): Job {
    val parentId = _uiState.value.currentFolderId

    return viewModelScope.launch {
      performOperation {
        val uid = requireUid()

        val existing = getItem(item.id, ItemErrors.ITEM_NOT_FOUND)

        requireItemInCurrentWorkspace(existing, parentId)
        requireOwnerOrGameMaster(existing, uid)

        repository
            .removeItemFromGroup(
                itemId = existing.id,
                groupId = groupId,
            )
            .getOrThrow()
        refreshPersonalFiles(uid)
      }
    }
  }

  /** Edits an item's name/content while preserving its ownership and workspace references. */
  fun editItem(updatedItem: JDRFile): Job? {
    if (updatedItem.name.isBlank()) {
      showError(ItemErrors.BLANK_NAME)
      return null
    }

    val folderId = _uiState.value.currentFolderId
    return viewModelScope.launch {
      performOperation {
        val uid = requireUid()
        val existing = getItem(updatedItem.id, ItemErrors.ITEM_NOT_FOUND)

        requireItemInCurrentWorkspace(existing, folderId)
        requireCanEdit(existing, uid)

        val name = updatedItem.name.trim()
        // A character's name and a lore's title live in the content: rename both in the same write.
        val content =
            when (existing.type) {
              DocumentType.CHARACTER ->
                  try {
                    renameCharacterSheet(updatedItem.content, name)
                  } catch (_: JDRFileCodecException) {
                    throw IllegalStateException(CHARACTER_SHEET_UNREADABLE)
                  }
              DocumentType.TEXT ->
                  try {
                    JDRFileJsonCodec.serializeLore(
                        JDRFileJsonCodec.deserializeLore(updatedItem.content).copy(title = name)
                    )
                  } catch (_: JDRFileCodecException) {
                    throw IllegalStateException(LORE_SHEET_UNREADABLE)
                  }
              else -> updatedItem.content
            }

        repository
            .updateFile(
                existing.copy(name = name, content = content).toEdit(),
                waitForServer = true,
            )
            .getOrThrow()
      }
    }
  }

  /** Changes whether an item is hidden in this group. */
  fun setItemHidden(item: JDRFile, isHidden: Boolean): Job {
    val folderId = _uiState.value.currentFolderId
    return viewModelScope.launch {
      performOperation {
        val uid = requireUid()
        val existing = getItem(item.id, ItemErrors.ITEM_NOT_FOUND)
        requireItemInCurrentWorkspace(existing, folderId)
        requireOwnerOrGameMaster(existing, uid)
        repository.setItemHidden(existing.id, groupId, isHidden).getOrThrow()
      }
    }
  }

  /**
   * Executes a workspace operation while managing loading and error states. Serializes operations
   * using a Mutex, propagates coroutine cancellation, displays failures, and resets the loading
   * state when all pending operations finish. Workspace updates are observed through the
   * repository's Flow.
   *
   * Every operation needs the server: offline, or when the connection drops while it runs, it stops
   * with the "Needs a connection." error instead of loading forever.
   */
  private suspend fun performOperation(
      operation: suspend () -> Unit,
  ) {
    pendingOperations.incrementAndGet()
    _uiState.update { it.copy(isOperationInProgress = true) }

    try {
      operationMutex.withLock { connectivityRepository.isOnline.failWhenOffline(operation) }
      // The repository's Flow is responsible for refreshing the UI.
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      showError(e.message ?: "The workspace operation failed")
    } finally {
      val remaining = pendingOperations.decrementAndGet()
      _uiState.update { it.copy(isOperationInProgress = remaining > 0) }
    }
  }

  private fun showError(message: String) {
    _uiState.update { it.copy(errorMessage = message) }
  }

  /** clears the current operation error */
  fun clearError() {
    _uiState.update { it.copy(errorMessage = "") }
  }

  internal companion object {
    const val CHARACTER_SHEET_UNREADABLE = "Unable to rename: the character sheet cannot be read."
    const val LORE_SHEET_UNREADABLE = "Unable to rename: the lore sheet cannot be read."
    const val NOT_A_SHEET = "Only character and lore sheets can be created here."
  }
}
