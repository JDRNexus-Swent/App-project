// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: OpenAI Codex
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.campaigns

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.connectivity.ConnectivityRepository
import com.github.se.jdrnexus.model.connectivity.OfflineException
import com.github.se.jdrnexus.model.connectivity.failWhenOffline
import com.github.se.jdrnexus.model.connectivity.isOnlineIn
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.group.GroupRepository
import com.github.se.jdrnexus.model.group.InvitationCodes
import com.github.se.jdrnexus.model.group.InvitationError
import com.github.se.jdrnexus.model.group.InvitationException
import com.github.se.jdrnexus.model.group.RecentGroupsRepository
import com.github.se.jdrnexus.model.image.ImageRepository
import com.github.se.jdrnexus.model.notification.Notification
import com.github.se.jdrnexus.model.notification.NotificationRepository
import com.github.se.jdrnexus.model.notification.NotificationType
import com.github.se.jdrnexus.model.plannedSession.PlannedSession
import com.github.se.jdrnexus.model.plannedSession.PlannedSessionRepository
import com.github.se.jdrnexus.model.profile.ProfileRepository
import com.github.se.jdrnexus.model.text.cutToLength
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import com.github.se.jdrnexus.ui.gameManagement.groups.GroupInvitationVM
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How many groups [GameManagementUiState.recentGroups] lists. */
const val RECENT_GROUPS_SHOWN = 3

/** The current user's permission level within one campaign group. */
enum class GroupRole {
  /** The user is the campaign's designated Game Master. */
  GAME_MASTER,

  /** The user participates in the campaign as a player. */
  PLAYER,
}

/** A campaign and the signed-in user's role in it, ready for presentation by the screen. */
data class UserGroup(val group: CampaignGroup, val role: GroupRole)

/** Why creating a group failed. Holds no text: the screen picks what to show for each value. */
enum class CreateGroupError {
  /** Nobody is signed in, so the group would have no Game Master. */
  NOT_SIGNED_IN,

  /** The name is empty or only spaces. */
  NAME_REQUIRED,

  /** The device is offline, or went offline while the group was being written. */
  OFFLINE,

  /** Creating the group failed for any other reason, such as the repository refusing the write. */
  CREATE_FAILED,
}

/** State of group creation. */
sealed interface GroupActionState {
  /** No group is being created and the last attempt, if any, was dismissed. */
  data object Idle : GroupActionState

  /** A group is being created; the create button is disabled. */
  data object Loading : GroupActionState

  /** The group [groupId] was created; the screen announces it by its [groupName]. */
  data class Success(val groupId: String, val groupName: String) : GroupActionState

  /** Creation failed for [error]. */
  data class Error(val error: CreateGroupError) : GroupActionState
}

/** Progress of loading or regenerating the invite code of a group the user manages. */
sealed interface InvitationState {
  /**
   * No request is running; [GameManagementUiState.inviteCode] holds the code of
   * [GameManagementUiState.inviteCodeGroupId], if any.
   */
  data object Idle : InvitationState

  /** The code is being loaded or regenerated. */
  data object Loading : InvitationState

  /** The last request failed for the given [error]; the screen picks the matching text. */
  data class Error(val error: InvitationError) : InvitationState
}

/** Progress of joining a group with an invitation code. */
sealed interface JoinState {
  /** No join was requested, or the previous result was cleared. */
  data object Idle : JoinState

  /** The join request is running. */
  data object Joining : JoinState

  /** The user joined the group [groupId]; the group list shows it through its own subscription. */
  data class Joined(val groupId: String) : JoinState

  /** The join failed for the given [error]; the screen picks the matching text. */
  data class Error(val error: InvitationError) : JoinState
}

/** The current result of observing the signed-in user's campaign groups. */
sealed interface GroupLoadState {
  /** The group repository subscription has started and has not emitted a result yet. */
  data object Loading : GroupLoadState

  /** There is no authenticated user for whom campaign groups can be loaded. */
  data object SignedOut : GroupLoadState

  /** The subscription emitted one or more groups. */
  data object Success : GroupLoadState

  /** The subscription emitted an empty group list. */
  data object Empty : GroupLoadState

  /**
   * The auth or group subscription failed. The screen shows its own text, and
   * [GameManagementViewModel.loadGroups] retries.
   */
  data object Error : GroupLoadState
}

/**
 * Read-only state for Campaigns and Home.
 *
 * Campaigns renders [loadState] and [groups]. Home uses [recentGroupsLoadState] and [recentGroups]
 * for the Recent groups section. Each group includes the current user's role. [inviteCodeGroupId]
 * is the group the last invite request was made for, or null if none was made. [inviteCode] and
 * [invitationState] describe that group's request. [inviteCode] is null until a code has loaded for
 * that group, and a failed load leaves it null; a failed regeneration keeps the old code. The
 * screen shows them only in that group's invite dialog.
 */
data class GameManagementUiState(
    val groups: List<UserGroup> = emptyList(),
    val loadState: GroupLoadState = GroupLoadState.Loading,
    val createState: GroupActionState = GroupActionState.Idle,
    val inviteCode: String? = null,
    val inviteCodeGroupId: String? = null,
    val invitationState: InvitationState = InvitationState.Idle,
    val joinState: JoinState = JoinState.Idle,
    val isCreateDialogOpen: Boolean = false,
    val groupName: String = "",
    /** The description typed in the create-group dialog. */
    val groupDescription: String = "",
    /** The group whose details popup is open, or null when it is closed. */
    val detailsGroupId: String? = null,
    /** Each group's next session, by group id; a group without one is absent. */
    val nextSessions: Map<String, PlannedSession> = emptyMap(),
    /** Ids of the groups the user opened, newest first; null until the repository answered. */
    val recentGroupIds: List<String>? = null,
    /**
     * Whether [nextSessions] has been filled since the groups were last requested, even by an empty
     * list. False while the groups are loading or their sessions have not answered yet, so a screen
     * can tell "no session" from "not loaded yet".
     */
    val nextSessionsLoaded: Boolean = false,
    /** Whether the session listener ended with an error for the current groups. */
    val nextSessionsFailed: Boolean = false,
    /**
     * A download link to each group's cover, by group id. A group is absent while it has no cover,
     * until its first link is read, when the link could not be read, and when its cover image is no
     * longer shared and visible in the group; Home then shows the group's default picture.
     */
    val coverUrls: Map<String, String> = emptyMap(),
) {
  /**
   * The groups Home lists as recent, at most [RECENT_GROUPS_SHOWN]: the groups of [recentGroupIds]
   * the user is still in, newest first, then the other groups in [groups] order. Empty until
   * [recentGroupIds] is known, so the list never shows in one order and then in another.
   */
  val recentGroups: List<UserGroup>
    get() {
      val opened = recentGroupIds ?: return emptyList()
      val byId = groups.associateBy { it.group.id }
      val openedGroups = opened.mapNotNull(byId::get)
      return (openedGroups + (groups - openedGroups.toSet())).take(RECENT_GROUPS_SHOWN)
    }

  /** Waits for saved openings before Home can display groups in their final order. */
  val recentGroupsLoadState: GroupLoadState
    get() =
        if (loadState == GroupLoadState.Success && recentGroupIds == null) GroupLoadState.Loading
        else loadState

  /** Compatibility state consumed by the Game Management screen. */
  val isCreatingGroup: Boolean
    get() = createState == GroupActionState.Loading

  /** Why the last creation failed, or `null` if it did not fail. */
  val createError: CreateGroupError?
    get() = (createState as? GroupActionState.Error)?.error

  /** Name of the group just created, until the screen dismisses the success banner. */
  val createdGroupName: String?
    get() = (createState as? GroupActionState.Success)?.groupName
}

/**
 * Observes the signed-in user's campaign groups and exposes their roles to the group screen. It
 * also manages invitation codes ([GroupInvitationVM]): the Game Master gets and regenerates a
 * group's code, and any signed-in user joins a group with one.
 *
 * The user's UID comes from [AuthRepository.authState] and is passed to
 * [GroupRepository.getUserGroups]. Repository emissions update [uiState] continuously. Firebase
 * access remains in the repository implementation; this ViewModel depends only on repository
 * interfaces.
 *
 * Creating and joining a group and managing invite codes need the server. Offline, or when the
 * connection drops while one of them runs, it ends with an offline error instead of loading
 * forever; the group list already loaded stays visible.
 *
 * @param groupRepository Provides the real-time group list for a user UID, and creates groups
 *   together with their root folder.
 * @param authRepository Provides the current signed-in user and account changes.
 * @param connectivityRepository Tells whether the device is online.
 * @param plannedSessionRepository Provides the next session of each of the user's groups.
 * @param notificationRepository Tells a group's Game Master when the user joins it.
 * @param profileRepository Only names the user in that join notification, with their profile name
 *   as the members screen shows it.
 * @param recentGroupsRepository Remembers which groups the user opened, for the recent groups.
 * @param workspaceRepository Follows each group's cover image file ([CampaignGroup.coverImageId]),
 *   to show it only while it is shared and visible in the group.
 * @param imageRepository Gives the download link of each cover, for
 *   [GameManagementUiState.coverUrls].
 */
class GameManagementViewModel(
    private val groupRepository: GroupRepository,
    private val authRepository: AuthRepository,
    private val connectivityRepository: ConnectivityRepository,
    private val plannedSessionRepository: PlannedSessionRepository,
    private val notificationRepository: NotificationRepository,
    private val profileRepository: ProfileRepository,
    private val recentGroupsRepository: RecentGroupsRepository,
    private val workspaceRepository: WorkspaceRepository,
    private val imageRepository: ImageRepository,
) : ViewModel(), GroupInvitationVM {

  private val _uiState = MutableStateFlow(GameManagementUiState())
  val uiState: StateFlow<GameManagementUiState> = _uiState.asStateFlow()

  /** Whether the device is online; the screen disables the actions that need the server offline. */
  val isOnline: StateFlow<Boolean> = connectivityRepository.isOnlineIn(viewModelScope)

  /** UID used for the active subscription and retry, or null while signed out. */
  private var currentUserId: String? = null

  /** The one active group subscription; canceled when the user changes, signs out, or retries. */
  private var groupsJob: Job? = null

  /** Observes the current account's recent IDs. A group-load retry keeps this subscription. */
  private var recentJob: Job? = null

  private var createJob: Job? = null

  /** The running load or regeneration of an invite code; both share [InvitationState.Loading]. */
  private var invitationJob: Job? = null

  private var joinJob: Job? = null

  private fun cancelActions() {
    createJob?.cancel()
    createJob = null
    invitationJob?.cancel()
    invitationJob = null
    joinJob?.cancel()
    joinJob = null
  }

  init {
    // Keep exactly one subscription for the current UID and discard data on sign-out or switch.
    viewModelScope.launch {
      authRepository.authState
          .map { it?.uid }
          .distinctUntilChanged()
          .catch { e ->
            Log.e(TAG, "Failed to observe the signed-in user", e)
            cancelActions()
            groupsJob?.cancel()
            groupsJob = null
            recentJob?.cancel()
            recentJob = null
            currentUserId = null
            _uiState.value = GameManagementUiState(loadState = GroupLoadState.Error)
          }
          .collect { userId ->
            cancelActions()
            currentUserId = userId
            recentJob?.cancel()
            recentJob = null
            _uiState.value = GameManagementUiState()
            if (userId == null) {
              groupsJob?.cancel()
              groupsJob = null
              _uiState.value = GameManagementUiState(loadState = GroupLoadState.SignedOut)
            } else {
              observeGroups(userId)
              observeRecentGroups(userId)
            }
          }
    }
  }

  /**
   * Retries loading after a failure.
   *
   * The initial subscription starts when the ViewModel observes [AuthRepository.authState]. Calls
   * while loading, after a successful emission, or while signed out are ignored, so a screen may
   * safely use this as its retry action without creating duplicate listeners.
   */
  fun loadGroups() {
    val userId = currentUserId ?: return
    if (_uiState.value.loadState is GroupLoadState.Error) {
      observeGroups(userId)
    }
  }

  /**
   * Records an opening for the current account. Home ranks the group first while the user is still
   * a member. Calls while signed out are ignored.
   */
  fun openGroup(groupId: String) {
    val userId = currentUserId ?: return
    viewModelScope.launch { recentGroupsRepository.open(userId, groupId) }
  }

  /**
   * Keeps [GameManagementUiState.recentGroupIds] in step with the groups [userId] opened. When the
   * repository cannot be read the ids are empty, so the groups still show, in list order.
   */
  private fun observeRecentGroups(userId: String) {
    recentJob = viewModelScope.launch {
      recentGroupsRepository
          .observe(userId)
          .catch { emit(emptyList()) }
          .collect { ids -> _uiState.update { it.copy(recentGroupIds = ids) } }
    }
  }

  /** Opens a fresh create-group dialog and clears the previous result. */
  fun openCreateDialog() {
    _uiState.update {
      it.copy(
          isCreateDialogOpen = true,
          groupName = "",
          groupDescription = "",
          createState = GroupActionState.Idle,
      )
    }
  }

  /**
   * Updates the dialog name, cut to [CampaignGroup.MAX_NAME_LENGTH], and clears a previous
   * validation or creation error.
   */
  fun onGroupNameChanged(name: String) {
    _uiState.update {
      it.copy(
          groupName = name.cutToLength(CampaignGroup.MAX_NAME_LENGTH),
          createState =
              if (it.createState is GroupActionState.Error) GroupActionState.Idle
              else it.createState,
      )
    }
  }

  /** Updates the dialog description, cut to [CampaignGroup.MAX_DESCRIPTION_LENGTH]. */
  fun onGroupDescriptionChanged(text: String) {
    _uiState.update { it.copy(groupDescription = text.take(CampaignGroup.MAX_DESCRIPTION_LENGTH)) }
  }

  /** Closes the dialog unless a group creation request is still in progress. */
  fun closeCreateDialog() {
    if (_uiState.value.isCreatingGroup) return
    _uiState.update { it.copy(isCreateDialogOpen = false, groupName = "", groupDescription = "") }
  }

  /** Opens the details popup of the group [groupId]; ignored when it is not one of the user's. */
  fun openGroupDetails(groupId: String) {
    _uiState.update { state ->
      if (state.groups.any { it.group.id == groupId }) state.copy(detailsGroupId = groupId)
      else state
    }
  }

  /** Closes the group details popup. */
  fun closeGroupDetails() {
    _uiState.update { it.copy(detailsGroupId = null) }
  }

  /** Hides the created-group banner. */
  fun dismissSuccessMessage() {
    _uiState.update {
      if (it.createState is GroupActionState.Success) it.copy(createState = GroupActionState.Idle)
      else it
    }
  }

  /** Replaces the prior subscription and maps each repository emission into screen state. */
  private fun observeGroups(userId: String) {
    groupsJob?.cancel()
    _uiState.update {
      it.copy(
          groups = emptyList(),
          nextSessions = emptyMap(),
          nextSessionsLoaded = false,
          nextSessionsFailed = false,
          coverUrls = emptyMap(),
          loadState = GroupLoadState.Loading,
      )
    }
    groupsJob = viewModelScope.launch {
      // The ids of the listed groups, for the sessions child; null until the first emission.
      val groupIds = MutableStateFlow<List<String>?>(null)
      // The cover image id of each listed group that has one, for the covers child.
      val covers = MutableStateFlow<Map<String, String>?>(null)
      // Children of groupsJob, so sign-out, an account switch and a retry also stop them.
      launch { observeNextSessions(groupIds) }
      launch { observeCovers(covers) }
      try {
        groupRepository.getUserGroups(userId).collect { groups ->
          currentCoroutineContext().ensureActive()
          val groupState = groups.toUiState(userId)
          _uiState.update {
            it.copy(
                groups = groupState.groups,
                loadState = groupState.loadState,
                // The details popup closes when its group is gone (deleted, or the user left it).
                detailsGroupId = it.detailsGroupId?.takeIf { id -> groups.any { g -> g.id == id } },
            )
          }
          groupIds.value = groups.map { it.id }
          covers.value =
              groups.filter { it.coverImageId.isNotBlank() }.associate { it.id to it.coverImageId }
        }
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (e: Exception) {
        currentCoroutineContext().ensureActive()
        Log.e(TAG, "Failed to load groups", e)
        _uiState.update {
          it.copy(groups = emptyList(), loadState = GroupLoadState.Error, detailsGroupId = null)
        }
        groupIds.value = emptyList()
        covers.value = emptyMap()
      }
    }
  }

  /**
   * Follows the cover of each group in [covers] (group id → image file id). When they change, every
   * link is dropped and read again, so a removed or replaced cover never shows.
   */
  private suspend fun observeCovers(covers: Flow<Map<String, String>?>) {
    covers.filterNotNull().distinctUntilChanged().collectLatest { byGroup ->
      _uiState.update { it.copy(coverUrls = emptyMap()) }
      coroutineScope {
        byGroup.forEach { (groupId, fileId) -> launch { followCover(groupId, fileId) } }
      }
    }
  }

  /**
   * Keeps the link to the cover [fileId] of the group [groupId] in
   * [GameManagementUiState.coverUrls] while the image is shared in the group and not hidden there,
   * and removes it otherwise: when the image is deleted, hidden, removed from the group, cannot be
   * read, or its link cannot be read. The link is read again at each change of the image file.
   */
  private suspend fun followCover(groupId: String, fileId: String) {
    workspaceRepository
        .getFileFlow(fileId)
        .map { file -> file?.takeIf { it.isVisibleImageIn(groupId) } }
        // A refused read (for example a player after the image was removed from the group) shows
        // no cover.
        .catch { emit(null) }
        .collect { image ->
          val url = image?.let { imageRepository.getDownloadUrl(it).getOrNull() }
          _uiState.update { state ->
            state.copy(
                coverUrls =
                    if (url == null) state.coverUrls - groupId
                    else state.coverUrls + (groupId to url)
            )
          }
        }
  }

  /** Whether this file is an image shared in the group [groupId] and visible to its players. */
  private fun JDRFile.isVisibleImageIn(groupId: String): Boolean =
      type == DocumentType.IMAGE &&
          groupId in sharedGroupsIds &&
          placements[groupId]?.isHidden == false

  /**
   * Observes sessions for the current groups. The first emission, even an empty list, marks the
   * sessions as loaded. A failed listener clears the sessions and records the failure for Home. A
   * change of group IDs cancels the old listener and clears its failure.
   */
  private suspend fun observeNextSessions(groupIds: Flow<List<String>?>) {
    groupIds.filterNotNull().distinctUntilChanged().collectLatest { ids ->
      _uiState.update { it.copy(nextSessionsLoaded = false, nextSessionsFailed = false) }
      plannedSessionRepository
          .observeNextSessions(ids)
          .catch {
            _uiState.update {
              it.copy(
                  nextSessions = emptyMap(),
                  nextSessionsLoaded = true,
                  nextSessionsFailed = true,
              )
            }
          }
          .collect { sessions ->
            _uiState.update {
              it.copy(
                  nextSessions = sessions.associateBy { session -> session.groupId },
                  nextSessionsLoaded = true,
              )
            }
          }
    }
  }

  /** Converts a repository emission into the screen's list and loading state. */
  private fun List<CampaignGroup>.toUiState(userId: String): GameManagementUiState {
    val userGroups = map { group ->
      UserGroup(
          group = group,
          role = if (group.gameMasterId == userId) GroupRole.GAME_MASTER else GroupRole.PLAYER,
      )
    }
    return GameManagementUiState(
        groups = userGroups,
        loadState = if (isEmpty()) GroupLoadState.Empty else GroupLoadState.Success,
    )
  }

  /**
   * Creates a campaign owned by the signed-in user, who is also its first participant.
   *
   * Duplicate calls while creating are ignored. The group subscription supplies the updated list;
   * [GameManagementUiState.createState] reports the write independently of group loading.
   */
  fun createGroup(name: String = _uiState.value.groupName) {
    if (_uiState.value.createState == GroupActionState.Loading) return
    val userId = currentUserId
    val cleanName = name.trim()
    val description = _uiState.value.groupDescription.trim()
    val error =
        when {
          userId == null -> CreateGroupError.NOT_SIGNED_IN
          cleanName.isEmpty() -> CreateGroupError.NAME_REQUIRED
          else -> null
        }
    if (error != null) {
      _uiState.update { it.copy(groupName = name, createState = GroupActionState.Error(error)) }
      return
    }

    _uiState.update { it.copy(groupName = name, createState = GroupActionState.Loading) }
    createJob = viewModelScope.launch {
      try {
        val group =
            connectivityRepository.isOnline.failWhenOffline {
              val newGroupId = groupRepository.getNewGroupId()
              val group =
                  CampaignGroup(
                      id = newGroupId,
                      name = cleanName,
                      description = description,
                      gameMasterId = requireNotNull(userId),
                      participantIds = listOf(userId),
                  )
              groupRepository.createGroup(group).getOrThrow()
              group
            }
        currentCoroutineContext().ensureActive()
        _uiState.update {
          it.copy(
              createState = GroupActionState.Success(group.id, group.name),
              isCreateDialogOpen = false,
              groupName = "",
              groupDescription = "",
          )
        }
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (e: Exception) {
        currentCoroutineContext().ensureActive()
        Log.e(TAG, "Failed to create group", e)
        val error =
            if (e is OfflineException) CreateGroupError.OFFLINE else CreateGroupError.CREATE_FAILED
        _uiState.update { it.copy(createState = GroupActionState.Error(error)) }
      }
    }
  }

  /**
   * Loads the invite code of [groupId], creating one if the group has none. The previous code is
   * cleared first, so the screen never shows another group's code while this one loads.
   *
   * Only the group's Game Master may manage its code. Calls for the same group while its code is
   * loading or regenerating are ignored; a call for another group cancels the running request and
   * replaces it, so the first group's result is never exposed.
   */
  override fun loadInvitation(groupId: String) {
    requestInviteCode(groupId, clearPreviousCode = true) { gameMasterId ->
      groupRepository.createInvitation(groupId, gameMasterId)
    }
  }

  /**
   * Replaces the invite code of [groupId]; the old code stops working. The code already loaded for
   * [groupId] stays visible until the new one arrives (a code loaded for another group is cleared),
   * because a failed regeneration leaves the old code valid. This expects the code of the same
   * group to be loaded first with [loadInvitation], as the invite dialog does.
   *
   * Same checks and same handling of concurrent calls as [loadInvitation]. The screen asks for
   * confirmation before calling this.
   */
  override fun regenerateInvitation(groupId: String) {
    requestInviteCode(groupId, clearPreviousCode = false) { gameMasterId ->
      groupRepository.regenerateInvitation(groupId, gameMasterId)
    }
  }

  /**
   * Joins the group that [code] points to. The code is trimmed and uppercased; a code with the
   * wrong format fails with [InvitationError.INVALID_CODE] without any request.
   *
   * Calls while a join is running are ignored. On success the group list updates through the
   * existing [GroupRepository.getUserGroups] subscription.
   *
   * A NETWORK error does not always mean the join failed: the repository writes the membership,
   * then reads the group back, and only that read may have failed. This function does not check
   * which case happened. If the membership was written, the group still appears in [uiState]'s
   * group list through the same subscription, without another request.
   */
  override fun joinGroup(code: String) {
    if (_uiState.value.joinState == JoinState.Joining) return
    val userId = currentUserId
    val normalizedCode = InvitationCodes.normalize(code)
    val error =
        when {
          userId == null -> InvitationError.NOT_SIGNED_IN
          !InvitationCodes.isValid(normalizedCode) -> InvitationError.INVALID_CODE
          else -> null
        }
    if (error != null) {
      _uiState.update { it.copy(joinState = JoinState.Error(error)) }
      return
    }

    _uiState.update { it.copy(joinState = JoinState.Joining) }
    joinJob = viewModelScope.launch {
      val result = whenOnline {
        groupRepository.joinGroupWithCode(normalizedCode, requireNotNull(userId))
      }
      val joinState =
          result.fold(
              onSuccess = { group -> JoinState.Joined(group.id) },
              onFailure = { failure -> JoinState.Error(failure.toInvitationError()) },
          )
      _uiState.update { it.copy(joinState = joinState) }
      result.onSuccess { group -> notifyGameMasterOfJoin(group, requireNotNull(userId)) }
    }
  }

  /**
   * Tells [group]'s Game Master that [playerId] joined it. Best effort: the join already succeeded,
   * so a failed write is only logged and never changes [JoinState].
   *
   * The player is named as the members screen names them: their profile name, else their account
   * name, else [UNKNOWN_PLAYER_NAME].
   */
  private suspend fun notifyGameMasterOfJoin(group: CampaignGroup, playerId: String) {
    val playerName =
        profileRepository.getProfile(playerId).getOrNull()?.username?.takeIf(String::isNotBlank)
            ?: authRepository.authState.first()?.username?.takeIf(String::isNotBlank)
    val notification =
        Notification(
            id = notificationRepository.getNewNotificationId(),
            userId = group.gameMasterId,
            senderId = playerId,
            type = NotificationType.MEMBERSHIP_CHANGE,
            title = JOIN_NOTIFICATION_TITLE,
            message = "${playerName ?: UNKNOWN_PLAYER_NAME} joined ${group.name}.",
            groupId = group.id,
        )
    notificationRepository.createNotification(notification).onFailure { failure ->
      Log.w(TAG, "Unable to notify the Game Master of the join", failure)
    }
  }

  /**
   * Clears a previous join result before the join dialog opens again. Ignored while a join is
   * running: clearing [JoinState.Joining] would let a second join start before the first ends.
   */
  override fun resetJoinState() {
    _uiState.update {
      if (it.joinState == JoinState.Joining) it else it.copy(joinState = JoinState.Idle)
    }
  }

  /**
   * Shared flow of [loadInvitation] and [regenerateInvitation]: checks the caller locally, then
   * runs [request] with the signed-in user's id and exposes the code or the error. It sets
   * [GameManagementUiState.inviteCodeGroupId] to [groupId] whether the local checks pass or not, so
   * a rejected request is still attributed to its group.
   *
   * A group the user plays in as a Player fails with [InvitationError.NOT_GAME_MASTER] without any
   * request. A group missing from the user's list is sent to the repository, because only it can
   * tell a deleted group ([InvitationError.GROUP_NOT_FOUND]) from someone else's group
   * ([InvitationError.NOT_GAME_MASTER]). The local check only saves a request; the repository and
   * the Firestore rules enforce the Game Master rule.
   */
  private fun requestInviteCode(
      groupId: String,
      clearPreviousCode: Boolean,
      request: suspend (gameMasterId: String) -> Result<String>,
  ) {
    val state = _uiState.value
    if (state.invitationState == InvitationState.Loading) {
      // A repeated tap for the same group is dropped. A request for another group replaces the
      // running one, so the previous group's late code never lands under the new group.
      if (state.inviteCodeGroupId == groupId) return
      invitationJob?.cancel()
    }
    val userId = currentUserId
    val role = state.groups.firstOrNull { it.group.id == groupId }?.role
    val error =
        when {
          userId == null -> InvitationError.NOT_SIGNED_IN
          role == GroupRole.PLAYER -> InvitationError.NOT_GAME_MASTER
          else -> null
        }
    // Only this group's own code may stay visible; another group's code would be relabelled.
    val code =
        if (clearPreviousCode || state.inviteCodeGroupId != groupId) null else state.inviteCode
    if (error != null) {
      _uiState.update {
        it.copy(
            inviteCode = code,
            inviteCodeGroupId = groupId,
            invitationState = InvitationState.Error(error),
        )
      }
      return
    }

    _uiState.update {
      it.copy(
          inviteCode = code,
          inviteCodeGroupId = groupId,
          invitationState = InvitationState.Loading,
      )
    }
    invitationJob = viewModelScope.launch {
      val result = whenOnline { request(requireNotNull(userId)) }
      _uiState.update { current ->
        result.fold(
            onSuccess = { newCode ->
              current.copy(inviteCode = newCode, invitationState = InvitationState.Idle)
            },
            onFailure = { failure ->
              current.copy(invitationState = InvitationState.Error(failure.toInvitationError()))
            },
        )
      }
    }
  }

  /**
   * Runs an invitation [request] while the device is online. Offline, or when the connection drops
   * during the request, it returns a failure with [OfflineException] instead.
   */
  private suspend fun <T> whenOnline(request: suspend () -> Result<T>): Result<T> =
      try {
        connectivityRepository.isOnline.failWhenOffline(request)
      } catch (offline: OfflineException) {
        Result.failure(offline)
      }

  /**
   * Every repository failure carries an [InvitationError]; an [OfflineException] is OFFLINE and
   * anything else counts as NETWORK.
   */
  private fun Throwable.toInvitationError(): InvitationError =
      when (this) {
        is InvitationException -> error
        is OfflineException -> InvitationError.OFFLINE
        else -> InvitationError.NETWORK
      }

  companion object {
    private const val TAG = "GameManagementViewModel"

    /** Title of the notification the Game Master receives when a player joins their group. */
    internal const val JOIN_NOTIFICATION_TITLE = "New player"

    /** Name used in that notification when the player has no username. */
    internal const val UNKNOWN_PLAYER_NAME = "A new player"
  }
}
