// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.groups

import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.group.GroupRepository
import com.github.se.jdrnexus.model.group.TooManyDocumentsException
import com.github.se.jdrnexus.model.profile.UserProfile
import com.github.se.jdrnexus.utils.FakeConnectivityRepository
import com.github.se.jdrnexus.utils.FakeProfileRepository
import com.github.se.jdrnexus.utils.MainDispatcherRule
import com.github.se.jdrnexus.utils.NavigationGroupRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GroupManagementViewModelTest {
  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  private val gameMaster = AuthUser("gm", null, "Alice")
  private val group =
      CampaignGroup(
          id = "group",
          name = "The Sunken Crown",
          gameMasterId = "gm",
          participantIds = listOf("gm", "p1", "p2"),
      )
  private val groups = FakeGroupRepository(group)
  // No member has a saved profile unless a test adds one.
  private val profiles = FakeProfileRepository()

  private fun viewModel(
      user: AuthUser? = gameMaster,
      connectivity: FakeConnectivityRepository = FakeConnectivityRepository(),
  ) = GroupManagementViewModel(group.id, groups, FakeAuthRepository(user), profiles, connectivity)

  private fun profile(uid: String, username: String, pictureUrl: String = "") =
      UserProfile(userId = uid, username = username, pictureUrl = pictureUrl)

  private val GroupManagementViewModel.state
    get() = uiState.value

  @Test
  fun showsTheGameMasterThenThePlayersWithoutNamesWhenNoOneHasAProfile() = runTest {
    val viewModel = viewModel()
    assertTrue(viewModel.state.isLoading)
    advanceUntilIdle()

    assertEquals(
        listOf(
            GroupMember("gm", "Alice", "", isGameMaster = true),
            GroupMember("p1", null, "", isGameMaster = false),
            GroupMember("p2", null, "", isGameMaster = false),
        ),
        viewModel.state.members,
    )
    assertEquals("The Sunken Crown", viewModel.state.groupName)
    assertFalse(viewModel.state.isLoading)
    assertTrue(viewModel.state.canManage)
  }

  @Test
  fun aGameMasterWithoutAccountUsernameOrProfileHasNoName() = runTest {
    val viewModel = viewModel(AuthUser("gm", null, " "))
    advanceUntilIdle()

    assertNull(viewModel.state.members.first().name)
  }

  @Test
  fun aPlayerSeesTheirOwnAccountUsernameWhenNoOneHasAProfile() = runTest {
    val viewModel = viewModel(AuthUser("p1", null, "Bob"))
    advanceUntilIdle()

    assertEquals(listOf(null, "Bob", null), viewModel.state.members.map { it.name })
  }

  @Test
  fun aPlayerCannotManageTheGroup() = runTest {
    val viewModel = viewModel(AuthUser("p1", null, "Bob"))
    advanceUntilIdle()

    viewModel.removeMember("p2")
    viewModel.deleteGroup()
    advanceUntilIdle()

    assertFalse(viewModel.state.canManage)
    assertEquals("gm", viewModel.state.members.first().uid)
    assertEquals(emptyList<String>(), groups.removed)
    assertEquals(0, groups.deleteCalls)
  }

  @Test
  fun aSignedOutUserCanNeitherManageNorLeave() = runTest {
    val viewModel = viewModel(user = null)
    advanceUntilIdle()

    viewModel.leaveGroup()
    advanceUntilIdle()

    assertFalse(viewModel.state.canManage)
    assertFalse(viewModel.state.canLeave)
    assertEquals(emptyList<String>(), groups.removed)
  }

  @Test
  fun theListFollowsTheGroup() = runTest {
    val viewModel = viewModel()
    advanceUntilIdle()

    groups.group.value = group.copy(participantIds = listOf("gm", "p3"))
    advanceUntilIdle()

    assertEquals(listOf("gm", "p3"), viewModel.state.members.map { it.uid })
  }

  @Test
  fun removeMemberRemovesThePlayer() = runTest {
    val viewModel = viewModel()
    advanceUntilIdle()

    viewModel.removeMember("p1")
    advanceUntilIdle()

    assertEquals(listOf("p1"), groups.removed)
    assertEquals(listOf("gm", "p2"), viewModel.state.members.map { it.uid })
    assertFalse(viewModel.state.isWorking)
    assertNull(viewModel.state.error)
  }

  @Test
  fun removeMemberIgnoresTheGameMasterAndUnknownIds() = runTest {
    val viewModel = viewModel()
    advanceUntilIdle()

    viewModel.removeMember("gm")
    viewModel.removeMember("stranger")
    advanceUntilIdle()

    assertEquals(emptyList<String>(), groups.removed)
  }

  @Test
  fun actionsAreIgnoredWhileOneRuns() = runTest {
    val viewModel = viewModel()
    advanceUntilIdle()
    val gate = CompletableDeferred<Unit>()
    groups.gate = gate

    viewModel.removeMember("p1")
    viewModel.removeMember("p2")
    viewModel.deleteGroup()
    runCurrent()

    assertTrue(viewModel.state.isWorking)
    assertEquals(listOf("p1"), groups.removed)
    assertEquals(0, groups.deleteCalls)
    gate.complete(Unit)
    advanceUntilIdle()
    assertFalse(viewModel.state.isWorking)
  }

  @Test
  fun aFailedRemovalReportsAnErrorAndCanBeRetried() = runTest {
    val viewModel = viewModel()
    advanceUntilIdle()
    groups.nextResult = Result.failure(Exception("offline"))

    viewModel.removeMember("p1")
    advanceUntilIdle()

    assertEquals(GroupManagementError.REMOVE_FAILED, viewModel.state.error)
    assertFalse(viewModel.state.isWorking)
    assertEquals(listOf("gm", "p1", "p2"), viewModel.state.members.map { it.uid })

    groups.nextResult = Result.success(Unit)
    viewModel.removeMember("p1")
    advanceUntilIdle()

    assertNull(viewModel.state.error)
    assertEquals(listOf("gm", "p2"), viewModel.state.members.map { it.uid })
  }

  @Test
  fun deleteGroupMarksTheGroupDeleted() = runTest {
    val viewModel = viewModel()
    advanceUntilIdle()

    viewModel.deleteGroup()
    advanceUntilIdle()

    assertEquals(1, groups.deleteCalls)
    assertTrue(viewModel.state.isGroupDeleted)
  }

  @Test
  fun aFailedDeletionReportsAnErrorAndKeepsTheGroup() = runTest {
    val viewModel = viewModel()
    advanceUntilIdle()
    groups.nextResult = Result.failure(Exception("denied"))

    viewModel.deleteGroup()
    advanceUntilIdle()

    assertEquals(GroupManagementError.DELETE_FAILED, viewModel.state.error)
    assertFalse(viewModel.state.isGroupDeleted)
  }

  @Test
  fun aPlayerLeavesTheGroup() = runTest {
    val viewModel = viewModel(AuthUser("p1", null, "Bob"))
    advanceUntilIdle()
    assertTrue(viewModel.state.canLeave)

    viewModel.leaveGroup()
    advanceUntilIdle()

    assertEquals(listOf("p1"), groups.removed)
    assertTrue(viewModel.state.hasLeft)
  }

  @Test
  fun theGameMasterCannotLeave() = runTest {
    val viewModel = viewModel()
    advanceUntilIdle()

    viewModel.leaveGroup()
    advanceUntilIdle()

    assertFalse(viewModel.state.canLeave)
    assertEquals(emptyList<String>(), groups.removed)
    assertFalse(viewModel.state.hasLeft)
  }

  @Test
  fun anOfflineLeaveMakesNoRequestAndKeepsThePlayer() = runTest {
    val viewModel =
        viewModel(AuthUser("p1", null, "Bob"), FakeConnectivityRepository(isOnline = false))
    advanceUntilIdle()

    viewModel.leaveGroup()
    advanceUntilIdle()

    assertEquals(emptyList<String>(), groups.removed)
    assertEquals(GroupManagementError.NEEDS_CONNECTION, viewModel.state.error)
    assertFalse(viewModel.state.isWorking)
    assertFalse(viewModel.state.hasLeft)
  }

  @Test
  fun aLeaveWrittenLocallyBeforeTheConnectionDropsStillLeaves() = runTest {
    val connectivity = FakeConnectivityRepository(isOnline = true)
    val viewModel = viewModel(AuthUser("p1", null, "Bob"), connectivity)
    advanceUntilIdle()
    groups.gate = CompletableDeferred()
    viewModel.leaveGroup()
    runCurrent()

    // Firestore's local cache already shows the group without the player, then the server
    // never answers: Firestore sends the write once the connection is back.
    groups.group.value = group.copy(participantIds = listOf("gm", "p2"))
    connectivity.online.value = false
    runCurrent()

    assertEquals(GroupManagementError.FINISHES_ONLINE, viewModel.state.error)
    assertTrue(viewModel.state.hasLeft)
  }

  @Test
  fun aLeaveRefusedByTheServerAfterTheLocalWriteKeepsThePlayer() = runTest {
    val viewModel = viewModel(AuthUser("p1", null, "Bob"))
    advanceUntilIdle()
    groups.gate = CompletableDeferred()
    groups.nextResult = Result.failure(Exception("denied"))
    viewModel.leaveGroup()
    runCurrent()

    // Like Firestore: the local cache shows the group without the player at once, then the server
    // refuses the write and the cache puts the player back.
    groups.group.value = group.copy(participantIds = listOf("gm", "p2"))
    runCurrent()
    groups.group.value = group
    groups.gate?.complete(Unit)
    advanceUntilIdle()

    assertEquals(GroupManagementError.LEAVE_FAILED, viewModel.state.error)
    assertFalse(viewModel.state.hasLeft)
    assertTrue(viewModel.state.canLeave)
  }

  @Test
  fun aFailedLeaveReportsAnErrorAndKeepsThePlayer() = runTest {
    val viewModel = viewModel(AuthUser("p1", null, "Bob"))
    advanceUntilIdle()
    groups.nextResult = Result.failure(Exception("denied"))

    viewModel.leaveGroup()
    advanceUntilIdle()

    assertEquals(GroupManagementError.LEAVE_FAILED, viewModel.state.error)
    assertFalse(viewModel.state.hasLeft)
    assertTrue(viewModel.state.canLeave)
  }

  @Test
  fun aRemovalRefusedForTooManyDocumentsReportsItsOwnError() = runTest {
    val viewModel = viewModel()
    advanceUntilIdle()
    groups.nextResult = Result.failure(TooManyDocumentsException())

    viewModel.removeMember("p1")
    advanceUntilIdle()

    assertEquals(GroupManagementError.TOO_MANY_DOCUMENTS, viewModel.state.error)
    assertFalse(viewModel.state.isWorking)
    assertEquals(listOf("gm", "p1", "p2"), viewModel.state.members.map { it.uid })
  }

  @Test
  fun aDeletionRefusedForTooManyDocumentsReportsItsOwnError() = runTest {
    val viewModel = viewModel()
    advanceUntilIdle()
    groups.nextResult = Result.failure(TooManyDocumentsException())

    viewModel.deleteGroup()
    advanceUntilIdle()

    assertEquals(GroupManagementError.TOO_MANY_DOCUMENTS, viewModel.state.error)
    assertFalse(viewModel.state.isWorking)
    assertFalse(viewModel.state.isGroupDeleted)
  }

  @Test
  fun anOfflineRemovalMakesNoRequestAndReportsTheMissingConnection() = runTest {
    val viewModel = viewModel(connectivity = FakeConnectivityRepository(isOnline = false))
    advanceUntilIdle()

    viewModel.removeMember("p1")
    advanceUntilIdle()

    assertEquals(emptyList<String>(), groups.removed)
    assertEquals(GroupManagementError.NEEDS_CONNECTION, viewModel.state.error)
    assertFalse(viewModel.state.isWorking)
    assertEquals(listOf("gm", "p1", "p2"), viewModel.state.members.map { it.uid })
  }

  @Test
  fun anOfflineDeletionMakesNoRequestAndKeepsTheGroup() = runTest {
    val viewModel = viewModel(connectivity = FakeConnectivityRepository(isOnline = false))
    advanceUntilIdle()

    viewModel.deleteGroup()
    advanceUntilIdle()

    assertEquals(0, groups.deleteCalls)
    assertEquals(GroupManagementError.NEEDS_CONNECTION, viewModel.state.error)
    assertFalse(viewModel.state.isWorking)
    assertFalse(viewModel.state.isGroupDeleted)
  }

  @Test
  fun losingTheConnectionDuringADeletionStopsItInsteadOfWorkingForever() = runTest {
    val connectivity = FakeConnectivityRepository(isOnline = true)
    val viewModel = viewModel(connectivity = connectivity)
    advanceUntilIdle()
    // Offline, Firestore never answers: the deletion would wait forever.
    groups.gate = CompletableDeferred()
    viewModel.deleteGroup()
    runCurrent()
    assertTrue(viewModel.state.isWorking)

    connectivity.online.value = false
    runCurrent()

    assertEquals(1, groups.deleteCalls)
    assertFalse(viewModel.state.isWorking)
    assertEquals(GroupManagementError.NEEDS_CONNECTION, viewModel.state.error)
    assertFalse(viewModel.state.isGroupDeleted)
  }

  @Test
  fun losingTheConnectionAfterARemovalIsSavedOnTheDeviceSaysItWillFinishOnline() = runTest {
    val connectivity = FakeConnectivityRepository(isOnline = true)
    val viewModel = viewModel(connectivity = connectivity)
    advanceUntilIdle()
    groups.savesOnDeviceFirst = true
    groups.gate = CompletableDeferred()
    viewModel.removeMember("p1")
    runCurrent()

    connectivity.online.value = false
    runCurrent()

    assertEquals(GroupManagementError.FINISHES_ONLINE, viewModel.state.error)
    assertFalse(viewModel.state.isWorking)
    assertEquals(listOf("gm", "p2"), viewModel.state.members.map { it.uid })
  }

  @Test
  fun losingTheConnectionBeforeARemovalIsSavedSaysTheConnectionWasLost() = runTest {
    val connectivity = FakeConnectivityRepository(isOnline = true)
    val viewModel = viewModel(connectivity = connectivity)
    advanceUntilIdle()
    // The removal still waits for the server before anything changes, like its first read.
    groups.gate = CompletableDeferred()
    viewModel.removeMember("p1")
    runCurrent()

    connectivity.online.value = false
    runCurrent()

    assertEquals(GroupManagementError.NEEDS_CONNECTION, viewModel.state.error)
    assertEquals(listOf("gm", "p1", "p2"), viewModel.state.members.map { it.uid })
  }

  @Test
  fun losingTheConnectionAfterADeletionIsSavedOnTheDeviceSaysItWillFinishOnline() = runTest {
    val connectivity = FakeConnectivityRepository(isOnline = true)
    val viewModel = viewModel(connectivity = connectivity)
    advanceUntilIdle()
    groups.savesOnDeviceFirst = true
    groups.gate = CompletableDeferred()
    viewModel.deleteGroup()
    runCurrent()

    connectivity.online.value = false
    runCurrent()

    assertEquals(GroupManagementError.FINISHES_ONLINE, viewModel.state.error)
    assertTrue(viewModel.state.isGroupDeleted)
  }

  @Test
  fun isOnlineFollowsTheConnection() = runTest {
    val connectivity = FakeConnectivityRepository(isOnline = true)
    val viewModel = viewModel(connectivity = connectivity)
    backgroundScope.launch { viewModel.isOnline.collect {} }
    runCurrent()
    assertTrue(viewModel.isOnline.value)

    connectivity.online.value = false
    runCurrent()

    assertFalse(viewModel.isOnline.value)
  }

  @Test
  fun aGroupDeletedElsewhereIsReportedAsDeleted() = runTest {
    val viewModel = viewModel()
    advanceUntilIdle()

    groups.group.value = null
    advanceUntilIdle()

    assertTrue(viewModel.state.isGroupDeleted)
  }

  @Test
  fun aLoadFailureIsReported() = runTest {
    groups.loadError = Exception("permission denied")
    val viewModel = viewModel()
    advanceUntilIdle()

    assertEquals(GroupManagementError.LOAD_FAILED, viewModel.state.error)
    assertFalse(viewModel.state.isLoading)
  }

  @Test
  fun retryAfterALoadFailureFollowsTheGroupAgain() = runTest {
    groups.loadError = Exception("permission denied")
    val viewModel = viewModel()
    advanceUntilIdle()
    groups.loadError = null

    viewModel.retry()
    assertTrue(viewModel.state.isLoading)
    advanceUntilIdle()

    assertNull(viewModel.state.error)
    assertEquals(listOf("gm", "p1", "p2"), viewModel.state.members.map { it.uid })
    groups.group.value = group.copy(participantIds = listOf("gm", "p3"))
    advanceUntilIdle()
    assertEquals(listOf("gm", "p3"), viewModel.state.members.map { it.uid })
  }

  @Test
  fun retryIsIgnoredWhileTheGroupIsFollowed() = runTest {
    val viewModel = viewModel()
    advanceUntilIdle()

    viewModel.retry()
    advanceUntilIdle()

    assertEquals(1, groups.flowCalls)
  }

  // ========================================== profiles (#329)

  @Test
  fun membersAreNamedAndPicturedByTheirProfile() = runTest {
    profiles.savedProfiles =
        mapOf(
            "gm" to profile("gm", "Alice the Bold", "https://example.com/gm.png"),
            "p1" to profile("p1", "Bob"),
        )
    val viewModel = viewModel()
    advanceUntilIdle()

    assertEquals(
        listOf(
            GroupMember("gm", "Alice the Bold", "https://example.com/gm.png", isGameMaster = true),
            GroupMember("p1", "Bob", "", isGameMaster = false),
            GroupMember("p2", null, "", isGameMaster = false),
        ),
        viewModel.state.members,
    )
    assertEquals(listOf(listOf("gm", "p1", "p2")), profiles.getProfilesRequests)
  }

  @Test
  fun aFailedProfileReadLeavesTheOthersWithoutANameAndShowsNoError() = runTest {
    profiles.profilesError = Exception("permission denied")
    val viewModel = viewModel()
    advanceUntilIdle()

    assertEquals(listOf("Alice", null, null), viewModel.state.members.map { it.name })
    assertNull(viewModel.state.error)
    assertFalse(viewModel.state.isLoading)
  }

  @Test
  fun staysLoadingUntilTheProfilesAreRead() = runTest {
    val gate = CompletableDeferred<Unit>()
    profiles.gate = gate
    profiles.savedProfiles = mapOf("p1" to profile("p1", "Bob"))
    val viewModel = viewModel()
    runCurrent()

    assertTrue(viewModel.state.isLoading)
    gate.complete(Unit)
    advanceUntilIdle()

    assertFalse(viewModel.state.isLoading)
    assertEquals("Bob", viewModel.state.members[1].name)
  }

  @Test
  fun onlyTheProfilesOfNewMembersAreReadWhenTheGroupChanges() = runTest {
    profiles.savedProfiles =
        mapOf(
            "gm" to profile("gm", "Alice the Bold"),
            "p1" to profile("p1", "Bob"),
            "p2" to profile("p2", "Dan"),
            "p3" to profile("p3", "Cleo"),
        )
    val viewModel = viewModel()
    advanceUntilIdle()

    groups.group.value = group.copy(participantIds = listOf("gm", "p1", "p2", "p3"))
    advanceUntilIdle()
    groups.group.value = group.copy(participantIds = listOf("gm", "p3"))
    advanceUntilIdle()

    // A profile found is not read again: only p3 at the first change, nobody at the second.
    assertEquals(listOf(listOf("gm", "p1", "p2"), listOf("p3")), profiles.getProfilesRequests)
    assertEquals(listOf("Alice the Bold", "Cleo"), viewModel.state.members.map { it.name })
  }

  @Test
  fun anUnreadableProfileHidesOnlyThatNameAndIsReadAgainAtTheNextChange() = runTest {
    profiles.savedProfiles =
        mapOf(
            "gm" to profile("gm", "Alice the Bold"),
            "p1" to profile("p1", "Bob"),
            "p2" to profile("p2", "Dan"),
        )
    profiles.unreadableProfileIds = setOf("p2")
    val viewModel = viewModel()
    advanceUntilIdle()

    assertEquals(listOf("Alice the Bold", "Bob", null), viewModel.state.members.map { it.name })
    assertNull(viewModel.state.error)
    assertFalse(viewModel.state.isLoading)

    profiles.unreadableProfileIds = emptySet()
    groups.group.value = group.copy(participantIds = listOf("gm", "p1", "p2", "p3"))
    advanceUntilIdle()

    // p2 could not be read before, and p3 is new: both are read at this change.
    assertEquals(listOf(listOf("gm", "p1", "p2"), listOf("p2", "p3")), profiles.getProfilesRequests)
    assertEquals(
        listOf("Alice the Bold", "Bob", "Dan", null),
        viewModel.state.members.map { it.name },
    )
  }

  @Test
  fun profilesThatFailedAreReadAgainAtTheNextChange() = runTest {
    profiles.profilesError = Exception("offline")
    profiles.savedProfiles = mapOf("p1" to profile("p1", "Bob"))
    val viewModel = viewModel()
    advanceUntilIdle()

    profiles.profilesError = null
    groups.group.value = group.copy(participantIds = listOf("gm", "p1"))
    advanceUntilIdle()

    assertEquals(listOf(listOf("gm", "p1", "p2"), listOf("gm", "p1")), profiles.getProfilesRequests)
    assertEquals(listOf("Alice", "Bob"), viewModel.state.members.map { it.name })
  }

  @Test
  fun theSignedInUsersProfileNameComesBeforeTheirAccountName() = runTest {
    profiles.savedProfiles = mapOf("p1" to profile("p1", "Bob the Brave"))
    val viewModel = viewModel(AuthUser("p1", null, "Bob"))
    advanceUntilIdle()

    assertEquals("Bob the Brave", viewModel.state.members[1].name)
  }

  // ========================================== description

  @Test
  fun theGameMasterEditsTheDescriptionStartingFromTheCurrentOne() = runTest {
    groups.group.value = group.copy(description = "Old")
    val viewModel = viewModel()
    advanceUntilIdle()

    viewModel.openDescriptionEditor()
    assertEquals("Old", viewModel.state.descriptionDraft)
    viewModel.onDescriptionChange("  New  ")
    viewModel.saveDescription()
    advanceUntilIdle()

    assertEquals(listOf(group.copy(description = "New")), groups.updated)
    assertNull(viewModel.state.descriptionDraft)
    assertFalse(viewModel.state.isWorking)
    assertNull(viewModel.state.error)
  }

  @Test
  fun aFailedSaveKeepsTheDialogAndTheTextThenCancelClearsTheError() = runTest {
    val viewModel = viewModel()
    advanceUntilIdle()
    groups.nextResult = Result.failure(Exception("offline"))

    viewModel.openDescriptionEditor()
    viewModel.onDescriptionChange("New")
    viewModel.saveDescription()
    advanceUntilIdle()

    assertEquals("New", viewModel.state.descriptionDraft)
    assertEquals(GroupManagementError.EDIT_FAILED, viewModel.state.error)
    assertFalse(viewModel.state.isWorking)

    viewModel.closeDescriptionEditor()

    assertNull(viewModel.state.descriptionDraft)
    assertNull(viewModel.state.error)
  }

  @Test
  fun whileSavingTheDialogCannotCloseAndASecondSaveIsIgnored() = runTest {
    val gate = CompletableDeferred<Unit>()
    groups.gate = gate
    val viewModel = viewModel()
    advanceUntilIdle()

    viewModel.openDescriptionEditor()
    viewModel.onDescriptionChange("New")
    viewModel.saveDescription()
    viewModel.saveDescription()
    runCurrent()
    viewModel.closeDescriptionEditor()

    assertTrue(viewModel.state.isWorking)
    assertEquals("New", viewModel.state.descriptionDraft)
    gate.complete(Unit)
    advanceUntilIdle()

    assertEquals(1, groups.updated.size)
    assertNull(viewModel.state.descriptionDraft)
  }

  @Test
  fun theDraftStopsAtTheMaximumLength() = runTest {
    val viewModel = viewModel()
    advanceUntilIdle()

    viewModel.openDescriptionEditor()
    viewModel.onDescriptionChange("a".repeat(CampaignGroup.MAX_DESCRIPTION_LENGTH + 1))

    assertEquals("a".repeat(CampaignGroup.MAX_DESCRIPTION_LENGTH), viewModel.state.descriptionDraft)
  }

  @Test
  fun theEditorDoesNotOpenWhileARemovalRuns() = runTest {
    val gate = CompletableDeferred<Unit>()
    groups.gate = gate
    val viewModel = viewModel()
    advanceUntilIdle()

    viewModel.removeMember("p1")
    runCurrent()
    viewModel.openDescriptionEditor()

    assertTrue(viewModel.state.isWorking)
    assertNull(viewModel.state.descriptionDraft)
    gate.complete(Unit)
    advanceUntilIdle()
  }

  @Test
  fun closingTheEditorKeepsALostConnectionError() = runTest {
    val connectivity = FakeConnectivityRepository()
    // Never released: the save hangs, as a Firestore request does offline.
    groups.gate = CompletableDeferred()
    val viewModel = viewModel(connectivity = connectivity)
    advanceUntilIdle()
    viewModel.openDescriptionEditor()
    viewModel.saveDescription()
    runCurrent()
    connectivity.online.value = false
    advanceUntilIdle()
    assertEquals(GroupManagementError.NEEDS_CONNECTION, viewModel.state.error)

    viewModel.closeDescriptionEditor()

    assertNull(viewModel.state.descriptionDraft)
    assertEquals(GroupManagementError.NEEDS_CONNECTION, viewModel.state.error)
  }

  @Test
  fun aPlayerCannotEditTheDescription() = runTest {
    val viewModel = viewModel(AuthUser("p1", null, "Bob"))
    advanceUntilIdle()

    viewModel.openDescriptionEditor()
    viewModel.onDescriptionChange("Ours now.")
    viewModel.saveDescription()
    advanceUntilIdle()

    assertNull(viewModel.state.descriptionDraft)
    assertEquals(emptyList<CampaignGroup>(), groups.updated)
  }

  /**
   * Holds one group in memory and changes it like Firestore does: a removal, a deletion or an
   * update that succeeds changes [group], and an update, like `GroupRepositoryFirestore`, writes
   * only the name and description. Methods the screen does not use are delegated to the shared
   * fake.
   */
  private class FakeGroupRepository(initial: CampaignGroup) :
      GroupRepository by NavigationGroupRepository(initial) {
    val group = MutableStateFlow<CampaignGroup?>(initial)
    val removed = mutableListOf<String>()
    val updated = mutableListOf<CampaignGroup>()
    var deleteCalls = 0
    var loadError: Exception? = null
    var nextResult: Result<Unit> = Result.success(Unit)
    /** When set, each removal, deletion or update waits for it before returning. */
    var gate: CompletableDeferred<Unit>? = null
    /**
     * When true, a removal or a deletion changes [group] before waiting for [gate], as a Firestore
     * batch is applied on the device before the server answers.
     */
    var savesOnDeviceFirst = false

    /** How many times the group was subscribed to, each like a new Firestore listener. */
    var flowCalls = 0

    override fun getGroupFlow(groupId: String): Flow<CampaignGroup?> {
      flowCalls++
      return loadError?.let { error -> flow { throw error } } ?: group
    }

    override suspend fun removeUserFromGroup(groupId: String, userId: String): Result<Unit> {
      removed += userId
      return finish(savedOnDeviceFirst = savesOnDeviceFirst) {
        group.value = group.value?.let { it.copy(participantIds = it.participantIds - userId) }
      }
    }

    override suspend fun updateGroup(group: CampaignGroup): Result<Unit> {
      updated += group
      return finish {
        this.group.value =
            this.group.value?.copy(name = group.name, description = group.description)
      }
    }

    override suspend fun deleteGroup(groupId: String): Result<Unit> {
      deleteCalls++
      return finish(savedOnDeviceFirst = savesOnDeviceFirst) { group.value = null }
    }

    private suspend fun finish(
        savedOnDeviceFirst: Boolean = false,
        onSuccess: () -> Unit,
    ): Result<Unit> {
      if (savedOnDeviceFirst) onSuccess()
      gate?.await()
      return nextResult.onSuccess { if (!savedOnDeviceFirst) onSuccess() }
    }
  }

  private class FakeAuthRepository(user: AuthUser?) : AuthRepository {
    override val authState = MutableStateFlow(user)

    override suspend fun signUpWithEmail(email: String, password: String, username: String) =
        error("Not used")

    override suspend fun signInWithEmail(email: String, password: String) = error("Not used")

    override suspend fun signInWithGoogle(idToken: String) = error("Not used")

    override suspend fun signOut() = error("Not used")
  }
}
