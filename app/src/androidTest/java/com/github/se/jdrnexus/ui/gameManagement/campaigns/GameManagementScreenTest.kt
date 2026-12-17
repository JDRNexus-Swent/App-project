// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.campaigns

import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.authentication.AuthError
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthResult
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.connectivity.ConnectivityRepository
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.group.GroupRepository
import com.github.se.jdrnexus.model.group.RecentGroupsRepository
import com.github.se.jdrnexus.model.help.HelpSeenRepository
import com.github.se.jdrnexus.model.image.ImageLink
import com.github.se.jdrnexus.model.image.ImageRepository
import com.github.se.jdrnexus.model.notification.Notification
import com.github.se.jdrnexus.model.notification.NotificationRepository
import com.github.se.jdrnexus.model.plannedSession.PlannedSession
import com.github.se.jdrnexus.model.plannedSession.PlannedSessionRepository
import com.github.se.jdrnexus.model.profile.ProfileRepository
import com.github.se.jdrnexus.model.workspace.FileEdit
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.gameManagement.groups.GroupInvitationVM
import com.github.se.jdrnexus.ui.help.HelpViewModel
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GameManagementScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun gameMasterSeesManageAndInviteActions() {
    setContent(
        uiState =
            stateFor(
                CampaignGroup(
                    id = "gm-group",
                    name = "The Sunken Crown",
                    gameMasterId = "user-1",
                    participantIds = listOf("user-1", "player-1"),
                )
            )
    )

    composeTestRule.onNodeWithText("Manage group").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.invite_button).assertIsDisplayed().assertIsEnabled()
  }

  @Test
  fun gameMasterManageActionReceivesTheSelectedGroupId() {
    var managedGroupId = ""
    setContent(
        uiState =
            stateFor(
                CampaignGroup(
                    id = "managed-group",
                    name = "The Sunken Crown",
                    gameMasterId = "user-1",
                )
            ),
        onManageGroup = { managedGroupId = it },
    )

    composeTestRule.onNodeWithText("Manage group").performClick()

    assertEquals("managed-group", managedGroupId)
  }

  @Test
  fun playerDoesNotSeeGameMasterActions() {
    setContent(
        uiState =
            stateFor(
                CampaignGroup(
                    id = "player-group",
                    name = "Clockwork Dominion",
                    gameMasterId = "another-user",
                    participantIds = listOf("user-1", "another-user"),
                )
            )
    )

    composeTestRule.onNodeWithText("Enter workspace").assertIsDisplayed().assertIsEnabled()
    composeTestRule.onAllNodesWithText("Manage group").assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.invite_button).assertCountEquals(0)
  }

  @Test
  fun groupCardShowsItsMembershipCountOnly() {
    setContent(
        uiState =
            stateFor(
                CampaignGroup(
                    id = "campaign-1",
                    name = "The Sunken Crown",
                    description = "Pathfinder 2e",
                    gameMasterId = "user-1",
                    participantIds = listOf("user-1", "player-1"),
                )
            )
    )

    composeTestRule.onNodeWithText("The Sunken Crown").assertIsDisplayed()
    composeTestRule.onNodeWithText("2 members").assertIsDisplayed()
    composeTestRule.onNodeWithText("Pathfinder 2e", substring = true).assertDoesNotExist()
    composeTestRule.onNodeWithText("1 group · Your next chapter, together.").assertIsDisplayed()
  }

  @Test
  fun multipleGroupsShowPluralMemberCounts() {
    setContent(
        uiState =
            stateFor(
                CampaignGroup(
                    id = "campaign-1",
                    name = "The Sunken Crown",
                    gameMasterId = "user-1",
                    participantIds = listOf("user-1"),
                ),
                CampaignGroup(
                    id = "campaign-2",
                    name = "Clockwork Dominion",
                    gameMasterId = "another-user",
                    participantIds = listOf("user-1", "another-user"),
                ),
            )
    )

    composeTestRule.onNodeWithText("2 groups · Your next chapter, together.").assertIsDisplayed()
    composeTestRule.onNodeWithText("1 member").assertIsDisplayed()
    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Player"))
    composeTestRule.onNodeWithText("Player").assertIsDisplayed()
  }

  @Test
  fun enterWorkspacePassesSelectedGroupIdToNavigation() {
    var navigatedTo = ""
    setContent(
        uiState =
            stateFor(
                CampaignGroup(
                    id = "specific-group",
                    name = "The Sunken Crown",
                    gameMasterId = "user-1",
                )
            ),
        onEnterWorkspace = { navigatedTo = it },
    )

    composeTestRule.onNodeWithText("Enter workspace").performClick()

    assertEquals("specific-group", navigatedTo)
  }

  @Test
  fun loadingStateShowsProgressInsteadOfEmptyState() {
    setContent(uiState = GameManagementUiState(loadState = GroupLoadState.Loading))

    composeTestRule.onNodeWithText("Loading your groups…").assertIsDisplayed()
    composeTestRule.onAllNodesWithText("Your party awaits").assertCountEquals(0)
  }

  @Test
  fun loadErrorShowsMessageAndRetryInvokesCallback() {
    var retries = 0
    setContent(
        uiState = GameManagementUiState(loadState = GroupLoadState.Error),
        onRetryLoad = { retries++ },
    )

    composeTestRule.onNodeWithText("Couldn't load groups").assertIsDisplayed()
    composeTestRule
        .onNodeWithText("Check your connection, then try again. Your memberships haven't changed.")
        .assertIsDisplayed()
    composeTestRule.onNodeWithText("Retry loading").performClick()

    assertEquals(1, retries)
  }

  @Test
  fun emptyGroupsShowCreateFirstGroupCallToAction() {
    var createClicks = 0
    setContent(uiState = stateFor(), onCreateGroupClick = { createClicks++ })

    composeTestRule.onNodeWithText("Your party awaits").assertIsDisplayed()
    composeTestRule.onNodeWithText("Create your first group").performClick()

    assertEquals(1, createClicks)
  }

  @Test
  fun successWithNoGroupsShowsCreateFirstGroupCallToAction() {
    var createClicks = 0
    setContent(
        uiState = GameManagementUiState(loadState = GroupLoadState.Success),
        onCreateGroupClick = { createClicks++ },
    )

    composeTestRule.onNodeWithText("Your party awaits").assertIsDisplayed()
    composeTestRule.onNodeWithText("Create your first group").performClick()

    assertEquals(1, createClicks)
  }

  @Test
  fun headerCreateActionInvokesDialogCallback() {
    var createClicks = 0
    setContent(uiState = stateFor(), onCreateGroupClick = { createClicks++ })

    composeTestRule
        .onNodeWithTag(C.Tag.game_management_create_group)
        .assertIsDisplayed()
        .performClick()

    assertEquals(1, createClicks)
  }

  @Test
  fun createDialogPassesEditedNameAndSubmissionToCallbacks() {
    var changedName = ""
    var createClicks = 0
    setContent(
        uiState = stateFor().copy(isCreateDialogOpen = true, groupName = "New campaign"),
        onGroupNameChanged = { changedName = it },
        onCreateGroup = { createClicks++ },
    )

    composeTestRule.onNodeWithTag(C.Tag.game_management_create_group_dialog).assertIsDisplayed()
    val nameField = composeTestRule.onNodeWithTag(C.Tag.game_management_group_name)
    nameField.performTextClearance()
    nameField.performTextInput("New campaign II")
    composeTestRule.onNodeWithTag(C.Tag.game_management_create_group_confirm).performClick()

    assertEquals("New campaign II", changedName)
    assertEquals(1, createClicks)
  }

  @Test
  fun emptyCreateGroupNameShowsValidationAndCanBeDismissed() {
    var dismissClicks = 0
    setContent(
        uiState = stateFor().copy(isCreateDialogOpen = true),
        onDismissCreateDialog = { dismissClicks++ },
    )

    composeTestRule.onNodeWithTag(C.Tag.game_management_create_group_confirm).assertIsNotEnabled()
    val nameField = composeTestRule.onNodeWithTag(C.Tag.game_management_group_name)
    nameField.performTextInput("Campaign")
    nameField.performTextClearance()

    composeTestRule.onNodeWithText("A group name is required.").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.game_management_create_group_confirm).assertIsNotEnabled()
    composeTestRule.onNodeWithText("Cancel").performClick()

    assertEquals(1, dismissClicks)
  }

  @Test
  fun createDialogShowsCreationFailureAndKeepsRetryAvailable() {
    var createClicks = 0
    setContent(
        uiState =
            stateFor()
                .copy(
                    isCreateDialogOpen = true,
                    groupName = "Keep this name",
                    createState = GroupActionState.Error(CreateGroupError.CREATE_FAILED),
                ),
        onCreateGroup = { createClicks++ },
    )

    composeTestRule.onNodeWithText("Couldn't create your group.").assertIsDisplayed()
    composeTestRule.onNodeWithText("Retry creation").performClick()

    assertEquals(1, createClicks)
  }

  @Test
  fun createDialogDisablesSubmissionAndDismissalWhileCreating() {
    var createClicks = 0
    var dismissClicks = 0
    setContent(
        uiState =
            stateFor()
                .copy(
                    isCreateDialogOpen = true,
                    groupName = "In progress",
                    createState = GroupActionState.Loading,
                ),
        onCreateGroup = { createClicks++ },
        onDismissCreateDialog = { dismissClicks++ },
    )

    composeTestRule.onNodeWithTag(C.Tag.game_management_create_group_confirm).assertIsNotEnabled()
    composeTestRule.onNodeWithText("Cancel").assertIsNotEnabled()
    composeTestRule.onNodeWithText("Creating your group. Please wait…").assertIsDisplayed()

    assertEquals(0, createClicks)
    assertEquals(0, dismissClicks)
  }

  @Test
  fun successBannerDismissActionInvokesCallback() {
    var dismissClicks = 0
    setContent(
        uiState =
            stateFor()
                .copy(
                    createState =
                        GroupActionState.Success(
                            groupId = "new-campaign",
                            groupName = "New campaign",
                        )
                ),
        onDismissSuccess = { dismissClicks++ },
    )

    composeTestRule.onNodeWithText("New campaign was created.").assertIsDisplayed()
    composeTestRule.onNodeWithText("Dismiss").performClick()

    assertEquals(1, dismissClicks)
  }

  @Test
  fun bottomNavigationPassesSelectedTabToCallback() {
    var selectedTab = ""
    setContent(uiState = stateFor(), onTabSelected = { selectedTab = it })

    composeTestRule.onNodeWithText("Files").performClick()

    assertEquals("Files", selectedTab)
  }

  @Test
  fun darkThemeRendersScreenContent() {
    setContent(uiState = stateFor(), darkTheme = true)

    composeTestRule.onNodeWithText("Your groups").assertIsDisplayed()
    composeTestRule.onNodeWithText("Your party awaits").assertIsDisplayed()
  }

  @Test
  fun screenConnectsViewModelAndNavigationActions() {
    val group =
        CampaignGroup(
            id = "campaign-1",
            name = "The Sunken Crown",
            gameMasterId = "user-1",
            participantIds = listOf("user-1"),
        )
    val groupRepository = ScreenGroupRepository(listOf(group))
    val viewModel =
        GameManagementViewModel(
            groupRepository,
            ScreenAuthRepository(),
            object : ConnectivityRepository {
              override val isOnline = flowOf(true)
            },
            // No group has a planned session in this test.
            object : PlannedSessionRepository {
              override fun observeNextSession(groupId: String) = flowOf<PlannedSession?>(null)

              override fun observeNextSessions(groupIds: List<String>) =
                  flowOf(emptyList<PlannedSession>())

              override suspend fun saveNextSession(session: PlannedSession) = Result.success(Unit)

              override suspend fun cancelNextSession(groupId: String) = Result.success(Unit)
            },
            // Nobody joins a group in this test, so no notification is ever created.
            object : NotificationRepository {
              override fun getNewNotificationId() = error("Not used")

              override suspend fun createNotification(notification: Notification) =
                  error("Not used")

              override fun getUserNotifications(userId: String) = error("Not used")

              override suspend fun markAsRead(notificationId: String, userId: String) =
                  error("Not used")

              override suspend fun markAllAsRead(userId: String) = error("Not used")

              override suspend fun deleteNotification(notificationId: String, userId: String) =
                  error("Not used")
            },
            // Read only to name a player who joined, and nobody joins a group in this test.
            object : ProfileRepository {
              override suspend fun getProfile(userId: String) = error("Not used")

              override suspend fun getProfiles(userIds: List<String>) = error("Not used")

              override suspend fun updateProfile(userId: String, username: String, bio: String) =
                  error("Not used")

              override suspend fun uploadProfilePicture(userId: String, image: Uri) =
                  error("Not used")

              override suspend fun getProfileStats(userId: String) = error("Not used")
            },
            // Nothing was opened recently.
            object : RecentGroupsRepository {
              override fun observe(userId: String) = flowOf(emptyList<String>())

              override suspend fun open(userId: String, groupId: String) = Unit
            },
            NoCoverWorkspaceRepository(),
            NoCoverImageRepository(),
        )
    // Already seen: the help would otherwise open by itself and cover the screen.
    val helpViewModel =
        HelpViewModel(
            CAMPAIGNS_HELP_TOPIC,
            object : HelpSeenRepository {
              override suspend fun hasSeen(topic: String) = true

              override suspend fun markSeen(topic: String) = Unit
            },
        )
    var enteredGroupId = ""
    var managedGroupId = ""
    var selectedTab = ""

    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false) {
        GameManagementScreen(
            onEnterWorkspace = { enteredGroupId = it },
            onPlay = { _, _ -> },
            onManageGroup = { managedGroupId = it },
            onPlanSession = {},
            onTabSelected = { selectedTab = it },
            gameManagementViewModel = viewModel,
            helpViewModel = helpViewModel,
        )
      }
    }

    composeTestRule.waitUntil(5_000) { viewModel.uiState.value.loadState == GroupLoadState.Success }
    composeTestRule.onNodeWithText("The Sunken Crown").assertIsDisplayed()
    composeTestRule.onNodeWithText("Enter workspace").performClick()
    composeTestRule.onNodeWithText("Manage group").performClick()
    composeTestRule.onNodeWithText("Files").performClick()
    assertEquals("campaign-1", enteredGroupId)
    assertEquals("campaign-1", managedGroupId)
    assertEquals("Files", selectedTab)

    composeTestRule.mainClock.autoAdvance = false
    composeTestRule.onNodeWithTag(C.Tag.game_management_create_group).performClick()
    composeTestRule.mainClock.advanceTimeBy(100)
    composeTestRule.onNodeWithTag(C.Tag.game_management_create_group_dialog).assertIsDisplayed()
    val groupNameField = composeTestRule.onNodeWithTag(C.Tag.game_management_group_name)
    groupNameField.performTextInput("New campaign")
    composeTestRule.mainClock.advanceTimeBy(100)
    composeTestRule.onNodeWithTag(C.Tag.game_management_create_group_confirm).performClick()
    composeTestRule.waitUntil(5_000) { viewModel.uiState.value.createdGroupName != null }
    composeTestRule.mainClock.advanceTimeBy(100)
    composeTestRule.onNodeWithText("New campaign was created.").assertIsDisplayed()
    assertEquals("New campaign", groupRepository.createdGroups.single().name)
    composeTestRule.onNodeWithText("Dismiss").performClick()
    composeTestRule.mainClock.advanceTimeBy(100)
    composeTestRule.onAllNodesWithText("New campaign was created.").assertCountEquals(0)
    composeTestRule.mainClock.autoAdvance = true
  }

  private fun setContent(
      uiState: GameManagementUiState,
      onEnterWorkspace: (String) -> Unit = {},
      onManageGroup: (String) -> Unit = {},
      onCreateGroupClick: () -> Unit = {},
      onGroupNameChanged: (String) -> Unit = {},
      onCreateGroup: () -> Unit = {},
      onDismissCreateDialog: () -> Unit = {},
      onRetryLoad: () -> Unit = {},
      onDismissSuccess: () -> Unit = {},
      onTabSelected: (String) -> Unit = {},
      darkTheme: Boolean = false,
  ) {
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = darkTheme) {
        val currentUiState = remember { mutableStateOf(uiState) }
        GameManagementScreenContent(
            uiState = currentUiState.value,
            onCreateGroupClick = onCreateGroupClick,
            onGroupNameChanged = { name ->
              currentUiState.value = currentUiState.value.copy(groupName = name)
              onGroupNameChanged(name)
            },
            onCreateGroup = onCreateGroup,
            onDismissCreateDialog = onDismissCreateDialog,
            onRetryLoad = onRetryLoad,
            onDismissSuccess = onDismissSuccess,
            onEnterWorkspace = onEnterWorkspace,
            onPlay = { _, _ -> },
            onManageGroup = onManageGroup,
            onPlanSession = {},
            invitationVM = NoOpInvitationVM,
            onTabSelected = onTabSelected,
        )
      }
    }
  }

  private fun stateFor(vararg groups: CampaignGroup) =
      GameManagementUiState(
          groups =
              groups.map { group ->
                UserGroup(
                    group = group,
                    role =
                        if (group.gameMasterId == "user-1") {
                          GroupRole.GAME_MASTER
                        } else {
                          GroupRole.PLAYER
                        },
                )
              },
          loadState = if (groups.isEmpty()) GroupLoadState.Empty else GroupLoadState.Success,
      )

  private class ScreenAuthRepository : AuthRepository {
    override val authState: Flow<AuthUser?> = flowOf(AuthUser("user-1", null, null))

    override suspend fun signUpWithEmail(
        email: String,
        password: String,
        username: String,
    ): AuthResult<AuthUser> = AuthResult.Failure(AuthError.UNKNOWN)

    override suspend fun signInWithEmail(email: String, password: String): AuthResult<AuthUser> =
        AuthResult.Failure(AuthError.UNKNOWN)

    override suspend fun signInWithGoogle(idToken: String): AuthResult<AuthUser> =
        AuthResult.Failure(AuthError.UNKNOWN)

    override suspend fun signOut(): AuthResult<Unit> = AuthResult.Success(Unit)
  }

  private class ScreenGroupRepository(private val groups: List<CampaignGroup>) :
      GroupRepository by unusedGroupRepository {
    val createdGroups = mutableListOf<CampaignGroup>()

    override fun getNewGroupId(): String = "new-campaign"

    override suspend fun createGroup(group: CampaignGroup): Result<Unit> {
      createdGroups += group
      return Result.success(Unit)
    }

    override fun getUserGroups(userId: String): Flow<List<CampaignGroup>> = flowOf(groups)
  }

  private companion object {
    val unusedGroupRepository =
        object : GroupRepository {
          override fun getNewGroupId(): String = error("Not used")

          override suspend fun createGroup(group: CampaignGroup): Result<Unit> = error("Not used")

          override suspend fun updateGroup(group: CampaignGroup): Result<Unit> = error("Not used")

          override suspend fun deleteGroup(groupId: String): Result<Unit> = error("Not used")

          override suspend fun getGroup(groupId: String): Result<CampaignGroup> = error("Not used")

          override suspend fun addUserToGroup(
              groupId: String,
              userId: String,
          ): Result<Unit> = error("Not used")

          override suspend fun removeUserFromGroup(
              groupId: String,
              userId: String,
          ): Result<Unit> = error("Not used")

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

          override fun getGroupFlow(groupId: String): Flow<CampaignGroup?> = error("Not used")

          override fun getUserGroups(userId: String): Flow<List<CampaignGroup>> = error("Not used")
        }
  }

  /** No group of these tests has a cover, so its image file is never followed. */
  private class NoCoverWorkspaceRepository : WorkspaceRepository {
    override fun getNewUid(): String = error("Not used")

    override suspend fun createFile(file: JDRFile, waitForServer: Boolean): Result<Unit> =
        error("Not used")

    override suspend fun updateFile(edit: FileEdit, waitForServer: Boolean): Result<Unit> =
        error("Not used")

    override suspend fun deleteFile(fileId: String, waitForServer: Boolean): Result<List<JDRFile>> =
        error("Not used")

    override suspend fun getFile(fileId: String): Result<JDRFile?> = error("Not used")

    override suspend fun removeItemFromGroup(itemId: String, groupId: String): Result<Unit> =
        error("Not used")

    override suspend fun addItemToGroup(
        itemId: String,
        groupId: String,
        folderId: String,
        isHidden: Boolean,
        includeContent: Boolean,
    ): Result<Unit> = error("Not used")

    override suspend fun setItemHidden(
        itemId: String,
        groupId: String,
        isHidden: Boolean,
    ): Result<Unit> = error("Not used")

    override suspend fun hasPendingWrites(): Boolean = error("Not used")

    override fun getFileFlow(fileId: String): Flow<JDRFile?> = error("Not used")

    override fun getPersonalFolderFiles(folderId: String, ownerId: String): Flow<List<JDRFile>> =
        error("Not used")

    override fun getGroupFolderFiles(folderId: String, groupId: String): Flow<List<JDRFile>> =
        error("Not used")
  }

  /** No group of these tests has a cover, so no cover link is ever read. */
  private class NoCoverImageRepository : ImageRepository {
    override suspend fun uploadImage(
        file: JDRFile,
        image: Uri,
        onProgress: (Float) -> Unit,
    ): Result<JDRFile> = error("Not used")

    override suspend fun getDownloadUrl(file: JDRFile): Result<String> = error("Not used")

    override suspend fun getImage(fileId: String): Result<ImageLink> = error("Not used")

    override suspend fun deleteItemAndPictures(fileId: String): Result<Unit> = error("Not used")
  }
}

/** A [GroupInvitationVM] whose actions do nothing, for tests that only render the screen. */
private object NoOpInvitationVM : GroupInvitationVM {
  override fun loadInvitation(groupId: String) = Unit

  override fun regenerateInvitation(groupId: String) = Unit

  override fun joinGroup(code: String) = Unit

  override fun resetJoinState() = Unit
}
