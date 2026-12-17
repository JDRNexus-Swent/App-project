// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: OpenAI Codex
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.campaigns

import androidx.lifecycle.ViewModelStore
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthResult
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.group.GroupRepository
import com.github.se.jdrnexus.model.group.InvitationError
import com.github.se.jdrnexus.model.group.InvitationException
import com.github.se.jdrnexus.model.group.RecentGroupsRepository
import com.github.se.jdrnexus.model.image.ImageError
import com.github.se.jdrnexus.model.notification.Notification
import com.github.se.jdrnexus.model.notification.NotificationType
import com.github.se.jdrnexus.model.plannedSession.PlannedSession
import com.github.se.jdrnexus.model.plannedSession.PlannedSessionError
import com.github.se.jdrnexus.model.plannedSession.PlannedSessionRepository
import com.github.se.jdrnexus.model.profile.UserProfile
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.ui.home.UpcomingSessionsState
import com.github.se.jdrnexus.ui.home.toUpcomingSessionsState
import com.github.se.jdrnexus.utils.FakeConnectivityRepository
import com.github.se.jdrnexus.utils.FakeImageRepository
import com.github.se.jdrnexus.utils.FakeNotificationRepository
import com.github.se.jdrnexus.utils.FakePlannedSessionRepository
import com.github.se.jdrnexus.utils.FakeProfileRepository
import com.github.se.jdrnexus.utils.FakeRecentGroupsRepository
import com.github.se.jdrnexus.utils.GroupFilesWorkspaceRepository
import com.github.se.jdrnexus.utils.MainDispatcherRule
import com.github.se.jdrnexus.utils.downloadUrlOf
import com.github.se.jdrnexus.utils.groupFile
import com.github.se.jdrnexus.utils.plannedSession
import java.time.LocalDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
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
class GameManagementViewModelTest {
  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  private fun createViewModel(
      groupRepository: GroupRepository,
      authRepository: AuthRepository,
      connectivity: FakeConnectivityRepository = FakeConnectivityRepository(),
      sessions: PlannedSessionRepository = FakePlannedSessionRepository(),
      notifications: FakeNotificationRepository = FakeNotificationRepository(),
      profiles: FakeProfileRepository = FakeProfileRepository(savedProfile = NO_PROFILE),
      recent: RecentGroupsRepository = FakeRecentGroupsRepository(),
      workspace: GroupFilesWorkspaceRepository = GroupFilesWorkspaceRepository(),
      images: FakeImageRepository = FakeImageRepository(),
  ) =
      GameManagementViewModel(
          groupRepository,
          authRepository,
          connectivity,
          sessions,
          notifications,
          profiles,
          recent,
          workspace,
          images,
      )

  // ===================================
  // ==========================================
  // COVERS
  // ==========================================

  private fun image(id: String, groupId: String = "a", isHidden: Boolean = false) =
      groupFile(
          id,
          groupId,
          type = DocumentType.IMAGE,
          isHidden = isHidden,
          content = "images/owner/$id",
      )

  private fun coveredGroup(id: String = "a", cover: String = "img") =
      CampaignGroup(id = id, gameMasterId = GM.uid, coverImageId = cover)

  @Test
  fun aGroupWhoseCoverIsVisibleGetsItsLink() = runTest {
    val workspace = GroupFilesWorkspaceRepository(listOf(image("img")))
    val viewModel =
        createViewModel(
            FakeGroupRepository { flowOf(listOf(coveredGroup())) },
            FakeAuthRepository(GM),
            workspace = workspace,
        )
    advanceUntilIdle()

    assertEquals(mapOf("a" to downloadUrlOf(image("img"))), viewModel.uiState.value.coverUrls)
  }

  @Test
  fun aCoverThatIsNotAnImageShowsNothing() = runTest {
    val images = FakeImageRepository()
    val lore = groupFile("img", "a", type = DocumentType.TEXT)
    val viewModel =
        createViewModel(
            FakeGroupRepository { flowOf(listOf(coveredGroup())) },
            FakeAuthRepository(GM),
            workspace = GroupFilesWorkspaceRepository(listOf(lore)),
            images = images,
        )
    advanceUntilIdle()

    assertEquals(emptyMap<String, String>(), viewModel.uiState.value.coverUrls)
    assertTrue(images.downloadRequests.isEmpty())
  }

  @Test
  fun aGroupWithoutCoverHasNoLinkAndNothingIsRead() = runTest {
    val images = FakeImageRepository()
    val viewModel =
        createViewModel(
            FakeGroupRepository { flowOf(listOf(CampaignGroup(id = "a", gameMasterId = GM.uid))) },
            FakeAuthRepository(GM),
            images = images,
        )
    advanceUntilIdle()

    assertEquals(emptyMap<String, String>(), viewModel.uiState.value.coverUrls)
    assertTrue(images.downloadRequests.isEmpty())
  }

  @Test
  fun aCoverHiddenRemovedOrDeletedWhileFollowedDisappears() = runTest {
    val workspace = GroupFilesWorkspaceRepository(listOf(image("img")))
    val viewModel =
        createViewModel(
            FakeGroupRepository { flowOf(listOf(coveredGroup())) },
            FakeAuthRepository(GM),
            workspace = workspace,
        )
    advanceUntilIdle()
    assertEquals(setOf("a"), viewModel.uiState.value.coverUrls.keys)

    workspace.files.value = listOf(image("img", isHidden = true))
    advanceUntilIdle()
    assertEquals(emptyMap<String, String>(), viewModel.uiState.value.coverUrls)

    workspace.files.value = listOf(image("img"))
    advanceUntilIdle()
    assertEquals(setOf("a"), viewModel.uiState.value.coverUrls.keys)

    // Removed from the group: it is now only in another group.
    workspace.files.value = listOf(image("img", groupId = "b"))
    advanceUntilIdle()
    assertEquals(emptyMap<String, String>(), viewModel.uiState.value.coverUrls)

    workspace.files.value = listOf(image("img"))
    advanceUntilIdle()
    workspace.files.value = emptyList()
    advanceUntilIdle()
    assertEquals(emptyMap<String, String>(), viewModel.uiState.value.coverUrls)
  }

  @Test
  fun aRefusedReadShowsNoCoverAndTheGroupsStillLoad() = runTest {
    val workspace = GroupFilesWorkspaceRepository(listOf(image("img")))
    workspace.failure = IllegalStateException("PERMISSION_DENIED")
    val viewModel =
        createViewModel(
            FakeGroupRepository { flowOf(listOf(coveredGroup())) },
            FakeAuthRepository(GM),
            workspace = workspace,
        )
    advanceUntilIdle()

    assertEquals(emptyMap<String, String>(), viewModel.uiState.value.coverUrls)
    assertEquals(GroupLoadState.Success, viewModel.uiState.value.loadState)
  }

  @Test
  fun aLinkThatFailsShowsNoCover() = runTest {
    val workspace = GroupFilesWorkspaceRepository(listOf(image("img")))
    val images = FakeImageRepository(downloadFailure = ImageError.NETWORK)
    val viewModel =
        createViewModel(
            FakeGroupRepository { flowOf(listOf(coveredGroup())) },
            FakeAuthRepository(GM),
            workspace = workspace,
            images = images,
        )
    advanceUntilIdle()
    assertEquals(emptyMap<String, String>(), viewModel.uiState.value.coverUrls)
  }

  @Test
  fun changingOrRemovingTheCoverUpdatesTheLinkAtOnce() = runTest {
    val groups = MutableStateFlow(listOf(coveredGroup(cover = "img")))
    val workspace = GroupFilesWorkspaceRepository(listOf(image("img"), image("other")))
    val images = FakeImageRepository()
    val viewModel =
        createViewModel(
            FakeGroupRepository { groups },
            FakeAuthRepository(GM),
            workspace = workspace,
            images = images,
        )
    advanceUntilIdle()

    // While the new cover's link is read, the old one is no longer shown.
    images.downloadGate = CompletableDeferred()
    groups.value = listOf(coveredGroup(cover = "other"))
    runCurrent()
    assertEquals(emptyMap<String, String>(), viewModel.uiState.value.coverUrls)
    images.downloadGate?.complete(Unit)
    advanceUntilIdle()
    assertEquals(mapOf("a" to downloadUrlOf(image("other"))), viewModel.uiState.value.coverUrls)

    groups.value = listOf(coveredGroup(cover = ""))
    advanceUntilIdle()
    assertEquals(emptyMap<String, String>(), viewModel.uiState.value.coverUrls)
  }

  // ==========================================
  // NEXT SESSIONS
  // ==========================================

  private val sessionClock = { LocalDateTime.of(2026, 12, 1, 12, 0) }

  @Test
  fun nextSessionsFollowTheUsersGroups() = runTest {
    val groups =
        MutableStateFlow(
            listOf(
                CampaignGroup(id = "a", gameMasterId = GM.uid),
                CampaignGroup(id = "b", gameMasterId = GM.uid),
            )
        )
    val sessions = FakePlannedSessionRepository(now = sessionClock)
    sessions.saveNextSession(plannedSession("a"))
    val viewModel =
        createViewModel(FakeGroupRepository { groups }, FakeAuthRepository(GM), sessions = sessions)
    advanceUntilIdle()

    assertEquals(mapOf("a" to plannedSession("a")), viewModel.uiState.value.nextSessions)

    sessions.saveNextSession(plannedSession("b"))
    advanceUntilIdle()

    assertEquals(
        mapOf("a" to plannedSession("a"), "b" to plannedSession("b")),
        viewModel.uiState.value.nextSessions,
    )
  }

  @Test
  fun sessionFailureKeepsTheGroupsAndClearsTheSessions() = runTest {
    val groups = listOf(CampaignGroup(id = "a", gameMasterId = GM.uid))
    val sessions = FakePlannedSessionRepository(now = sessionClock)
    sessions.saveNextSession(plannedSession("a"))
    val viewModel =
        createViewModel(
            FakeGroupRepository { flowOf(groups) },
            FakeAuthRepository(GM),
            sessions = sessions,
        )
    advanceUntilIdle()
    assertEquals(setOf("a"), viewModel.uiState.value.nextSessions.keys)

    sessions.observeFailure = PlannedSessionError.PERMISSION_DENIED
    // Makes the flow emit, and fail.
    sessions.saveNextSession(plannedSession("a").copy(freeSeats = 1))
    advanceUntilIdle()

    assertEquals(emptyMap<String, PlannedSession>(), viewModel.uiState.value.nextSessions)
    assertEquals(listOf("a"), viewModel.uiState.value.groups.map { it.group.id })
    assertEquals(GroupLoadState.Success, viewModel.uiState.value.loadState)
  }

  @Test
  fun sessionsComeBackWhenTheGroupsChangeAfterAFailure() = runTest {
    // The user is removed from "b": its listener is refused, then the group list drops "b".
    val groups =
        MutableStateFlow(
            listOf(
                CampaignGroup(id = "a", gameMasterId = GM.uid),
                CampaignGroup(id = "b", gameMasterId = GM.uid),
            )
        )
    val sessions = FakePlannedSessionRepository(now = sessionClock)
    sessions.saveNextSession(plannedSession("a"))
    val viewModel =
        createViewModel(FakeGroupRepository { groups }, FakeAuthRepository(GM), sessions = sessions)
    advanceUntilIdle()
    sessions.observeFailure = PlannedSessionError.PERMISSION_DENIED
    sessions.saveNextSession(plannedSession("b"))
    advanceUntilIdle()
    assertEquals(emptyMap<String, PlannedSession>(), viewModel.uiState.value.nextSessions)

    sessions.observeFailure = null
    groups.value = listOf(CampaignGroup(id = "a", gameMasterId = GM.uid))
    advanceUntilIdle()

    assertEquals(mapOf("a" to plannedSession("a")), viewModel.uiState.value.nextSessions)
  }

  @Test
  fun nextSessionsAreNotLoadedUntilTheFirstSessionsEmission() = runTest {
    val sessions = GatedSessions(FakePlannedSessionRepository(now = sessionClock))
    val viewModel =
        createViewModel(
            FakeGroupRepository { flowOf(listOf(GM_GROUP)) },
            FakeAuthRepository(GM),
            sessions = sessions,
        )
    runCurrent()

    // The groups are listed while the sessions listener has not answered yet.
    assertEquals(GroupLoadState.Success, viewModel.uiState.value.loadState)
    assertFalse(viewModel.uiState.value.nextSessionsLoaded)

    sessions.gate.complete(Unit)
    runCurrent()

    assertTrue(viewModel.uiState.value.nextSessionsLoaded)
  }

  @Test
  fun nextSessionsAreNotLoadedWhenTheGroupsChange() = runTest {
    val groups = MutableStateFlow(listOf(GM_GROUP))
    val sessions = GatedSessions(FakePlannedSessionRepository(now = sessionClock))
    sessions.gate.complete(Unit)
    val viewModel =
        createViewModel(FakeGroupRepository { groups }, FakeAuthRepository(GM), sessions = sessions)
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.nextSessionsLoaded)

    sessions.gate = CompletableDeferred()
    groups.value = listOf(GM_GROUP, CampaignGroup(id = "new", gameMasterId = GM.uid))
    runCurrent()

    assertFalse(viewModel.uiState.value.nextSessionsLoaded)

    sessions.gate.complete(Unit)
    runCurrent()

    assertTrue(viewModel.uiState.value.nextSessionsLoaded)
  }

  @Test
  fun aUserWithoutGroupsHasTheirNextSessionsLoaded() = runTest {
    val viewModel =
        createViewModel(FakeGroupRepository { flowOf(emptyList()) }, FakeAuthRepository(GM))
    advanceUntilIdle()

    assertEquals(GroupLoadState.Empty, viewModel.uiState.value.loadState)
    assertTrue(viewModel.uiState.value.nextSessionsLoaded)
  }

  @Test
  fun nextSessionsFailureDoesNotLookLikeAnEmptySchedule() = runTest {
    val sessions = FakePlannedSessionRepository(now = sessionClock)
    sessions.observeFailure = PlannedSessionError.UNKNOWN
    val viewModel =
        createViewModel(
            FakeGroupRepository { flowOf(listOf(GM_GROUP)) },
            FakeAuthRepository(GM),
            sessions = sessions,
        )
    advanceUntilIdle()

    assertEquals(listOf(GM_GROUP.id), viewModel.uiState.value.groups.map { it.group.id })
    assertEquals(UpcomingSessionsState.Error, viewModel.uiState.value.toUpcomingSessionsState())
  }

  @Test
  fun retryAfterAGroupsFailureMakesTheSessionsNotLoadedAgain() = runTest {
    var requests = 0
    val groupRepository = FakeGroupRepository {
      requests += 1
      if (requests == 1) flow { throw IllegalStateException("offline") }
      else flowOf(listOf(GM_GROUP))
    }
    val sessions = GatedSessions(FakePlannedSessionRepository(now = sessionClock))
    sessions.gate.complete(Unit)
    val viewModel = createViewModel(groupRepository, FakeAuthRepository(GM), sessions = sessions)
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.loadState is GroupLoadState.Error)
    assertTrue(viewModel.uiState.value.nextSessionsLoaded)

    sessions.gate = CompletableDeferred()
    viewModel.loadGroups()
    runCurrent()

    assertEquals(GroupLoadState.Success, viewModel.uiState.value.loadState)
    assertFalse(viewModel.uiState.value.nextSessionsLoaded)
  }

  @Test
  fun signOutClearsTheSessions() = runTest {
    val auth = FakeAuthRepository(GM)
    val sessions = FakePlannedSessionRepository(now = sessionClock)
    sessions.saveNextSession(plannedSession("a"))
    val viewModel =
        createViewModel(
            FakeGroupRepository { flowOf(listOf(CampaignGroup(id = "a", gameMasterId = GM.uid))) },
            auth,
            sessions = sessions,
        )
    advanceUntilIdle()
    assertEquals(setOf("a"), viewModel.uiState.value.nextSessions.keys)

    auth.currentUser.value = null
    advanceUntilIdle()

    assertEquals(emptyMap<String, PlannedSession>(), viewModel.uiState.value.nextSessions)
    // The subscription stopped with the groups: a later change of the session is not shown.
    sessions.saveNextSession(plannedSession("a").copy(freeSeats = 1))
    advanceUntilIdle()
    assertEquals(emptyMap<String, PlannedSession>(), viewModel.uiState.value.nextSessions)
  }

  // ==========================================
  // OFFLINE
  // ==========================================

  @Test
  fun createGroupFailsWithOfflineErrorWhileOffline() = runTest {
    val repository = FakeGroupRepository { flowOf(emptyList()) }
    val connectivity = FakeConnectivityRepository(isOnline = false)
    val viewModel = createViewModel(repository, FakeAuthRepository(GM), connectivity)
    runCurrent()

    viewModel.createGroup("The Adventure")
    runCurrent()

    assertEquals(
        GroupActionState.Error(CreateGroupError.OFFLINE),
        viewModel.uiState.value.createState,
    )
    assertEquals(0, repository.newGroupIdRequests)
    assertEquals(emptyList<CampaignGroup>(), repository.createdGroups)
  }

  @Test
  fun createGroupInFlightEndsWithNeedsConnectionWhenTheConnectionDrops() = runTest {
    val repository = FakeGroupRepository(createGate = CompletableDeferred()) { flowOf(emptyList()) }
    val connectivity = FakeConnectivityRepository(isOnline = true)
    val viewModel = createViewModel(repository, FakeAuthRepository(GM), connectivity)
    runCurrent()
    viewModel.createGroup("The Adventure")
    runCurrent()
    assertEquals(GroupActionState.Loading, viewModel.uiState.value.createState)

    connectivity.online.value = false
    runCurrent()

    assertEquals(
        GroupActionState.Error(CreateGroupError.OFFLINE),
        viewModel.uiState.value.createState,
    )
  }

  @Test
  fun joinFailsWithOfflineErrorWithoutARequestWhileOffline() = runTest {
    val repository =
        InvitationGroupRepository(listOf(JOINABLE_GROUP)).apply {
          addInvitation(FIRST_CODE, JOINABLE_GROUP.id)
        }
    val connectivity = FakeConnectivityRepository(isOnline = false)
    val viewModel = createViewModel(repository, FakeAuthRepository(PLAYER), connectivity)
    runCurrent()

    viewModel.joinGroup(FIRST_CODE)
    runCurrent()

    assertEquals(JoinState.Error(InvitationError.OFFLINE), viewModel.uiState.value.joinState)
    assertEquals(emptyList<Pair<String, String>>(), repository.joinCalls)
  }

  @Test
  fun joinInFlightEndsWithOfflineErrorWhenTheConnectionDrops() = runTest {
    val repository =
        InvitationGroupRepository(listOf(JOINABLE_GROUP)).apply {
          addInvitation(FIRST_CODE, JOINABLE_GROUP.id)
          joinGate = CompletableDeferred()
        }
    val connectivity = FakeConnectivityRepository(isOnline = true)
    val viewModel = createViewModel(repository, FakeAuthRepository(PLAYER), connectivity)
    runCurrent()
    viewModel.joinGroup(FIRST_CODE)
    runCurrent()
    assertEquals(JoinState.Joining, viewModel.uiState.value.joinState)

    connectivity.online.value = false
    runCurrent()

    assertEquals(JoinState.Error(InvitationError.OFFLINE), viewModel.uiState.value.joinState)
  }

  @Test
  fun inviteCodeRequestsFailWithOfflineErrorWhileOffline() = runTest {
    val repository = InvitationGroupRepository(listOf(GM_GROUP))
    val connectivity = FakeConnectivityRepository(isOnline = true)
    val viewModel = createViewModel(repository, FakeAuthRepository(GM), connectivity)
    runCurrent()
    viewModel.loadInvitation(GM_GROUP.id)
    runCurrent()
    connectivity.online.value = false

    viewModel.regenerateInvitation(GM_GROUP.id)
    runCurrent()

    assertEquals(
        InvitationState.Error(InvitationError.OFFLINE),
        viewModel.uiState.value.invitationState,
    )
    // The code loaded online stays, as the regeneration never reached the server.
    assertEquals(FIRST_CODE, viewModel.uiState.value.inviteCode)
    assertEquals(emptyList<Pair<String, String>>(), repository.regenerateCalls)
  }

  @Test
  fun inviteCodeLoadInFlightEndsWithOfflineErrorWhenTheConnectionDrops() = runTest {
    val repository =
        InvitationGroupRepository(listOf(GM_GROUP)).apply { inviteGate = CompletableDeferred() }
    val connectivity = FakeConnectivityRepository(isOnline = true)
    val viewModel = createViewModel(repository, FakeAuthRepository(GM), connectivity)
    runCurrent()
    viewModel.loadInvitation(GM_GROUP.id)
    runCurrent()
    assertEquals(InvitationState.Loading, viewModel.uiState.value.invitationState)

    connectivity.online.value = false
    runCurrent()

    assertEquals(
        InvitationState.Error(InvitationError.OFFLINE),
        viewModel.uiState.value.invitationState,
    )
  }

  @Test
  fun groupsStayVisibleAndIsOnlineFollowsTheConnection() = runTest {
    val repository = FakeGroupRepository { flowOf(listOf(GM_GROUP)) }
    val connectivity = FakeConnectivityRepository(isOnline = true)
    val viewModel = createViewModel(repository, FakeAuthRepository(GM), connectivity)
    backgroundScope.launch { viewModel.isOnline.collect {} }
    runCurrent()

    connectivity.online.value = false
    runCurrent()
    val offline = viewModel.isOnline.value
    val groupsOffline = viewModel.uiState.value.groups
    connectivity.online.value = true
    runCurrent()

    assertEquals(listOf(false, true), listOf(offline, viewModel.isOnline.value))
    assertEquals(listOf(UserGroup(GM_GROUP, GroupRole.GAME_MASTER)), groupsOffline)
  }

  @Test
  fun loadsGroupsAndExposesEachUsersRole() = runTest {
    val user = AuthUser("user-1", "user@example.com", "User")
    val group = CampaignGroup(id = "group-1", name = "Campaign", gameMasterId = user.uid)
    val repository = FakeGroupRepository { flowOf(listOf(group)) }
    val viewModel = createViewModel(repository, FakeAuthRepository(user))

    assertEquals(GroupLoadState.Loading, viewModel.uiState.value.loadState)
    assertTrue(viewModel.uiState.value.groups.isEmpty())
    advanceUntilIdle()

    assertEquals(GroupLoadState.Success, viewModel.uiState.value.loadState)
    assertEquals(listOf(UserGroup(group, GroupRole.GAME_MASTER)), viewModel.uiState.value.groups)
  }

  @Test
  fun exposesEmptyWhenRepositoryReturnsNoGroups() = runTest {
    val viewModel =
        createViewModel(FakeGroupRepository { flowOf(emptyList()) }, FakeAuthRepository())

    advanceUntilIdle()

    assertEquals(GroupLoadState.Empty, viewModel.uiState.value.loadState)
    assertTrue(viewModel.uiState.value.groups.isEmpty())
  }

  @Test
  fun reflectsLiveGroupUpdatesAndPlayerRole() = runTest {
    val user = AuthUser("player-1", null, null)
    val groups = MutableStateFlow(listOf(CampaignGroup(id = "one", gameMasterId = "gm")))
    val viewModel = createViewModel(FakeGroupRepository { groups }, FakeAuthRepository(user))
    advanceUntilIdle()

    assertEquals(GroupRole.PLAYER, viewModel.uiState.value.groups.single().role)
    val updatedGroup = CampaignGroup(id = "two", name = "Updated", gameMasterId = user.uid)
    groups.value = listOf(updatedGroup)
    advanceUntilIdle()

    assertEquals(
        listOf(UserGroup(updatedGroup, GroupRole.GAME_MASTER)),
        viewModel.uiState.value.groups,
    )
  }

  @Test
  fun groupDetailsOpenForAGroupAndClose() = runTest {
    val user = AuthUser("player-1", null, null)
    val groups = MutableStateFlow(listOf(CampaignGroup(id = "one", gameMasterId = "gm")))
    val viewModel = createViewModel(FakeGroupRepository { groups }, FakeAuthRepository(user))
    advanceUntilIdle()

    viewModel.openGroupDetails("one")
    assertEquals("one", viewModel.uiState.value.detailsGroupId)

    viewModel.closeGroupDetails()
    assertNull(viewModel.uiState.value.detailsGroupId)
  }

  @Test
  fun groupDetailsStayOpenWhenTheGroupsAreSentAgain() = runTest {
    val user = AuthUser("player-1", null, null)
    val groups = MutableStateFlow(listOf(CampaignGroup(id = "one", gameMasterId = "gm")))
    val viewModel = createViewModel(FakeGroupRepository { groups }, FakeAuthRepository(user))
    advanceUntilIdle()
    viewModel.openGroupDetails("one")

    groups.value = listOf(CampaignGroup(id = "one", name = "Renamed", gameMasterId = "gm"))
    advanceUntilIdle()

    assertEquals("one", viewModel.uiState.value.detailsGroupId)
  }

  @Test
  fun groupDetailsCloseWhenTheGroupIsGone() = runTest {
    val user = AuthUser("player-1", null, null)
    val groups = MutableStateFlow(listOf(CampaignGroup(id = "one", gameMasterId = "gm")))
    val viewModel = createViewModel(FakeGroupRepository { groups }, FakeAuthRepository(user))
    advanceUntilIdle()

    viewModel.openGroupDetails("unknown")
    assertNull(viewModel.uiState.value.detailsGroupId)

    viewModel.openGroupDetails("one")
    groups.value = emptyList()
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.detailsGroupId)
  }

  @Test
  fun groupDetailsCloseWhenTheGroupsFailToLoad() = runTest {
    val user = AuthUser("player-1", null, null)
    val groups = MutableStateFlow(listOf(CampaignGroup(id = "one", gameMasterId = "gm")))
    var failure: Exception? = null
    val repository = FakeGroupRepository { groups.map { failure?.let { throw it } ?: it } }
    val viewModel = createViewModel(repository, FakeAuthRepository(user))
    advanceUntilIdle()

    viewModel.openGroupDetails("one")
    failure = Exception("offline")
    groups.value = listOf(CampaignGroup(id = "one", name = "Renamed", gameMasterId = "gm"))
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.loadState is GroupLoadState.Error)
    assertNull(viewModel.uiState.value.detailsGroupId)
  }

  @Test
  fun exposesFailureAndRetryStartsANewSubscription() = runTest {
    val requests = mutableListOf<String>()
    val repository = FakeGroupRepository { uid ->
      requests += uid
      if (requests.size == 1) flow { throw IllegalStateException("offline") }
      else flowOf(listOf(CampaignGroup(id = "recovered", gameMasterId = uid)))
    }
    val viewModel = createViewModel(repository, FakeAuthRepository())
    advanceUntilIdle()

    assertEquals(GroupLoadState.Error, viewModel.uiState.value.loadState)
    viewModel.loadGroups()
    advanceUntilIdle()

    assertEquals(listOf("user-1", "user-1"), requests)
    assertEquals("recovered", viewModel.uiState.value.groups.single().group.id)
    assertEquals(GroupLoadState.Success, viewModel.uiState.value.loadState)
  }

  @Test
  fun exposesFailureWhenAuthStateCannotBeObserved() = runTest {
    val authState = flow<AuthUser?> { throw IllegalStateException("auth offline") }
    val viewModel =
        createViewModel(
            FakeGroupRepository { flowOf(emptyList()) },
            FakeAuthRepository(authState = authState),
        )

    advanceUntilIdle()

    assertEquals(GroupLoadState.Error, viewModel.uiState.value.loadState)
    assertTrue(viewModel.uiState.value.groups.isEmpty())
  }

  @Test
  fun loadGroupsDoesNotDuplicateAnActiveSubscription() = runTest {
    var subscriptions = 0
    val repository = FakeGroupRepository {
      flow {
        subscriptions += 1
        emit(emptyList())
        awaitCancellation()
      }
    }
    val viewModel = createViewModel(repository, FakeAuthRepository())
    advanceUntilIdle()

    viewModel.loadGroups()
    advanceUntilIdle()

    assertEquals(1, subscriptions)
  }

  @Test
  fun loadGroupsWhileFirstEmissionIsPendingKeepsTheSameSubscription() = runTest {
    var subscriptions = 0
    val repository = FakeGroupRepository {
      flow {
        subscriptions += 1
        awaitCancellation()
      }
    }
    val viewModel = createViewModel(repository, FakeAuthRepository())
    runCurrent()

    viewModel.loadGroups()
    runCurrent()

    assertEquals(GroupLoadState.Loading, viewModel.uiState.value.loadState)
    assertEquals(1, subscriptions)
  }

  @Test
  fun accountSwitchCancelsOldSubscriptionAndClearsOldGroups() = runTest {
    val auth = FakeAuthRepository(AuthUser("first", null, null))
    val repository = TrackingGroupRepository()
    val viewModel = createViewModel(repository, auth)
    advanceUntilIdle()
    assertEquals("first", viewModel.uiState.value.groups.single().group.id)

    auth.currentUser.value = AuthUser("second", null, null)
    advanceUntilIdle()

    assertEquals(setOf("second"), repository.activeUsers)
    assertEquals("second", viewModel.uiState.value.groups.single().group.id)
  }

  @Test
  fun signOutClearsGroupsAndCancelsSubscription() = runTest {
    val auth = FakeAuthRepository(AuthUser("first", null, null))
    val repository = TrackingGroupRepository()
    val viewModel = createViewModel(repository, auth)
    advanceUntilIdle()

    auth.currentUser.value = null
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.groups.isEmpty())
    assertEquals(GroupLoadState.SignedOut, viewModel.uiState.value.loadState)
    assertTrue(repository.activeUsers.isEmpty())
  }

  @Test
  fun clearingViewModelCancelsGroupSubscription() = runTest {
    val repository = TrackingGroupRepository()
    val viewModel = createViewModel(repository, FakeAuthRepository())
    val store = ViewModelStore().also { it.put("game-management", viewModel) }
    advanceUntilIdle()
    assertEquals(setOf("user-1"), repository.activeUsers)

    store.clear()
    advanceUntilIdle()

    assertTrue(repository.activeUsers.isEmpty())
  }

  @Test
  fun createGroupTrimsNameAndAssignsTheSignedInUserAsGameMasterAndParticipant() = runTest {
    val user = AuthUser("gm-1", "gm@example.com", "GM")
    val repository =
        FakeGroupRepository(newGroupId = "created-group", groups = { flowOf(emptyList()) })
    val viewModel = createViewModel(repository, FakeAuthRepository(user))
    advanceUntilIdle()

    viewModel.createGroup("  The Adventure  ")
    assertEquals(GroupActionState.Loading, viewModel.uiState.value.createState)
    advanceUntilIdle()

    assertEquals(
        listOf(
            CampaignGroup(
                id = "created-group",
                name = "The Adventure",
                gameMasterId = user.uid,
                participantIds = listOf(user.uid),
            )
        ),
        repository.createdGroups,
    )
    assertEquals(
        GroupActionState.Success("created-group", "The Adventure"),
        viewModel.uiState.value.createState,
    )
    assertFalse(viewModel.uiState.value.isCreateDialogOpen)
  }

  @Test
  fun createDialogClearsValidationErrorAndUsesTheEditedName() = runTest {
    val repository = FakeGroupRepository { flowOf(emptyList()) }
    val viewModel = createViewModel(repository, FakeAuthRepository())
    advanceUntilIdle()

    viewModel.openCreateDialog()
    viewModel.createGroup()
    assertEquals(
        GroupActionState.Error(CreateGroupError.NAME_REQUIRED),
        viewModel.uiState.value.createState,
    )

    viewModel.onGroupNameChanged("New campaign")
    assertEquals(GroupActionState.Idle, viewModel.uiState.value.createState)
    viewModel.createGroup()
    advanceUntilIdle()

    assertEquals("New campaign", repository.createdGroups.single().name)
    assertEquals(
        GroupActionState.Success("new-group", "New campaign"),
        viewModel.uiState.value.createState,
    )
    assertFalse(viewModel.uiState.value.isCreateDialogOpen)
    assertEquals("", viewModel.uiState.value.groupName)

    viewModel.dismissSuccessMessage()
    assertEquals(GroupActionState.Idle, viewModel.uiState.value.createState)
  }

  @Test
  fun anEmojiAtTheLimitIsNotSplitInTheGroupName() = runTest {
    val viewModel =
        createViewModel(FakeGroupRepository { flowOf(emptyList()) }, FakeAuthRepository())
    advanceUntilIdle()
    val start = "a".repeat(CampaignGroup.MAX_NAME_LENGTH - 1)

    viewModel.openCreateDialog()
    viewModel.onGroupNameChanged(start + "😀")

    assertEquals(start, viewModel.uiState.value.groupName)
  }

  @Test
  fun aTypedNameIsCutToTheMaximumLength() = runTest {
    val viewModel =
        createViewModel(FakeGroupRepository { flowOf(emptyList()) }, FakeAuthRepository())
    advanceUntilIdle()

    viewModel.openCreateDialog()
    viewModel.onGroupNameChanged("a".repeat(CampaignGroup.MAX_NAME_LENGTH + 1))

    assertEquals("a".repeat(CampaignGroup.MAX_NAME_LENGTH), viewModel.uiState.value.groupName)
  }

  @Test
  fun aTypedDescriptionIsCutToTheMaximumLength() = runTest {
    val viewModel =
        createViewModel(FakeGroupRepository { flowOf(emptyList()) }, FakeAuthRepository())
    advanceUntilIdle()

    viewModel.openCreateDialog()
    viewModel.onGroupDescriptionChanged("a".repeat(CampaignGroup.MAX_DESCRIPTION_LENGTH + 1))

    assertEquals(
        "a".repeat(CampaignGroup.MAX_DESCRIPTION_LENGTH),
        viewModel.uiState.value.groupDescription,
    )
  }

  @Test
  fun createGroupStoresTheTrimmedDescription() = runTest {
    val repository = FakeGroupRepository { flowOf(emptyList()) }
    val viewModel = createViewModel(repository, FakeAuthRepository())
    advanceUntilIdle()

    viewModel.openCreateDialog()
    viewModel.onGroupDescriptionChanged("  A drowned city.  ")
    viewModel.onGroupNameChanged("Campaign")
    viewModel.createGroup()
    advanceUntilIdle()

    assertEquals("A drowned city.", repository.createdGroups.single().description)
    assertEquals("", viewModel.uiState.value.groupDescription)
  }

  @Test
  fun aCancelledDescriptionIsGoneWhenTheDialogReopens() = runTest {
    val viewModel =
        createViewModel(FakeGroupRepository { flowOf(emptyList()) }, FakeAuthRepository())
    advanceUntilIdle()

    viewModel.openCreateDialog()
    viewModel.onGroupDescriptionChanged("A drowned city.")
    viewModel.closeCreateDialog()
    viewModel.openCreateDialog()

    assertEquals("", viewModel.uiState.value.groupDescription)
  }

  @Test
  fun createDialogCannotCloseWhileGroupWriteIsPending() = runTest {
    val createGate = CompletableDeferred<Unit>()
    val repository = FakeGroupRepository(createGate = createGate, groups = { flowOf(emptyList()) })
    val viewModel = createViewModel(repository, FakeAuthRepository())
    advanceUntilIdle()

    viewModel.openCreateDialog()
    viewModel.onGroupNameChanged("Campaign")
    viewModel.createGroup()
    runCurrent()
    viewModel.closeCreateDialog()

    assertTrue(viewModel.uiState.value.isCreateDialogOpen)
    assertEquals(GroupActionState.Loading, viewModel.uiState.value.createState)
    createGate.complete(Unit)
    advanceUntilIdle()
    assertFalse(viewModel.uiState.value.isCreateDialogOpen)
  }

  @Test
  fun createGroupRejectsBlankNameWithoutCallingRepository() = runTest {
    val repository = FakeGroupRepository { flowOf(emptyList()) }
    val viewModel = createViewModel(repository, FakeAuthRepository())
    advanceUntilIdle()

    viewModel.createGroup("   ")
    advanceUntilIdle()

    assertEquals(
        GroupActionState.Error(CreateGroupError.NAME_REQUIRED),
        viewModel.uiState.value.createState,
    )
    assertTrue(repository.createdGroups.isEmpty())
    assertEquals(0, repository.newGroupIdRequests)
  }

  @Test
  fun createGroupRequiresSignedInUser() = runTest {
    val repository = FakeGroupRepository { flowOf(emptyList()) }
    val viewModel = createViewModel(repository, FakeAuthRepository(user = null))
    advanceUntilIdle()

    viewModel.createGroup("Campaign")

    assertEquals(
        GroupActionState.Error(CreateGroupError.NOT_SIGNED_IN),
        viewModel.uiState.value.createState,
    )
    assertTrue(repository.createdGroups.isEmpty())
    assertEquals(0, repository.newGroupIdRequests)
  }

  @Test
  fun createGroupReportsRepositoryFailure() = runTest {
    val repository =
        FakeGroupRepository(
            createResult = Result.failure(IllegalStateException("Permission denied")),
            groups = { flowOf(emptyList()) },
        )
    val viewModel = createViewModel(repository, FakeAuthRepository())
    advanceUntilIdle()

    viewModel.createGroup("Campaign")
    advanceUntilIdle()

    assertEquals(
        GroupActionState.Error(CreateGroupError.CREATE_FAILED),
        viewModel.uiState.value.createState,
    )
    assertEquals(1, repository.createdGroups.size)
  }

  @Test
  fun signingOutDuringGroupCreationCancelsTheWrite() = runTest {
    val createGate = CompletableDeferred<Unit>()
    val auth = FakeAuthRepository()
    val repository = FakeGroupRepository(createGate = createGate, groups = { flowOf(emptyList()) })
    val viewModel = createViewModel(repository, auth)
    advanceUntilIdle()

    viewModel.createGroup("Campaign")
    runCurrent()
    assertEquals(GroupActionState.Loading, viewModel.uiState.value.createState)

    auth.currentUser.value = null
    advanceUntilIdle()

    assertEquals(GroupLoadState.SignedOut, viewModel.uiState.value.loadState)
    assertEquals(GroupActionState.Idle, viewModel.uiState.value.createState)
    // The write is stuck on the gate. If it had not been cancelled, releasing the gate would let
    // it finish and report a success.
    createGate.complete(Unit)
    advanceUntilIdle()

    assertEquals(GroupActionState.Idle, viewModel.uiState.value.createState)
  }

  @Test
  fun duplicateCreateCallWhileLoadingIsIgnored() = runTest {
    val createGate = CompletableDeferred<Unit>()
    val repository = FakeGroupRepository(createGate = createGate, groups = { flowOf(emptyList()) })
    val viewModel = createViewModel(repository, FakeAuthRepository())
    advanceUntilIdle()

    viewModel.createGroup("Campaign")
    runCurrent()
    assertEquals(GroupActionState.Loading, viewModel.uiState.value.createState)

    viewModel.createGroup("Another campaign")
    assertEquals(1, repository.createdGroups.size)
    assertEquals("Campaign", repository.createdGroups.single().name)

    createGate.complete(Unit)
    advanceUntilIdle()
    assertEquals(
        GroupActionState.Success("new-group", "Campaign"),
        viewModel.uiState.value.createState,
    )
  }

  // ==========================================
  // INVITE CODES (Game Master)
  // ==========================================

  @Test
  fun gameMasterLoadsTheGroupsInviteCode() = runTest {
    val gate = CompletableDeferred<Unit>()
    val repository = InvitationGroupRepository(listOf(GM_GROUP)).apply { inviteGate = gate }
    val viewModel = createViewModel(repository, FakeAuthRepository(GM))
    runCurrent()
    assertEquals(InvitationState.Idle, viewModel.uiState.value.invitationState)

    viewModel.loadInvitation(GM_GROUP.id)
    runCurrent()

    assertEquals(InvitationState.Loading, viewModel.uiState.value.invitationState)
    assertEquals(listOf(GM_GROUP.id to GM.uid), repository.createCalls)
    gate.complete(Unit)
    runCurrent()

    assertEquals(InvitationState.Idle, viewModel.uiState.value.invitationState)
    assertEquals(FIRST_CODE, viewModel.uiState.value.inviteCode)
  }

  @Test
  fun regeneratingReplacesTheCode() = runTest {
    val repository = InvitationGroupRepository(listOf(GM_GROUP))
    val viewModel = createViewModel(repository, FakeAuthRepository(GM))
    runCurrent()
    viewModel.loadInvitation(GM_GROUP.id)
    runCurrent()

    viewModel.regenerateInvitation(GM_GROUP.id)
    runCurrent()

    assertEquals(SECOND_CODE, viewModel.uiState.value.inviteCode)
    assertEquals(InvitationState.Idle, viewModel.uiState.value.invitationState)
    assertEquals(listOf(GM_GROUP.id to GM.uid), repository.regenerateCalls)
    assertEquals(listOf(GM_GROUP.id to GM.uid), repository.createCalls)
  }

  @Test
  fun playerCannotLoadTheCode() = runTest {
    val repository = InvitationGroupRepository(listOf(PLAYER_GROUP))
    val viewModel = createViewModel(repository, FakeAuthRepository(PLAYER))
    runCurrent()

    viewModel.loadInvitation(PLAYER_GROUP.id)
    runCurrent()

    assertEquals(
        InvitationState.Error(InvitationError.NOT_GAME_MASTER),
        viewModel.uiState.value.invitationState,
    )
    assertEquals(emptyList<Pair<String, String>>(), repository.createCalls)
  }

  @Test
  fun playerCannotRegenerateTheCode() = runTest {
    val repository = InvitationGroupRepository(listOf(PLAYER_GROUP))
    val viewModel = createViewModel(repository, FakeAuthRepository(PLAYER))
    runCurrent()

    viewModel.regenerateInvitation(PLAYER_GROUP.id)
    runCurrent()

    assertEquals(
        InvitationState.Error(InvitationError.NOT_GAME_MASTER),
        viewModel.uiState.value.invitationState,
    )
    assertEquals(emptyList<Pair<String, String>>(), repository.regenerateCalls)
  }

  @Test
  fun groupMissingFromTheUsersListIsCheckedByTheRepository() = runTest {
    val repository = InvitationGroupRepository(listOf(GM_GROUP))
    val viewModel = createViewModel(repository, FakeAuthRepository(GM))
    runCurrent()

    viewModel.loadInvitation("unknown-group")
    runCurrent()

    assertEquals(
        InvitationState.Error(InvitationError.GROUP_NOT_FOUND),
        viewModel.uiState.value.invitationState,
    )
    assertEquals(listOf("unknown-group" to GM.uid), repository.createCalls)
  }

  @Test
  fun signedOutUserCannotManageCodes() = runTest {
    val repository = InvitationGroupRepository(listOf(GM_GROUP))
    val viewModel = createViewModel(repository, FakeAuthRepository(user = null))
    runCurrent()

    viewModel.loadInvitation(GM_GROUP.id)
    runCurrent()

    assertEquals(
        InvitationState.Error(InvitationError.NOT_SIGNED_IN),
        viewModel.uiState.value.invitationState,
    )
    assertEquals(emptyList<Pair<String, String>>(), repository.createCalls)
  }

  @Test
  fun loadFailureExposesTheRepositoryError() = runTest {
    val repository =
        InvitationGroupRepository(listOf(GM_GROUP)).apply {
          inviteFailure = InvitationException(InvitationError.GROUP_NOT_FOUND)
        }
    val viewModel = createViewModel(repository, FakeAuthRepository(GM))
    runCurrent()

    viewModel.loadInvitation(GM_GROUP.id)
    runCurrent()

    assertEquals(
        InvitationState.Error(InvitationError.GROUP_NOT_FOUND),
        viewModel.uiState.value.invitationState,
    )
    assertEquals(null, viewModel.uiState.value.inviteCode)
  }

  @Test
  fun failedRegenerationKeepsTheStillValidCode() = runTest {
    val repository = InvitationGroupRepository(listOf(GM_GROUP))
    val viewModel = createViewModel(repository, FakeAuthRepository(GM))
    runCurrent()
    viewModel.loadInvitation(GM_GROUP.id)
    runCurrent()
    repository.inviteFailure = InvitationException(InvitationError.NETWORK)

    viewModel.regenerateInvitation(GM_GROUP.id)
    runCurrent()

    assertEquals(
        InvitationState.Error(InvitationError.NETWORK),
        viewModel.uiState.value.invitationState,
    )
    assertEquals(FIRST_CODE, viewModel.uiState.value.inviteCode)
  }

  @Test
  fun codeCanBeLoadedAgainAfterAnError() = runTest {
    val repository =
        InvitationGroupRepository(listOf(GM_GROUP)).apply {
          inviteFailure = InvitationException(InvitationError.NETWORK)
        }
    val viewModel = createViewModel(repository, FakeAuthRepository(GM))
    runCurrent()
    viewModel.loadInvitation(GM_GROUP.id)
    runCurrent()
    assertEquals(
        InvitationState.Error(InvitationError.NETWORK),
        viewModel.uiState.value.invitationState,
    )
    repository.inviteFailure = null

    viewModel.loadInvitation(GM_GROUP.id)
    runCurrent()

    assertEquals(InvitationState.Idle, viewModel.uiState.value.invitationState)
    assertEquals(FIRST_CODE, viewModel.uiState.value.inviteCode)
    assertEquals(2, repository.createCalls.size)
  }

  @Test
  fun codeRequestsWhileACodeIsLoadingAreIgnored() = runTest {
    val gate = CompletableDeferred<Unit>()
    val repository = InvitationGroupRepository(listOf(GM_GROUP)).apply { inviteGate = gate }
    val viewModel = createViewModel(repository, FakeAuthRepository(GM))
    runCurrent()

    viewModel.loadInvitation(GM_GROUP.id)
    viewModel.loadInvitation(GM_GROUP.id)
    viewModel.regenerateInvitation(GM_GROUP.id)
    runCurrent()

    assertEquals(listOf(GM_GROUP.id to GM.uid), repository.createCalls)
    assertEquals(emptyList<Pair<String, String>>(), repository.regenerateCalls)
    gate.complete(Unit)
    runCurrent()

    assertEquals(FIRST_CODE, viewModel.uiState.value.inviteCode)
  }

  @Test
  fun loadingAnotherGroupClearsThePreviousCode() = runTest {
    val repository = InvitationGroupRepository(listOf(GM_GROUP, SECOND_GM_GROUP))
    val viewModel = createViewModel(repository, FakeAuthRepository(GM))
    runCurrent()
    viewModel.loadInvitation(GM_GROUP.id)
    runCurrent()
    repository.inviteGate = CompletableDeferred()

    viewModel.loadInvitation(SECOND_GM_GROUP.id)
    runCurrent()

    assertEquals(InvitationState.Loading, viewModel.uiState.value.invitationState)
    assertEquals(null, viewModel.uiState.value.inviteCode)
  }

  @Test
  fun signingOutWhileACodeLoadsDropsTheResult() = runTest {
    val gate = CompletableDeferred<Unit>()
    val auth = FakeAuthRepository(GM)
    val repository = InvitationGroupRepository(listOf(GM_GROUP)).apply { inviteGate = gate }
    val viewModel = createViewModel(repository, auth)
    runCurrent()
    viewModel.loadInvitation(GM_GROUP.id)
    runCurrent()

    auth.currentUser.value = null
    runCurrent()
    // The request is stuck on the gate. If it had not been cancelled, releasing the gate would
    // expose the code to the signed-out screen.
    gate.complete(Unit)
    runCurrent()

    assertEquals(GroupLoadState.SignedOut, viewModel.uiState.value.loadState)
    assertEquals(InvitationState.Idle, viewModel.uiState.value.invitationState)
    assertEquals(null, viewModel.uiState.value.inviteCode)
  }

  @Test
  fun lateCodeOfPreviousGroupDoesNotReplaceTheNewGroupsCode() = runTest {
    val firstGate = CompletableDeferred<Unit>()
    val secondGate = CompletableDeferred<Unit>()
    val repository =
        InvitationGroupRepository(listOf(GM_GROUP, SECOND_GM_GROUP)).apply {
          addInvitation(FIRST_CODE, GM_GROUP.id)
          addInvitation(SECOND_CODE, SECOND_GM_GROUP.id)
          inviteGate = firstGate
        }
    val viewModel = createViewModel(repository, FakeAuthRepository(GM))
    runCurrent()
    viewModel.loadInvitation(GM_GROUP.id)
    runCurrent()
    repository.inviteGate = secondGate

    viewModel.loadInvitation(SECOND_GM_GROUP.id)
    runCurrent()
    // The first group's request is stuck on its gate. Releasing it must not put its code in the
    // state of the second group.
    firstGate.complete(Unit)
    runCurrent()

    assertEquals(null, viewModel.uiState.value.inviteCode)
    assertEquals(InvitationState.Loading, viewModel.uiState.value.invitationState)
    secondGate.complete(Unit)
    runCurrent()

    assertEquals(SECOND_CODE, viewModel.uiState.value.inviteCode)
    assertEquals(SECOND_GM_GROUP.id, viewModel.uiState.value.inviteCodeGroupId)
    assertEquals(InvitationState.Idle, viewModel.uiState.value.invitationState)
    assertEquals(
        listOf(GM_GROUP.id to GM.uid, SECOND_GM_GROUP.id to GM.uid),
        repository.createCalls,
    )
  }

  @Test
  fun inviteStateRecordsWhichGroupItBelongsTo() = runTest {
    val repository = InvitationGroupRepository(listOf(GM_GROUP, GM_PLAYED_GROUP))
    val viewModel = createViewModel(repository, FakeAuthRepository(GM))
    runCurrent()

    viewModel.loadInvitation(GM_GROUP.id)
    runCurrent()
    assertEquals(GM_GROUP.id, viewModel.uiState.value.inviteCodeGroupId)

    viewModel.loadInvitation(GM_PLAYED_GROUP.id)
    runCurrent()
    assertEquals(
        InvitationState.Error(InvitationError.NOT_GAME_MASTER),
        viewModel.uiState.value.invitationState,
    )
    assertEquals(GM_PLAYED_GROUP.id, viewModel.uiState.value.inviteCodeGroupId)

    viewModel.regenerateInvitation(GM_GROUP.id)
    runCurrent()
    assertEquals(SECOND_CODE, viewModel.uiState.value.inviteCode)
    assertEquals(GM_GROUP.id, viewModel.uiState.value.inviteCodeGroupId)
  }

  @Test
  fun regeneratingAnotherGroupDoesNotKeepTheLoadedGroupsCode() = runTest {
    val gate = CompletableDeferred<Unit>()
    val repository = InvitationGroupRepository(listOf(GM_GROUP, SECOND_GM_GROUP))
    val viewModel = createViewModel(repository, FakeAuthRepository(GM))
    runCurrent()
    viewModel.loadInvitation(GM_GROUP.id)
    runCurrent()
    assertEquals(FIRST_CODE, viewModel.uiState.value.inviteCode)
    repository.inviteGate = gate

    viewModel.regenerateInvitation(SECOND_GM_GROUP.id)
    runCurrent()

    // The first group's code must not stay visible, relabelled as the second group's.
    assertEquals(null, viewModel.uiState.value.inviteCode)
    assertEquals(SECOND_GM_GROUP.id, viewModel.uiState.value.inviteCodeGroupId)
    assertEquals(InvitationState.Loading, viewModel.uiState.value.invitationState)
    gate.complete(Unit)
    runCurrent()

    assertEquals(SECOND_CODE, viewModel.uiState.value.inviteCode)
  }

  @Test
  fun playerGroupRequestWhileAnotherCodeLoadsShowsItsErrorAndDropsTheLateCode() = runTest {
    val gate = CompletableDeferred<Unit>()
    val repository =
        InvitationGroupRepository(listOf(GM_GROUP, GM_PLAYED_GROUP)).apply { inviteGate = gate }
    val viewModel = createViewModel(repository, FakeAuthRepository(GM))
    runCurrent()
    viewModel.loadInvitation(GM_GROUP.id)
    runCurrent()

    viewModel.loadInvitation(GM_PLAYED_GROUP.id)
    runCurrent()
    gate.complete(Unit)
    runCurrent()

    // The local check rejects the played group, and the first group's late code is dropped.
    assertEquals(
        InvitationState.Error(InvitationError.NOT_GAME_MASTER),
        viewModel.uiState.value.invitationState,
    )
    assertEquals(GM_PLAYED_GROUP.id, viewModel.uiState.value.inviteCodeGroupId)
    assertEquals(null, viewModel.uiState.value.inviteCode)
  }

  // ==========================================
  // JOINING WITH A CODE
  // ==========================================

  @Test
  fun joinNormalizesTheCodeAndEndsJoined() = runTest {
    val gate = CompletableDeferred<Unit>()
    val repository =
        InvitationGroupRepository(listOf(JOINABLE_GROUP)).apply {
          addInvitation(FIRST_CODE, JOINABLE_GROUP.id)
          joinGate = gate
        }
    val viewModel = createViewModel(repository, FakeAuthRepository(PLAYER))
    runCurrent()
    assertEquals(JoinState.Idle, viewModel.uiState.value.joinState)

    viewModel.joinGroup("  ${FIRST_CODE.lowercase()} ")
    runCurrent()

    assertEquals(JoinState.Joining, viewModel.uiState.value.joinState)
    assertEquals(listOf(FIRST_CODE to PLAYER.uid), repository.joinCalls)
    gate.complete(Unit)
    runCurrent()

    assertEquals(JoinState.Joined(JOINABLE_GROUP.id), viewModel.uiState.value.joinState)
  }

  @Test
  fun joinedGroupAppearsInTheGroupList() = runTest {
    val repository =
        InvitationGroupRepository(listOf(JOINABLE_GROUP)).apply {
          addInvitation(FIRST_CODE, JOINABLE_GROUP.id)
        }
    val viewModel = createViewModel(repository, FakeAuthRepository(PLAYER))
    runCurrent()
    assertEquals(GroupLoadState.Empty, viewModel.uiState.value.loadState)

    viewModel.joinGroup(FIRST_CODE)
    runCurrent()

    val joinedGroup =
        JOINABLE_GROUP.copy(participantIds = JOINABLE_GROUP.participantIds + PLAYER.uid)
    assertEquals(listOf(UserGroup(joinedGroup, GroupRole.PLAYER)), viewModel.uiState.value.groups)
  }

  @Test
  fun malformedCodesFailWithoutARequest() = runTest {
    val repository = InvitationGroupRepository(listOf(JOINABLE_GROUP))
    val viewModel = createViewModel(repository, FakeAuthRepository(PLAYER))
    runCurrent()

    // A blank code and a wrong-length code, the two cases named in issue #163. Every format rule
    // is tested in InvitationCodeTest; this only checks that the ViewModel rejects them locally.
    for (code in listOf("   ", "ABC23")) {
      // Start each code from Idle, so the error cannot be left over from the previous code.
      viewModel.resetJoinState()
      viewModel.joinGroup(code)
      runCurrent()

      assertEquals(
          "code \"$code\"",
          JoinState.Error(InvitationError.INVALID_CODE),
          viewModel.uiState.value.joinState,
      )
    }
    assertEquals(emptyList<Pair<String, String>>(), repository.joinCalls)
  }

  @Test
  fun signedOutUserCannotJoin() = runTest {
    val repository =
        InvitationGroupRepository(listOf(JOINABLE_GROUP)).apply {
          addInvitation(FIRST_CODE, JOINABLE_GROUP.id)
        }
    val viewModel = createViewModel(repository, FakeAuthRepository(user = null))
    runCurrent()

    viewModel.joinGroup(FIRST_CODE)
    runCurrent()

    assertEquals(
        JoinState.Error(InvitationError.NOT_SIGNED_IN),
        viewModel.uiState.value.joinState,
    )
    assertEquals(emptyList<Pair<String, String>>(), repository.joinCalls)
  }

  @Test
  fun eachRepositoryJoinErrorEndsInItsOwnErrorState() = runTest {
    for (error in
        listOf(
            InvitationError.UNKNOWN_CODE,
            InvitationError.ALREADY_MEMBER,
            InvitationError.GROUP_NOT_FOUND,
            InvitationError.NETWORK,
        )) {
      val repository =
          InvitationGroupRepository(listOf(JOINABLE_GROUP)).apply {
            joinFailure = InvitationException(error)
          }
      val viewModel = createViewModel(repository, FakeAuthRepository(PLAYER))
      runCurrent()

      viewModel.joinGroup(FIRST_CODE)
      runCurrent()

      assertEquals(error.name, JoinState.Error(error), viewModel.uiState.value.joinState)
    }
  }

  @Test
  fun joinCanBeResubmittedAfterAnError() = runTest {
    val repository =
        InvitationGroupRepository(listOf(JOINABLE_GROUP)).apply {
          addInvitation(FIRST_CODE, JOINABLE_GROUP.id)
        }
    val viewModel = createViewModel(repository, FakeAuthRepository(PLAYER))
    runCurrent()
    viewModel.joinGroup(SECOND_CODE)
    runCurrent()
    assertEquals(JoinState.Error(InvitationError.UNKNOWN_CODE), viewModel.uiState.value.joinState)

    viewModel.joinGroup(FIRST_CODE)
    runCurrent()

    assertEquals(JoinState.Joined(JOINABLE_GROUP.id), viewModel.uiState.value.joinState)
    assertEquals(
        listOf(SECOND_CODE to PLAYER.uid, FIRST_CODE to PLAYER.uid),
        repository.joinCalls,
    )
  }

  // ==========================================
  // NOTIFYING THE GAME MASTER OF A JOIN
  // ==========================================

  /**
   * Signs [player] in, has them join [JOINABLE_GROUP] with [FIRST_CODE] and lets the join finish.
   * The join fails with [joinFailure] when it is set.
   */
  private fun TestScope.joinAs(
      player: AuthUser,
      notifications: FakeNotificationRepository,
      joinFailure: Throwable? = null,
      profiles: FakeProfileRepository = FakeProfileRepository(savedProfile = NO_PROFILE),
      group: CampaignGroup = JOINABLE_GROUP,
  ): GameManagementViewModel {
    val repository =
        InvitationGroupRepository(listOf(group)).apply {
          addInvitation(FIRST_CODE, group.id)
          this.joinFailure = joinFailure
        }
    val viewModel =
        createViewModel(
            repository,
            FakeAuthRepository(player),
            notifications = notifications,
            profiles = profiles,
        )
    runCurrent()

    viewModel.joinGroup(FIRST_CODE)
    runCurrent()
    return viewModel
  }

  @Test
  fun joinNotifiesOnlyTheGameMaster() = runTest {
    val notifications = FakeNotificationRepository()

    joinAs(PLAYER, notifications)

    val notification = notifications.created.single()
    assertEquals(JOINABLE_GROUP.gameMasterId, notification.userId)
    assertEquals(PLAYER.uid, notification.senderId)
    assertEquals(NotificationType.PLAYER_JOINED, notification.type)
    assertEquals(JOINABLE_GROUP.id, notification.groupId)
  }

  @Test
  fun joinNotificationStoresNamesInsteadOfText() = runTest {
    val notifications = FakeNotificationRepository()

    joinAs(NAMED_PLAYER, notifications)

    val notification = notifications.created.single()
    assertEquals(JOINABLE_GROUP.name, notification.groupName)
    assertEquals(NAMED_PLAYER.username, notification.playerName)
    assertEquals("", notification.title)
    assertEquals("", notification.message)
  }

  @Test
  fun joinStaysJoinedWhenTheNotificationFails() = runTest {
    val notifications =
        FakeNotificationRepository().apply { createFailure = IllegalStateException("offline") }

    val viewModel = joinAs(PLAYER, notifications)

    assertEquals(JoinState.Joined(JOINABLE_GROUP.id), viewModel.uiState.value.joinState)
  }

  @Test
  fun failedJoinCreatesNoNotification() = runTest {
    val notifications = FakeNotificationRepository()

    joinAs(PLAYER, notifications, joinFailure = InvitationException(InvitationError.NETWORK))

    assertTrue(notifications.created.isEmpty())
  }

  @Test
  fun joinNotificationPrefersTheProfileName() = runTest {
    val notifications = FakeNotificationRepository()
    val profiles = FakeProfileRepository(savedProfile = RENAMED_PROFILE)

    joinAs(NAMED_PLAYER, notifications, profiles = profiles)

    assertEquals(listOf(NAMED_PLAYER.uid), profiles.profileRequests)
    assertEquals(RENAMED_PROFILE.username, notifications.created.single().playerName)
  }

  @Test
  fun joinNotificationUsesTheAccountNameWhenTheProfileCannotBeRead() = runTest {
    val notifications = FakeNotificationRepository()
    val profiles =
        FakeProfileRepository().apply {
          profileResult = Result.failure(IllegalStateException("offline"))
        }

    joinAs(NAMED_PLAYER, notifications, profiles = profiles)

    assertEquals(NAMED_PLAYER.username, notifications.created.single().playerName)
  }

  @Test
  fun joinNotificationLeavesTheNameEmptyForABlankUsername() = runTest {
    val notifications = FakeNotificationRepository()

    joinAs(BLANK_NAMED_PLAYER, notifications)

    assertEquals("", notifications.created.single().playerName)
  }

  @Test
  fun joinNotificationCutsALongPlayerName() = runTest {
    val notifications = FakeNotificationRepository()
    val longName = "B".repeat(Notification.MAX_NAME_LENGTH + 1)

    joinAs(PLAYER.copy(username = longName), notifications)

    assertEquals(
        "B".repeat(Notification.MAX_NAME_LENGTH),
        notifications.created.single().playerName,
    )
  }

  @Test
  fun joinNotificationCutsALongGroupNameWithoutSplittingAnEmoji() = runTest {
    val notifications = FakeNotificationRepository()
    // The two-unit dragon straddles the limit, so a plain take() would keep half of it.
    val longGroup =
        JOINABLE_GROUP.copy(name = "G".repeat(Notification.MAX_NAME_LENGTH - 1) + "\uD83D\uDC09")

    joinAs(PLAYER, notifications, group = longGroup)

    assertEquals(
        "G".repeat(Notification.MAX_NAME_LENGTH - 1),
        notifications.created.single().groupName,
    )
  }

  @Test
  fun secondJoinWhileJoiningIsIgnored() = runTest {
    val repository =
        InvitationGroupRepository(listOf(JOINABLE_GROUP)).apply {
          addInvitation(FIRST_CODE, JOINABLE_GROUP.id)
          joinGate = CompletableDeferred()
        }
    val viewModel = createViewModel(repository, FakeAuthRepository(PLAYER))
    runCurrent()

    viewModel.joinGroup(FIRST_CODE)
    viewModel.joinGroup(FIRST_CODE)
    runCurrent()

    assertEquals(listOf(FIRST_CODE to PLAYER.uid), repository.joinCalls)
  }

  @Test
  fun resetJoinStateClearsAFinishedJoin() = runTest {
    val repository = InvitationGroupRepository(listOf(JOINABLE_GROUP))
    val viewModel = createViewModel(repository, FakeAuthRepository(PLAYER))
    runCurrent()
    viewModel.joinGroup(FIRST_CODE)
    runCurrent()
    assertEquals(JoinState.Error(InvitationError.UNKNOWN_CODE), viewModel.uiState.value.joinState)

    viewModel.resetJoinState()

    assertEquals(JoinState.Idle, viewModel.uiState.value.joinState)
  }

  @Test
  fun resetJoinStateIsIgnoredWhileJoining() = runTest {
    val repository =
        InvitationGroupRepository(listOf(JOINABLE_GROUP)).apply {
          addInvitation(FIRST_CODE, JOINABLE_GROUP.id)
          joinGate = CompletableDeferred()
        }
    val viewModel = createViewModel(repository, FakeAuthRepository(PLAYER))
    runCurrent()
    viewModel.joinGroup(FIRST_CODE)
    runCurrent()

    viewModel.resetJoinState()
    viewModel.joinGroup(FIRST_CODE)
    runCurrent()

    assertEquals(JoinState.Joining, viewModel.uiState.value.joinState)
    assertEquals(listOf(FIRST_CODE to PLAYER.uid), repository.joinCalls)
  }

  @Test
  fun signingOutDuringAJoinDropsTheResult() = runTest {
    val gate = CompletableDeferred<Unit>()
    val auth = FakeAuthRepository(PLAYER)
    val repository =
        InvitationGroupRepository(listOf(JOINABLE_GROUP)).apply {
          addInvitation(FIRST_CODE, JOINABLE_GROUP.id)
          joinGate = gate
        }
    val viewModel = createViewModel(repository, auth)
    runCurrent()
    viewModel.joinGroup(FIRST_CODE)
    runCurrent()

    auth.currentUser.value = null
    runCurrent()
    gate.complete(Unit)
    runCurrent()

    assertEquals(GroupLoadState.SignedOut, viewModel.uiState.value.loadState)
    assertEquals(JoinState.Idle, viewModel.uiState.value.joinState)
  }

  private class FakeAuthRepository(
      user: AuthUser? = AuthUser("user-1", null, null),
      authState: Flow<AuthUser?>? = null,
  ) : AuthRepository {
    val currentUser = MutableStateFlow(user)
    override val authState: Flow<AuthUser?> = authState ?: currentUser

    override suspend fun signUpWithEmail(email: String, password: String, username: String) =
        AuthResult.Failure(com.github.se.jdrnexus.model.authentication.AuthError.UNKNOWN)

    override suspend fun signInWithEmail(email: String, password: String) =
        AuthResult.Failure(com.github.se.jdrnexus.model.authentication.AuthError.UNKNOWN)

    override suspend fun signInWithGoogle(idToken: String) =
        AuthResult.Failure(com.github.se.jdrnexus.model.authentication.AuthError.UNKNOWN)

    override suspend fun signOut() = AuthResult.Success(Unit)
  }

  private class FakeGroupRepository(
      private val createResult: Result<Unit> = Result.success(Unit),
      private val createGate: CompletableDeferred<Unit>? = null,
      private val newGroupId: String = "new-group",
      private val groups: (String) -> Flow<List<CampaignGroup>>,
  ) : GroupRepository by UnusedGroupRepository {
    val createdGroups = mutableListOf<CampaignGroup>()
    var newGroupIdRequests = 0

    override fun getNewGroupId(): String {
      newGroupIdRequests += 1
      return newGroupId
    }

    override suspend fun createGroup(group: CampaignGroup): Result<Unit> {
      createdGroups += group
      createGate?.await()
      return createResult
    }

    override fun getUserGroups(userId: String): Flow<List<CampaignGroup>> = groups(userId)
  }

  /**
   * A [PlannedSessionRepository] whose [observeNextSessions] emits nothing until [gate] is
   * completed, so a test can hold the sessions back while the groups arrive.
   */
  private class GatedSessions(private val delegate: FakePlannedSessionRepository) :
      PlannedSessionRepository by delegate {
    var gate = CompletableDeferred<Unit>()

    override fun observeNextSessions(groupIds: List<String>): Flow<List<PlannedSession>> = flow {
      gate.await()
      emitAll(delegate.observeNextSessions(groupIds))
    }
  }

  private class TrackingGroupRepository : GroupRepository by UnusedGroupRepository {
    val activeUsers = mutableSetOf<String>()

    override fun getUserGroups(userId: String): Flow<List<CampaignGroup>> = flow {
      activeUsers += userId
      emit(listOf(CampaignGroup(id = userId, gameMasterId = userId)))
      awaitCancellation()
    }
        .onCompletion { activeUsers -= userId }
  }

  /**
   * In-memory invitations that behave like `GroupRepositoryFirestore`: one code per group, a
   * regeneration revokes the old code, joining adds the user to the group and therefore to their
   * [getUserGroups] list, and the same cases return the same [InvitationError].
   */
  private class InvitationGroupRepository(
      groups: List<CampaignGroup>,
      private val newCodes: ArrayDeque<String> = ArrayDeque(listOf(FIRST_CODE, SECOND_CODE)),
  ) : GroupRepository by UnusedGroupRepository {
    private val groups = MutableStateFlow(groups)
    private val groupIdByCode = mutableMapOf<String, String>()
    private val codeByGroupId = mutableMapOf<String, String>()

    /** When set, code requests wait until it completes. */
    var inviteGate: CompletableDeferred<Unit>? = null

    /** When set, code requests fail with it. */
    var inviteFailure: Throwable? = null

    /** When set, join requests wait until it completes. */
    var joinGate: CompletableDeferred<Unit>? = null

    /** When set, join requests fail with it. */
    var joinFailure: Throwable? = null

    val createCalls = mutableListOf<Pair<String, String>>()
    val regenerateCalls = mutableListOf<Pair<String, String>>()
    val joinCalls = mutableListOf<Pair<String, String>>()

    fun addInvitation(code: String, groupId: String) {
      groupIdByCode[code] = groupId
      codeByGroupId[groupId] = code
    }

    override suspend fun createInvitation(groupId: String, gameMasterId: String): Result<String> {
      createCalls += groupId to gameMasterId
      return codeRequest(groupId, gameMasterId) { codeByGroupId[groupId] ?: newCode(groupId) }
    }

    override suspend fun regenerateInvitation(
        groupId: String,
        gameMasterId: String,
    ): Result<String> {
      regenerateCalls += groupId to gameMasterId
      return codeRequest(groupId, gameMasterId) {
        codeByGroupId.remove(groupId)?.let(groupIdByCode::remove)
        newCode(groupId)
      }
    }

    override suspend fun joinGroupFromMap(groupId: String, userId: String): Result<Unit> =
        error("Not used")

    override suspend fun joinGroupWithCode(code: String, userId: String): Result<CampaignGroup> {
      joinCalls += code to userId
      joinGate?.await()
      joinFailure?.let {
        return Result.failure(it)
      }
      val group =
          groups.value.firstOrNull { it.id == groupIdByCode[code] }
              ?: return failure(InvitationError.UNKNOWN_CODE)
      if (userId in group.participantIds) return failure(InvitationError.ALREADY_MEMBER)
      val joined = group.copy(participantIds = group.participantIds + userId)
      groups.update { all -> all.map { if (it.id == joined.id) joined else it } }
      return Result.success(joined)
    }

    override fun getUserGroups(userId: String): Flow<List<CampaignGroup>> = groups.map { all ->
      all.filter { userId in it.participantIds }
    }

    private suspend fun codeRequest(
        groupId: String,
        gameMasterId: String,
        produceCode: () -> String,
    ): Result<String> {
      inviteGate?.await()
      inviteFailure?.let {
        return Result.failure(it)
      }
      val group =
          groups.value.firstOrNull { it.id == groupId }
              ?: return failure(InvitationError.GROUP_NOT_FOUND)
      if (group.gameMasterId != gameMasterId) return failure(InvitationError.NOT_GAME_MASTER)
      return Result.success(produceCode())
    }

    private fun newCode(groupId: String): String =
        newCodes.removeFirst().also { addInvitation(it, groupId) }

    private fun <T> failure(error: InvitationError): Result<T> =
        Result.failure(InvitationException(error))
  }

  private companion object {
    const val FIRST_CODE = "ABCD2345"
    const val SECOND_CODE = "WXYZ6789"

    val GM = AuthUser("gm-1", null, null)
    val PLAYER = AuthUser("player-1", null, null)

    /** [PLAYER] with a username, for the text of the join notification. */
    val NAMED_PLAYER = PLAYER.copy(username = "Bob")

    /** [PLAYER] whose username is only spaces: the notification must not show it. */
    val BLANK_NAMED_PLAYER = PLAYER.copy(username = "  ")
    /** A player who never saved a profile: [ProfileRepository.getProfile] returns empty fields. */
    val NO_PROFILE = UserProfile()
    /** [NAMED_PLAYER] after renaming themselves on the Profile screen. */
    val RENAMED_PROFILE = UserProfile(userId = PLAYER.uid, username = "Robert")

    /** Managed by [GM]. */
    val GM_GROUP =
        CampaignGroup(
            id = "group-1",
            name = "The Sunken Crown",
            gameMasterId = GM.uid,
            participantIds = listOf(GM.uid),
        )

    /** A second group managed by [GM]. */
    val SECOND_GM_GROUP =
        CampaignGroup(
            id = "group-2",
            name = "Ashes of Myr",
            gameMasterId = GM.uid,
            participantIds = listOf(GM.uid),
        )

    /** [PLAYER] is already a member. */
    val PLAYER_GROUP =
        CampaignGroup(
            id = "group-3",
            name = "The Last Lantern",
            gameMasterId = "gm-2",
            participantIds = listOf("gm-2", PLAYER.uid),
        )

    /** [GM] is a member but not its Game Master. */
    val GM_PLAYED_GROUP = PLAYER_GROUP.copy(participantIds = PLAYER_GROUP.participantIds + GM.uid)

    /** [PLAYER] is not a member yet. */
    val JOINABLE_GROUP =
        CampaignGroup(
            id = "group-4",
            name = "Iron Wake",
            gameMasterId = "gm-2",
            participantIds = listOf("gm-2"),
        )

    val UnusedGroupRepository =
        object : GroupRepository {
          override fun getNewGroupId() = error("Not used")

          override suspend fun createGroup(group: CampaignGroup) = error("Not used")

          override suspend fun updateGroup(group: CampaignGroup) = error("Not used")

          override suspend fun deleteGroup(groupId: String) = error("Not used")

          override suspend fun getGroup(groupId: String) = error("Not used")

          override suspend fun addUserToGroup(groupId: String, userId: String) = error("Not used")

          override suspend fun removeUserFromGroup(groupId: String, userId: String) =
              error("Not used")

          override suspend fun createInvitation(
              groupId: String,
              gameMasterId: String,
          ): Result<String> = error("Not used")

          override suspend fun regenerateInvitation(
              groupId: String,
              gameMasterId: String,
          ): Result<String> = error("Not used")

          override suspend fun setCoverImage(groupId: String, fileId: String): Result<Unit> =
              error("Not used")

          override suspend fun joinGroupFromMap(groupId: String, userId: String): Result<Unit> =
              error("Not used")

          override suspend fun joinGroupWithCode(
              code: String,
              userId: String,
          ): Result<CampaignGroup> = error("Not used")

          override fun getGroupFlow(groupId: String) = error("Not used")

          override fun getUserGroups(userId: String) = error("Not used")
        }
  }
}
