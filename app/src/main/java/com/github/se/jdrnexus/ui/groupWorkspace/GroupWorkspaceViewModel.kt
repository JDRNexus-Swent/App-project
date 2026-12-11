// Co-authored-by: OpenAI Codex <noreply@openai.com>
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
import com.github.se.jdrnexus.model.workspace.PlayerVisibility
import com.github.se.jdrnexus.model.workspace.WorkspaceError
import com.github.se.jdrnexus.model.workspace.WorkspaceException
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import com.github.se.jdrnexus.model.workspace.WorkspaceRepositoryProvider
import com.github.se.jdrnexus.model.workspace.isContainer
import com.github.se.jdrnexus.model.workspace.sortedFor
import com.github.se.jdrnexus.model.workspace.toEdit
import com.github.se.jdrnexus.ui.components.LoadState
import com.github.se.jdrnexus.ui.components.toWorkspaceError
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

/**
 * What the current user may do with one item of the workspace.
 *
 * @property canEdit Whether the user may rename the item: only its owner may.
 * @property canRemove Whether the user may remove the item from the group or hide it: its owner and
 *   the Game Master may.
 */
data class ItemPermissions(val canEdit: Boolean = false, val canRemove: Boolean = false)

data class GroupWorkspaceUiState(
    val currentUserId: String = "",
    val items: List<JDRFile> = emptyList(),
    /** What the user may do with each of [items], by item id. */
    val permissions: Map<String, ItemPermissions> = emptyMap(),
    val currentFolderId: String = "",
    val loadState: LoadState = LoadState.Loading,
    val isOperationInProgress: Boolean = false,
    val errorMessage: WorkspaceError? = null,
    val isGameMaster: Boolean = false,
    val currentFolderName: String = "",
    val folderHistory: List<String> = emptyList(),
    val groupId: String = "",
    val groupName: String = "",
    val personalFiles: List<JDRFile> = emptyList(),
    /** The [personalFiles] the user may share with this group, in the same order. */
    val shareableItems: List<JDRFile> = emptyList(),
    val personalFilesError: WorkspaceError? = null,
    /** The image being added by [GroupWorkspaceViewModel.uploadImage]. */
    val imageUpload: ImageUploadState = ImageUploadState(),
    val sortOrder: FileSortOrder = DEFAULT_FILE_SORT_ORDER,
)

/**
 * State and actions of one group's workspace.
 *
 * The group workspace only works online: every operation that writes to it fails with
 * [WorkspaceError.OFFLINE] when [connectivityRepository] reports the device offline, or when the
 * connection drops while it runs. Content already loaded stays visible offline.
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
      authRepository.authState.first()?.uid ?: throw WorkspaceException(WorkspaceError.SIGNED_OUT)

  /** Ensures that the current user is the Game Master or a player of this group. */
  private fun requireMember() {
    if (!(role != null)) throw WorkspaceException(WorkspaceError.NOT_MEMBER)
  }

  /**
   * Retrieves an item by its ID.
   *
   * @throws IllegalStateException if the item does not exist.
   */
  private suspend fun getItem(folderId: String, error: WorkspaceError): JDRFile {
    return repository.getFile(folderId).getOrThrow() ?: throw WorkspaceException(error)
  }

  /**
   * What [uid] may do with [item]: the one rule behind the actions the screen offers and the checks
   * the actions run.
   */
  private fun permissionsFor(item: JDRFile, uid: String): ItemPermissions {
    val isOwner = item.ownerId == uid
    return ItemPermissions(
        canEdit = isOwner,
        canRemove = isOwner || role == GroupWorkspaceRole.GAME_MASTER,
    )
  }

  /** Ensures that the user is allowed to edit the specified item. */
  private fun requireCanEdit(item: JDRFile, uid: String) {
    requireMember()
    if (!permissionsFor(item, uid).canEdit) throw WorkspaceException(WorkspaceError.NOT_OWNER)
  }

  /** Ensures that the user may remove the item from the group or change its visibility. */
  private fun requireCanRemove(item: JDRFile, uid: String) {
    if (!permissionsFor(item, uid).canRemove) throw WorkspaceException(WorkspaceError.FORBIDDEN)
  }

  /**
   * Why [uid] may not share [item] with this group, or null when they may: the one rule behind the
   * items the share dialog lists and the checks [shareItem] runs.
   */
  private fun shareRefusal(item: JDRFile, uid: String): WorkspaceError? =
      when {
        item.type == DocumentType.GROUP_ROOT -> WorkspaceError.CANNOT_SHARE_GROUP_ROOT
        item.ownerId != uid -> WorkspaceError.CANNOT_SHARE_OTHER_OWNERS_ITEM
        groupId in item.sharedGroupsIds -> WorkspaceError.ALREADY_SHARED
        else -> null
      }

  /**
   * Ensures that the item is shared with the current group and has a placement in that group's
   * workspace.
   */
  private fun requireBelongsToGroup(item: JDRFile) {
    if (!(groupId in item.sharedGroupsIds && item.placements.containsKey(groupId)))
        throw WorkspaceException(WorkspaceError.WRONG_GROUP)
  }

  /**
   * Who may see which item of this group for [uid]: everything for the Game Master, nothing for a
   * non-member, and the [PlayerVisibility] rule for a player, from one read of the whole group
   * workspace. Build it once per operation and reuse it for every item of that operation.
   */
  private suspend fun visibilityFor(uid: String): (JDRFile) -> Boolean =
      when (role) {
        GroupWorkspaceRole.GAME_MASTER -> SEES_EVERYTHING
        GroupWorkspaceRole.PLAYER ->
            PlayerVisibility(repository.fetchAllGroupFiles(groupId), groupId, uid)::canSee
        null -> SEES_NOTHING
      }

  /**
   * Retrieves and validates a folder before allowing the user to access it.
   *
   * The folder must exist, be a regular folder, belong to the current group, and be visible to the
   * user.
   */
  private suspend fun requireAccessibleFolder(
      folderId: String,
      canSee: (JDRFile) -> Boolean,
  ): JDRFile {
    val folder = getItem(folderId, WorkspaceError.FOLDER_MISSING)
    if (!(folder.isContainer())) throw WorkspaceException(WorkspaceError.NOT_FOLDER)

    requireBelongsToGroup(folder)
    if (!(canSee(folder))) throw WorkspaceException(WorkspaceError.FOLDER_FORBIDDEN)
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
    val canSee = visibilityFor(requireUid())
    val effectiveFolderId = folderId.ifEmpty { groupId }
    if (folderId.isNotEmpty()) requireAccessibleFolder(folderId, canSee)

    val placement = item.placements[groupId] ?: throw WorkspaceException(WorkspaceError.WRONG_GROUP)

    if (!(placement.folderId == effectiveFolderId))
        throw WorkspaceException(WorkspaceError.WRONG_FOLDER)
    if (!(canSee(item))) throw WorkspaceException(WorkspaceError.ITEM_FORBIDDEN)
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
          clearAccess(WorkspaceError.MEMBERSHIP_LOST)
          return@collect
        }

        val roleChanged = role != newRole
        role = newRole

        _uiState.update {
          it.copy(
              isGameMaster = newRole == GroupWorkspaceRole.GAME_MASTER,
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
      clearAccess(e.toWorkspaceError(WorkspaceError.MEMBERSHIP_LOAD_FAILED))
    }
  }

  /**
   * Takes away the user's access to the workspace, when they are no longer a member or their
   * membership cannot be read: forgets their role, stops the loads, and clears the user, the group
   * and the open folder. The screen shows [message].
   */
  private fun clearAccess(message: WorkspaceError) {
    role = null
    pendingFolderOpen = null
    fetchJob?.cancel()
    fetchGeneration++
    personalFilesJob?.cancel()
    personalFilesJob = null
    _uiState.update {
      it.copy(
          currentUserId = "",
          items = emptyList(),
          permissions = emptyMap(),
          shareableItems = emptyList(),
          currentFolderId = "",
          currentFolderName = "",
          folderHistory = emptyList(),
          isGameMaster = false,
          loadState = LoadState.Error(message),
          groupId = "",
          groupName = "",
      )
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
              shareableItems = files.filter { file -> shareRefusal(file, uid) == null },
              personalFilesError = null,
              errorMessage = if (it.personalFilesError != null) null else it.errorMessage,
          )
        }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      val message = e.toWorkspaceError(WorkspaceError.PERSONAL_FILES_LOAD_FAILED)
      _uiState.update {
        it.copy(
            personalFiles = emptyList(),
            shareableItems = emptyList(),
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
          errorMessage = it.personalFilesError,
      )
    }

    fetchJob = viewModelScope.launch {
      try {
        val uid = requireUid()

        _uiState.update { it.copy(currentUserId = uid) }
        // Opening a folder reads the group once to check it; the first contents reuse that read.
        var pendingFirstVisibility: ((JDRFile) -> Boolean)? =
            if (folderId.isEmpty()) null else visibilityFor(uid)
        val folderName =
            pendingFirstVisibility?.let { requireAccessibleFolder(folderId, it).name }.orEmpty()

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
            showError(WorkspaceError.FOLDER_UNAVAILABLE)
            return@collect
          }

          try {
            // One read of the group decides the folder and every item it shows; the first
            // contents reuse the read made above.
            val canSee = pendingFirstVisibility ?: visibilityFor(uid)
            pendingFirstVisibility = null
            // Revalidate the selected folder when its contents or metadata change.
            if (folderId.isNotEmpty()) {
              requireAccessibleFolder(folderId, canSee)
            }
            // Ignore this result if a newer request has started.
            if (requestGeneration != fetchGeneration) return@collect

            val visibleItems = items.filter(canSee)

            _uiState.update {
              it.copy(
                  items = visibleItems.sortedFor(it.sortOrder),
                  permissions =
                      visibleItems.associate { item -> item.id to permissionsFor(item, uid) },
                  currentFolderName = latestFolderName,
                  loadState = LoadState.Success,
              )
            }
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            if (requestGeneration == fetchGeneration) {
              val message = e.toWorkspaceError(WorkspaceError.CONTENTS_LOAD_FAILED)

              _uiState.update {
                it.copy(
                    items = emptyList(),
                    loadState = LoadState.Error(message),
                    errorMessage = it.personalFilesError ?: message,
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
            showError(WorkspaceError.FOLDER_UNAVAILABLE)
            return@launch
          }
          _uiState.update {
            it.copy(
                loadState =
                    LoadState.Error(e.toWorkspaceError(WorkspaceError.WORKSPACE_LOAD_FAILED)),
                items = emptyList(),
                currentFolderName = "",
                errorMessage =
                    it.personalFilesError
                        ?: e.toWorkspaceError(WorkspaceError.WORKSPACE_LOAD_FAILED),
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
      showError(WorkspaceError.FOLDER_NAME_REQUIRED)
      return null
    }

    val parentId = _uiState.value.currentFolderId
    return viewModelScope.launch {
      performOperation(WorkspaceError.CREATE_FOLDER_FAILED) {
        createItemInFolder(parentId, folderName, DocumentType.FOLDER)
      }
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
        performOperation(WorkspaceError.CREATE_FILE_ERROR) {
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
          requireAccessibleFolder(parentId, visibilityFor(uid))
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
        performOperation(WorkspaceError.CREATE_FILE_ERROR) {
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
   *
   * @param itemId The id of the personal file or folder to share.
   */
  fun shareItem(itemId: String): Job? {
    if (itemId.isBlank()) {
      showError(WorkspaceError.ITEM_ID_REQUIRED)
      return null
    }

    val parentId = _uiState.value.currentFolderId
    val existingParent = parentId.ifEmpty { groupId }

    return viewModelScope.launch {
      performOperation(WorkspaceError.SHARE_FAILED) {
        // At the group root no folder check runs, so this is what stops a removed member.
        requireMember()
        val uid = requireUid()

        if (parentId.isNotEmpty()) {
          requireAccessibleFolder(parentId, visibilityFor(uid))
        }

        val item = getItem(itemId, WorkspaceError.ITEM_MISSING)

        shareRefusal(item, uid)?.let { refusal -> throw WorkspaceException(refusal) }
        repository
            .addItemToGroup(
                itemId = item.id,
                groupId = groupId,
                folderId = existingParent,
                isHidden = false,
                includeContent = item.type == DocumentType.FOLDER,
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
      performOperation(WorkspaceError.REMOVE_FAILED) {
        val uid = requireUid()

        val existing = getItem(item.id, WorkspaceError.ITEM_MISSING)

        requireItemInCurrentWorkspace(existing, parentId)
        requireCanRemove(existing, uid)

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
      showError(WorkspaceError.ITEM_NAME_REQUIRED)
      return null
    }

    val folderId = _uiState.value.currentFolderId
    return viewModelScope.launch {
      performOperation(WorkspaceError.EDIT_FAILED) {
        val uid = requireUid()
        val existing = getItem(updatedItem.id, WorkspaceError.ITEM_MISSING)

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
                    throw WorkspaceException(WorkspaceError.CHARACTER_SHEET_UNREADABLE)
                  }
              DocumentType.TEXT ->
                  try {
                    JDRFileJsonCodec.serializeLore(
                        JDRFileJsonCodec.deserializeLore(updatedItem.content).copy(title = name)
                    )
                  } catch (_: JDRFileCodecException) {
                    throw WorkspaceException(WorkspaceError.LORE_SHEET_UNREADABLE)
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
      performOperation(WorkspaceError.VISIBILITY_FAILED) {
        val uid = requireUid()
        val existing = getItem(item.id, WorkspaceError.ITEM_MISSING)
        requireItemInCurrentWorkspace(existing, folderId)
        requireCanRemove(existing, uid)
        repository.setItemHidden(existing.id, groupId, isHidden).getOrThrow()
      }
    }
  }

  /**
   * Executes a workspace operation while managing loading and error states. Serializes operations
   * using a Mutex, propagates coroutine cancellation, displays failures, and resets the loading
   * state when all pending operations finish. Workspace updates are observed through the
   * repository's Flow. An unexpected failure shows [fallback], the error of this operation.
   *
   * Every operation needs the server: offline, or when the connection drops while it runs, it stops
   * with the "Needs a connection." error instead of loading forever.
   */
  private suspend fun performOperation(
      fallback: WorkspaceError,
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
      showError(e.toWorkspaceError(fallback))
    } finally {
      val remaining = pendingOperations.decrementAndGet()
      _uiState.update { it.copy(isOperationInProgress = remaining > 0) }
    }
  }

  private fun showError(message: WorkspaceError) {
    _uiState.update { it.copy(errorMessage = message) }
  }

  /** clears the current operation error */
  fun clearError() {
    _uiState.update { it.copy(errorMessage = null) }
  }

  internal companion object {
    /** The Game Master's visibility: every item of the group. */
    private val SEES_EVERYTHING: (JDRFile) -> Boolean = { true }
    /** A non-member's visibility: no item. */
    private val SEES_NOTHING: (JDRFile) -> Boolean = { false }

    const val NOT_A_SHEET = "Only character and lore sheets can be created here."
  }
}
