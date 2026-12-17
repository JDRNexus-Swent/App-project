// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.group.GroupRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * [GroupRepository] that only lists each user's groups, for screens that need to know which groups
 * the user belongs to. Set [groupsOf] (user id → groups) to change the lists; like the Firestore
 * listener, [getUserGroups] emits the current list first and again after each change. Set [failure]
 * to make the next emission fail, or [gate] to hold the emissions until it completes.
 * [joinGroupFromMap] answers [joinResult] and, like Firestore, adds the joined group to the user's
 * list on success. The other operations are not used and throw.
 */
class FakeUserGroupsRepository(groups: Map<String, List<CampaignGroup>> = emptyMap()) :
    GroupRepository {
  val groupsOf = MutableStateFlow(groups)

  /** When set, [getUserGroups] fails with it on its next emission. */
  var failure: Exception? = null

  /** When set, [getUserGroups] emits only once it completes. */
  var gate: CompletableDeferred<Unit>? = null

  override fun getUserGroups(userId: String): Flow<List<CampaignGroup>> = groupsOf.map { all ->
    gate?.await()
    failure?.let { throw it }
    all[userId].orEmpty()
  }

  override fun getNewGroupId(): String = error("Not used")

  override suspend fun createGroup(group: CampaignGroup): Result<Unit> = error("Not used")

  override suspend fun updateGroup(group: CampaignGroup): Result<Unit> = error("Not used")

  override suspend fun deleteGroup(groupId: String): Result<Unit> = error("Not used")

  override suspend fun getGroup(groupId: String): Result<CampaignGroup> = error("Not used")

  override suspend fun addUserToGroup(groupId: String, userId: String): Result<Unit> =
      error("Not used")

  override suspend fun removeUserFromGroup(groupId: String, userId: String): Result<Unit> =
      error("Not used")

  override fun getGroupFlow(groupId: String): Flow<CampaignGroup?> = groupsOf.map { groups ->
    groups.values.asSequence().flatten().firstOrNull { it.id == groupId }
  }

  override suspend fun createInvitation(groupId: String, gameMasterId: String): Result<String> =
      error("Not used")

  override suspend fun regenerateInvitation(groupId: String, gameMasterId: String): Result<String> =
      error("Not used")

  /** Result of the next joins; success by default. */
  var joinResult: Result<Unit> = Result.success(Unit)

  /** The (groupId, userId) of each join, in order. */
  val joinCalls = mutableListOf<Pair<String, String>>()

  /** When set, a join waits for it, so a test can look at the state while it runs. */
  var joinGate: CompletableDeferred<Unit>? = null

  override suspend fun setCoverImage(groupId: String, fileId: String): Result<Unit> =
      error("Not used")

  override suspend fun joinGroupFromMap(groupId: String, userId: String): Result<Unit> {
    joinCalls += groupId to userId
    joinGate?.await()
    // Like Firestore: once joined, the user's groups include this one.
    return joinResult.onSuccess {
      groupsOf.update { all ->
        all + (userId to (all[userId].orEmpty() + CampaignGroup(id = groupId)))
      }
    }
  }

  override suspend fun joinGroupWithCode(code: String, userId: String): Result<CampaignGroup> =
      error("Not used")
}
