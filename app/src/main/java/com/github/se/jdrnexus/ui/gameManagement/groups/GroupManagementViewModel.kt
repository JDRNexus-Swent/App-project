// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.groups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.connectivity.ConnectivityRepository
import com.github.se.jdrnexus.model.connectivity.OfflineException
import com.github.se.jdrnexus.model.connectivity.failWhenOffline
import com.github.se.jdrnexus.model.connectivity.isOnlineIn
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.group.GroupRepository
import com.github.se.jdrnexus.model.group.TooManyDocumentsException
import com.github.se.jdrnexus.model.image.ImageRepository
import com.github.se.jdrnexus.model.profile.ProfileRepository
import com.github.se.jdrnexus.model.profile.UserProfile
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import com.github.se.jdrnexus.model.workspace.observeGroupFiles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Lets any member of the group [groupId] see its members, and its Game Master remove a player, edit
 * the group's description, choose the group's cover or delete the group.
 *
 * The members come from [GroupRepository.getGroupFlow], so the list follows every change while the
 * screen is open. Each member is named and pictured by their profile
 * ([ProfileRepository.getProfiles]); the signed-in user ([AuthRepository.authState]) without a
 * profile is named by their account username, and any other member without one gets no name. A
 * profile that cannot be read is not an error: that member gets no name either. A member whose
 * profile was not found is read again at the next change of the group. The signed-in user may
 * manage the group only as its Game Master, and leave it only as one of its players. When the group
 * stops existing, deleted here or elsewhere, [GroupManagementUiState.isGroupDeleted] becomes true.
 * If the group cannot be read, the error is [GroupManagementError.LOAD_FAILED] and [retry] follows
 * it again.
 *
 * Removing a player, leaving and deleting the group need the server: while [connectivityRepository]
 * reports the device offline they make no request and fail with
 * [GroupManagementError.NEEDS_CONNECTION]. If the connection drops while a removal or a departure
 * waits for the server, the error says whether the change was already saved on the device, where
 * Firestore keeps it until it can send it ([GroupManagementError.FINISHES_ONLINE]), or not
 * ([GroupManagementError.NEEDS_CONNECTION]). A deletion saved on the device makes the group stop
 * existing there, which closes the screen at once.
 *
 * For the Game Master, the images the cover may be chosen from are the group's image files visible
 * to its players, followed with [observeGroupFiles] while the screen is open; the download link of
 * each is read once with [ImageRepository.getDownloadUrl], and read again at the next change of the
 * group's files if it failed. Choosing or removing the cover writes it with
 * [GroupRepository.setCoverImage], under the same rules as the other actions (one at a time, and
 * refused offline).
 */
class GroupManagementViewModel(
    private val groupId: String,
    private val groupRepository: GroupRepository,
    private val authRepository: AuthRepository,
    private val profileRepository: ProfileRepository,
    private val connectivityRepository: ConnectivityRepository,
    private val workspaceRepository: WorkspaceRepository,
    private val imageRepository: ImageRepository,
) : ViewModel(), GroupManagementInterfaceVM {
  private val _uiState = MutableStateFlow(GroupManagementUiState(groupId = groupId))
  override val uiState: StateFlow<GroupManagementUiState> = _uiState.asStateFlow()

  override val isOnline: StateFlow<Boolean> = connectivityRepository.isOnlineIn(viewModelScope)

  /**
   * What is known about the members' profiles.
   *
   * @property found The saved profiles read so far, by user id. Only these members are not read
   *   again.
   * @property firstReadDone True once the first read has ended, whatever its result.
   */
  private data class ProfileReadState(
      val found: Map<String, UserProfile> = emptyMap(),
      val firstReadDone: Boolean = false,
  )

  private val profiles = MutableStateFlow(ProfileReadState())

  /** The group as last read; the description editor starts from it and saves a copy of it. */
  private var currentGroup: CampaignGroup? = null

  /** The collection of the group; it ends at the first error, and only [retry] starts another. */
  private var groupJob: Job? = null

  /** The user id of the signed-in user, as of the last group shown; "" when signed out. */
  private var signedInUid = ""

  /** The collection of the group's images, while the user is its Game Master. */
  private var coverImagesJob: Job? = null

  /** The group's images visible to its players, sorted by name, as last read. */
  private var coverFiles: List<JDRFile> = emptyList()

  /** The download links read so far, by image id. */
  private val coverUrls = mutableMapOf<String, String>()

  /** The ids of the images whose download link is being read. */
  private val urlReads = mutableSetOf<String>()

  init {
    followGroup()
  }

  override fun retry() {
    if (groupJob?.isActive == true) return
    _uiState.update { it.copy(isLoading = it.members.isEmpty(), error = null) }
    followGroup()
  }

  private fun followGroup() {
    groupJob =
        combine(
                authRepository.authState,
                groupRepository.getGroupFlow(groupId).onEach { group ->
                  group?.let { readMissingProfiles(it.participantIds) }
                },
                profiles,
            ) { user, group, profiles ->
              showGroup(user, group, profiles)
            }
            .catch {
              _uiState.update {
                it.copy(isLoading = false, error = GroupManagementError.LOAD_FAILED)
              }
            }
            .launchIn(viewModelScope)
  }

  override fun removeMember(uid: String) {
    if (_uiState.value.members.none { !it.isGameMaster && it.uid == uid }) return
    runAction(
        GroupManagementError.REMOVE_FAILED,
        savedOnDevice = { currentGroup?.participantIds?.contains(uid) == false },
    ) {
      groupRepository.removeUserFromGroup(groupId, uid)
    }
  }

  override fun leaveGroup() {
    // Read now: the action runs later, and must remove the user who tapped.
    val uid = signedInUid
    runAction(
        GroupManagementError.LEAVE_FAILED,
        isAllowed = { it.canLeave },
        savedOnDevice = { _uiState.value.members.none { it.uid == uid } },
    ) {
      groupRepository.removeUserFromGroup(groupId, uid).onSuccess {
        _uiState.update { it.copy(hasLeft = true) }
      }
    }
  }

  override fun deleteGroup() =
      runAction(GroupManagementError.DELETE_FAILED) {
        groupRepository.deleteGroup(groupId).onSuccess {
          _uiState.update { it.copy(isGroupDeleted = true) }
        }
      }

  override fun openDescriptionEditor() {
    val group = currentGroup ?: return
    val state = _uiState.value
    // Checked here, not only by the disabled button: two taps in one frame both arrive.
    if (!state.canManage || state.isWorking) return
    _uiState.update { it.copy(descriptionDraft = group.description) }
  }

  override fun onDescriptionChange(text: String) {
    _uiState.update { state ->
      state.descriptionDraft?.let {
        state.copy(descriptionDraft = text.take(CampaignGroup.MAX_DESCRIPTION_LENGTH))
      } ?: state
    }
  }

  override fun closeDescriptionEditor() {
    if (_uiState.value.isWorking) return
    _uiState.update {
      it.copy(
          descriptionDraft = null,
          error = it.error.takeIf { error -> error != GroupManagementError.EDIT_FAILED },
      )
    }
  }

  override fun saveDescription() {
    val group = currentGroup ?: return
    val description = _uiState.value.descriptionDraft?.trim() ?: return
    runAction(GroupManagementError.EDIT_FAILED) {
      groupRepository.updateGroup(group.copy(description = description)).onSuccess {
        _uiState.update { it.copy(descriptionDraft = null) }
      }
    }
  }

  /**
   * Reads the profiles of the [memberIds] not found yet. The members of a read still running are
   * not found yet, so they are read again with the new ones. Each read only adds to [profiles], so
   * reads that end in any order leave the same result. The first read to end shows the list: a
   * member who joins during that first read may show a neutral label until their own read ends.
   */
  private fun readMissingProfiles(memberIds: List<String>) {
    val missing = memberIds.filter { it !in profiles.value.found }
    if (missing.isEmpty()) {
      profiles.update { it.copy(firstReadDone = true) }
      return
    }
    viewModelScope.launch {
      val found = profileRepository.getProfiles(missing).getOrNull()
      // getProfiles leaves out a member without a profile and one it could not read, and fails
      // when it could read none: those members stay missing and are read again at the next change.
      profiles.update { known ->
        known.copy(found = known.found + found.orEmpty(), firstReadDone = true)
      }
    }
  }

  private fun showGroup(user: AuthUser?, group: CampaignGroup?, profiles: ProfileReadState) {
    if (group == null) {
      _uiState.update { it.copy(isLoading = false, isGroupDeleted = true) }
      return
    }
    currentGroup = group
    val gameMaster = group.gameMasterId
    fun member(uid: String): GroupMember {
      val profile = profiles.found[uid]
      val accountName = user?.username?.takeIf { user.uid == uid && it.isNotBlank() }
      return GroupMember(
          uid = uid,
          name = profile?.username ?: accountName,
          pictureUrl = profile?.pictureUrl.orEmpty(),
          isGameMaster = uid == gameMaster,
      )
    }
    val players = group.participantIds.filter { it != gameMaster }
    signedInUid = user?.uid.orEmpty()
    val canManage = user?.uid == gameMaster
    _uiState.update {
      it.copy(
              groupName = group.name,
              members = listOf(member(gameMaster)) + players.map(::member),
              // The names arrive with the profiles: waiting avoids showing neutral labels that
              // change.
              isLoading = !profiles.firstReadDone,
              canManage = canManage,
              canLeave = signedInUid in players,
          )
          .withCovers()
    }
    if (canManage && coverImagesJob == null) followCoverImages()
  }

  override fun openCoverPicker() {
    val state = _uiState.value
    if (!state.canManage || state.isWorking) return
    if (state.coverImagesLoad == CoverImagesLoad.FAILED) {
      _uiState.update { it.copy(coverImagesLoad = CoverImagesLoad.LOADING) }
      followCoverImages()
    }
    _uiState.update { it.copy(isCoverPickerOpen = true) }
  }

  override fun closeCoverPicker() {
    if (_uiState.value.isWorking) return
    _uiState.update {
      it.copy(
          isCoverPickerOpen = false,
          error = it.error.takeIf { error -> error != GroupManagementError.COVER_FAILED },
      )
    }
  }

  override fun chooseCover(fileId: String) {
    val state = _uiState.value
    if (state.coverImages.none { it.fileId == fileId }) return
    if (state.currentCover?.fileId == fileId) closeCoverPicker() else saveCover(fileId)
  }

  override fun removeCover() {
    if (_uiState.value.currentCover == null) return
    saveCover("")
  }

  /**
   * Writes [fileId] as the group's cover ("" for none) and closes the picker once it is saved. The
   * write is a plain update, so Firestore keeps it on the device when the connection drops: the
   * group then already shows [fileId].
   */
  private fun saveCover(fileId: String) =
      runAction(
          GroupManagementError.COVER_FAILED,
          savedOnDevice = { currentGroup?.coverImageId == fileId },
      ) {
        groupRepository.setCoverImage(groupId, fileId).onSuccess {
          _uiState.update { it.copy(isCoverPickerOpen = false) }
        }
      }

  /**
   * Follows the group's image files visible to its players, until the collection fails; then
   * [GroupManagementUiState.coverImagesLoad] is [CoverImagesLoad.FAILED] until [openCoverPicker]
   * follows them again.
   */
  private fun followCoverImages() {
    coverImagesJob =
        workspaceRepository
            .observeGroupFiles(groupId)
            .map { files -> files.map { it.file }.filter { it.type == DocumentType.IMAGE } }
            .onEach { images ->
              coverFiles = images.sortedBy { it.name.lowercase() }
              coverFiles.forEach(::readCoverUrl)
              _uiState.update { it.withCovers(CoverImagesLoad.LOADED) }
            }
            .catch { _uiState.update { it.copy(coverImagesLoad = CoverImagesLoad.FAILED) } }
            .launchIn(viewModelScope)
  }

  /**
   * Reads the download link of [image], unless it is known or being read. A failed read leaves the
   * image without a link, and is tried again at the next change of the group's files.
   */
  private fun readCoverUrl(image: JDRFile) {
    if (image.id in coverUrls || !urlReads.add(image.id)) return
    viewModelScope.launch {
      imageRepository.getDownloadUrl(image).onSuccess { coverUrls[image.id] = it }
      urlReads -= image.id
      _uiState.update { it.withCovers() }
    }
  }

  /**
   * This state with the images last read, their links, and the group's current cover among them.
   */
  private fun GroupManagementUiState.withCovers(
      load: CoverImagesLoad = coverImagesLoad
  ): GroupManagementUiState {
    val images = coverFiles.map { CoverImage(it.id, it.name, coverUrls[it.id]) }
    val coverId = currentGroup?.coverImageId.orEmpty()
    return copy(
        coverImages = images,
        coverImagesLoad = load,
        currentCover = images.firstOrNull { it.fileId == coverId },
    )
  }

  /**
   * Runs [action] when [isAllowed] accepts the current state (by default: the user manages the
   * group) and no other action runs, and reports [failure] if it fails,
   * [GroupManagementError.TOO_MANY_DOCUMENTS] if the repository refused it with a
   * [TooManyDocumentsException], or [GroupManagementError.NEEDS_CONNECTION] if the device is
   * offline, or goes offline before the change is saved on it (see `savedOnDevice`). The check and
   * the flag are set on the main thread before launching, so two taps in the same frame start one
   * action only.
   *
   * @param savedOnDevice Whether the group, as Firestore shows it on this device, already has the
   *   change. A batch is applied there as soon as it is committed, before the server answers: if
   *   the connection then drops, Firestore still sends it later, so the error is
   *   [GroupManagementError.FINISHES_ONLINE]. A transaction is never kept for later, so an action
   *   that uses one keeps the default. Deleting the group keeps it too: once the deletion is saved
   *   on the device, the group stops existing there and the screen closes, before any message.
   */
  private fun runAction(
      failure: GroupManagementError,
      isAllowed: (GroupManagementUiState) -> Boolean = { it.canManage },
      savedOnDevice: () -> Boolean = { false },
      action: suspend () -> Result<Unit>,
  ) {
    val state = _uiState.value
    if (!isAllowed(state) || state.isWorking) return
    _uiState.update { it.copy(isWorking = true, error = null) }
    viewModelScope.launch {
      val outcome =
          try {
            connectivityRepository.isOnline.failWhenOffline(action).exceptionOrNull()
          } catch (cancellation: CancellationException) {
            throw cancellation
          } catch (offline: OfflineException) {
            offline
          }
      // A change cut off by the connection may already be in Firestore's local cache, which sends
      // it once back online.
      val finishesOnline = outcome is OfflineException && savedOnDevice()
      val error =
          when (outcome) {
            null -> null
            is OfflineException ->
                if (finishesOnline) GroupManagementError.FINISHES_ONLINE
                else GroupManagementError.NEEDS_CONNECTION
            is TooManyDocumentsException -> GroupManagementError.TOO_MANY_DOCUMENTS
            else -> failure
          }
      _uiState.update {
        it.copy(
            isWorking = false,
            error = error ?: it.error,
            // A departure saved on the device has happened: the screen closes.
            hasLeft =
                it.hasLeft || (failure == GroupManagementError.LEAVE_FAILED && finishesOnline),
            // So has a cover saved on the device: the picker closes, as after a success.
            isCoverPickerOpen =
                it.isCoverPickerOpen &&
                    !(failure == GroupManagementError.COVER_FAILED && finishesOnline),
        )
      }
    }
  }
}
