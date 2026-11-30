// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.groups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.jdrnexus.model.personalSpace.CampaignGroup
import com.github.se.jdrnexus.model.personalSpace.GroupRepository
import com.github.se.jdrnexus.model.profile.ProfileRepository
import com.github.se.jdrnexus.model.profile.UserProfile
import com.github.se.jdrnexus.model.repository.AuthRepository
import com.github.se.jdrnexus.model.repository.AuthUser
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Lets any member of the group [groupId] see its members, and its Game Master remove a player or
 * delete the group.
 *
 * The members come from [GroupRepository.getGroupFlow], so the list follows every change while the
 * screen is open. Each member is named and pictured by their profile
 * ([ProfileRepository.getProfiles]); the signed-in user ([AuthRepository.authState]) without a
 * profile is named by their account username, and any other member without one gets no name. A
 * failed read of the profiles is not an error: those members get no name either, and their profiles
 * are read again at the next change of the group. The signed-in user may manage the group only as
 * its Game Master. When the group stops existing, deleted here or elsewhere,
 * [GroupManagementUiState.isGroupDeleted] becomes true. If the group cannot be read, the error is
 * [GroupManagementError.LOAD_FAILED] and [retry] follows it again.
 */
class GroupManagementViewModel(
    private val groupId: String,
    private val groupRepository: GroupRepository,
    private val authRepository: AuthRepository,
    private val profileRepository: ProfileRepository,
) : ViewModel(), GroupManagementInterfaceVM {
  private val _uiState = MutableStateFlow(GroupManagementUiState())
  override val uiState: StateFlow<GroupManagementUiState> = _uiState.asStateFlow()

  /**
   * What is known about the members' profiles.
   *
   * @property found The saved profiles read so far, by user id.
   * @property read The user ids whose read succeeded, with or without a saved profile: they are not
   *   read again.
   * @property firstReadDone True once the first read has ended, whatever its result.
   */
  private data class Profiles(
      val found: Map<String, UserProfile> = emptyMap(),
      val read: Set<String> = emptySet(),
      val firstReadDone: Boolean = false,
  )

  private val profiles = MutableStateFlow(Profiles())

  /** The collection of the group; it ends at the first error, and only [retry] starts another. */
  private var groupJob: Job? = null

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
    runAction(GroupManagementError.REMOVE_FAILED) {
      groupRepository.removeUserFromGroup(groupId, uid)
    }
  }

  override fun deleteGroup() =
      runAction(GroupManagementError.DELETE_FAILED) {
        groupRepository.deleteGroup(groupId).onSuccess {
          _uiState.update { it.copy(isGroupDeleted = true) }
        }
      }

  /**
   * Reads the profiles of the [memberIds] not read yet. The members of a read still running are not
   * marked as read, so they are read again with the new ones. Each read only adds to [profiles], so
   * reads that end in any order leave the same result. The first read to end shows the list: a
   * member who joins during that first read may show a neutral label until their own read ends.
   */
  private fun readMissingProfiles(memberIds: List<String>) {
    val missing = memberIds.filter { it !in profiles.value.read }
    if (missing.isEmpty()) {
      profiles.update { it.copy(firstReadDone = true) }
      return
    }
    viewModelScope.launch {
      val found = profileRepository.getProfiles(missing).getOrNull()
      profiles.update { known ->
        if (found == null) {
          // Not marked as read, so they are read again at the next change of the group.
          known.copy(firstReadDone = true)
        } else {
          known.copy(
              found = known.found + found,
              read = known.read + missing,
              firstReadDone = true,
          )
        }
      }
    }
  }

  private fun showGroup(user: AuthUser?, group: CampaignGroup?, profiles: Profiles) {
    if (group == null) {
      _uiState.update { it.copy(isLoading = false, isGroupDeleted = true) }
      return
    }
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
    _uiState.update {
      it.copy(
          groupName = group.name,
          members = listOf(member(gameMaster)) + players.map(::member),
          // The names arrive with the profiles: waiting avoids showing neutral labels that change.
          isLoading = !profiles.firstReadDone,
          canManage = user?.uid == gameMaster,
      )
    }
  }

  /**
   * Runs [action] when the user manages the group and no other action runs, and reports [failure]
   * if it fails. The check and the flag are set on the main thread before launching, so two taps in
   * the same frame start one action only.
   */
  private fun runAction(failure: GroupManagementError, action: suspend () -> Result<Unit>) {
    val state = _uiState.value
    if (!state.canManage || state.isWorking) return
    _uiState.update { it.copy(isWorking = true, error = null) }
    viewModelScope.launch {
      val failed = action().isFailure
      _uiState.update { it.copy(isWorking = false, error = if (failed) failure else it.error) }
    }
  }
}
