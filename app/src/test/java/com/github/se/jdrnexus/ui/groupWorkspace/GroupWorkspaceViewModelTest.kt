// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.groupWorkspace

import android.net.Uri
import androidx.lifecycle.ViewModelStore
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthResult
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.group.GroupRepository
import com.github.se.jdrnexus.model.image.ImageError
import com.github.se.jdrnexus.model.sheet.CharacterAction
import com.github.se.jdrnexus.model.sheet.CharacterFile
import com.github.se.jdrnexus.model.sheet.CharacterHealthPoints
import com.github.se.jdrnexus.model.sheet.CharacterStat
import com.github.se.jdrnexus.model.sheet.LoreFile
import com.github.se.jdrnexus.model.sheet.LoreSection
import com.github.se.jdrnexus.model.sheet.codec.JDRFileJsonCodec
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.FileEdit
import com.github.se.jdrnexus.model.workspace.FileSortOrder
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.PERSONAL_ROOT_ID
import com.github.se.jdrnexus.model.workspace.Placement
import com.github.se.jdrnexus.model.workspace.WorkspaceError
import com.github.se.jdrnexus.model.workspace.WorkspaceException
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import com.github.se.jdrnexus.ui.components.LoadState
import com.github.se.jdrnexus.ui.image.ImageUploadState
import com.github.se.jdrnexus.utils.FakeConnectivityRepository
import com.github.se.jdrnexus.utils.FakeImageRepository
import io.mockk.mockk
import java.util.concurrent.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description

@OptIn(ExperimentalCoroutinesApi::class)
class GroupWorkspaceViewModelTest {
  @get:Rule val mainDispatcherRule = GroupWorkspaceMainDispatcherRule()

  // A picked picture: the ViewModel only passes it on to the image repository.
  private val picture: Uri = mockk()

  private fun groupFolder(
      id: String,
      parentId: String = GROUP_ID,
      ownerId: String = OTHER_USER_ID,
      hidden: Boolean = false,
      groups: List<String> = listOf(GROUP_ID),
  ) = groupItem(id, ownerId, DocumentType.FOLDER, parentId, hidden, groups)

  private fun groupFile(
      id: String,
      parentId: String = GROUP_ID,
      ownerId: String = OTHER_USER_ID,
      hidden: Boolean = false,
      groups: List<String> = listOf(GROUP_ID),
      type: DocumentType = DocumentType.TEXT,
      name: String = id,
      // A TEXT file is a lore sheet: by default it holds a readable one.
      content: String = LORE_TEMPLATE,
  ) = groupItem(id, ownerId, type, parentId, hidden, groups, name, content)

  private fun groupItem(
      id: String,
      ownerId: String,
      type: DocumentType,
      parentId: String,
      hidden: Boolean,
      groups: List<String>,
      name: String = id,
      content: String = "",
  ) =
      JDRFile(
          id = id,
          name = name,
          ownerId = ownerId,
          type = type,
          content = content,
          sharedGroupsIds = groups,
          placements =
              groups.associateWith { group ->
                Placement(
                    folderId = if (group == GROUP_ID) parentId else group,
                    isHidden = hidden,
                )
              },
      )

  // Game Masters see hidden root items, while players see only visible items and have fewer
  // permissions.
  @Test
  fun loadsGroupRootAndExposesRolePermissions() = runTest {
    val visible = groupFile("visible")
    val hidden = groupFile("hidden", hidden = true)
    val repository = FakeWorkspaceRepository(listOf(visible, hidden))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)

    runCurrent()

    assertEquals(setOf(visible.id, hidden.id), gm.uiState.value.items.map { it.id }.toSet())
    assertEquals(listOf(visible.id), player.uiState.value.items.map { it.id })
    assertEquals(LoadState.Success, player.uiState.value.loadState)
    assertTrue(gm.uiState.value.isGameMaster)
    assertFalse(player.uiState.value.isGameMaster)
  }

  @Test
  fun exposesGroupNameAndAllPersonalItemsWithEachFolderBeforeItsContent() = runTest {
    val rootFile = JDRFile(id = "root-file", ownerId = OWNER_ID)
    val folder = JDRFile(id = "personal-folder", ownerId = OWNER_ID, type = DocumentType.FOLDER)
    val secondFolder =
        JDRFile(
            id = "second-folder",
            ownerId = OWNER_ID,
            type = DocumentType.FOLDER,
        )
    val nestedFolder =
        JDRFile(
            id = "nested-folder",
            ownerId = OWNER_ID,
            type = DocumentType.FOLDER,
            personalParentId = folder.id,
        )
    val nestedFile =
        JDRFile(
            id = "nested-file",
            ownerId = OWNER_ID,
            personalParentId = nestedFolder.id,
        )
    val secondNestedFile =
        JDRFile(
            id = "second-nested-file",
            ownerId = OWNER_ID,
            personalParentId = secondFolder.id,
        )
    val otherUsersFile = JDRFile(id = "other-users-file", ownerId = OTHER_USER_ID)
    val repository =
        FakeWorkspaceRepository(
            listOf(
                rootFile,
                folder,
                secondFolder,
                nestedFolder,
                nestedFile,
                secondNestedFile,
                otherUsersFile,
            )
        )
    val groupRepository =
        FakeGroupRepository(
            CampaignGroup(
                id = GROUP_ID,
                name = "The Sunken Crown",
                gameMasterId = OWNER_ID,
                participantIds = listOf(OWNER_ID),
            )
        )

    val viewModel =
        GroupWorkspaceViewModel(
            GROUP_ID,
            groupRepository,
            repository,
            FakeAuthRepository(),
            FakeConnectivityRepository(),
            FakeImageRepository(),
        )
    runCurrent()

    assertEquals("The Sunken Crown", viewModel.uiState.value.groupName)
    assertEquals(
        listOf(
            rootFile.id,
            folder.id,
            nestedFolder.id,
            nestedFile.id,
            secondFolder.id,
            secondNestedFile.id,
        ),
        viewModel.uiState.value.personalFiles.map { it.id },
    )
    assertEquals(LoadState.Success, viewModel.uiState.value.loadState)
  }

  @Test
  fun exposesPersonalFilesLoadingFailure() = runTest {
    val repository =
        FakeWorkspaceRepository(
            personalRootFailure = IllegalStateException("Personal Space unavailable")
        )
    val viewModel =
        GroupWorkspaceViewModel(
            GROUP_ID,
            FakeGroupRepository(groupForRole(GroupWorkspaceRole.GAME_MASTER)),
            repository,
            FakeAuthRepository(),
            FakeConnectivityRepository(),
            FakeImageRepository(),
        )
    runCurrent()

    assertEquals(emptyList<JDRFile>(), viewModel.uiState.value.personalFiles)
    assertEquals(
        WorkspaceError.PERSONAL_FILES_LOAD_FAILED,
        viewModel.uiState.value.personalFilesError,
    )
    assertEquals(WorkspaceError.PERSONAL_FILES_LOAD_FAILED, viewModel.uiState.value.errorMessage)
    assertEquals(LoadState.Success, viewModel.uiState.value.loadState)
  }

  @Test
  fun reloadingPersonalFilesClearsTheirLoadingError() = runTest {
    val repository =
        FakeWorkspaceRepository(personalRootFailure = IllegalStateException("unavailable"))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()
    assertEquals(WorkspaceError.PERSONAL_FILES_LOAD_FAILED, gm.uiState.value.errorMessage)

    repository.personalRootFailure = null
    gm.refreshPersonalFiles(OWNER_ID)
    runCurrent()

    assertEquals(null, gm.uiState.value.personalFilesError)
    assertEquals(null, gm.uiState.value.errorMessage)
  }

  @Test
  fun personalFilesErrorStaysShownWhenTheFolderContentsAlsoFailToLoad() = runTest {
    val repository =
        FakeWorkspaceRepository(
            listOf(groupFolder("folder")),
            personalRootFailure = IllegalStateException("unavailable"),
        )
    repository.groupReadFailure = IllegalStateException()
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)

    runCurrent()

    assertEquals(
        LoadState.Error(WorkspaceError.CONTENTS_LOAD_FAILED),
        player.uiState.value.loadState,
    )
    assertEquals(WorkspaceError.PERSONAL_FILES_LOAD_FAILED, player.uiState.value.errorMessage)
  }

  @Test
  fun personalFilesErrorStaysShownWhenTheWorkspaceFailsToLoad() = runTest {
    val repository =
        FakeWorkspaceRepository(
            personalRootFailure = IllegalStateException("unavailable"),
            folderFailures = mapOf(GROUP_ID to IllegalStateException("unavailable")),
        )
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)

    runCurrent()

    assertEquals(
        LoadState.Error(WorkspaceError.WORKSPACE_LOAD_FAILED),
        gm.uiState.value.loadState,
    )
    assertEquals(WorkspaceError.PERSONAL_FILES_LOAD_FAILED, gm.uiState.value.errorMessage)
  }

  @Test
  fun aPlayerMayEditAndRemoveOnlyTheirOwnItems() = runTest {
    val own = groupFile("own", ownerId = OWNER_ID)
    val others = groupFile("others")
    val player = viewModel(FakeWorkspaceRepository(listOf(own, others)), GroupWorkspaceRole.PLAYER)

    runCurrent()

    assertEquals(
        mapOf(
            own.id to ItemPermissions(canEdit = true, canRemove = true),
            others.id to ItemPermissions(canEdit = false, canRemove = false),
        ),
        player.uiState.value.permissions,
    )
  }

  @Test
  fun theGameMasterMayRemoveEveryItemButEditOnlyTheirOwn() = runTest {
    val own = groupFile("own", ownerId = OWNER_ID)
    val players = groupFile("players")
    val gm =
        viewModel(FakeWorkspaceRepository(listOf(own, players)), GroupWorkspaceRole.GAME_MASTER)

    runCurrent()

    assertEquals(
        mapOf(
            own.id to ItemPermissions(canEdit = true, canRemove = true),
            players.id to ItemPermissions(canEdit = false, canRemove = true),
        ),
        gm.uiState.value.permissions,
    )
  }

  @Test
  fun aMemberWhoLeavesTheGroupKeepsNoPermissionsAndNothingToShare() = runTest {
    val groupRepository = FakeGroupRepository(groupForRole(GroupWorkspaceRole.PLAYER))
    val repository =
        FakeWorkspaceRepository(
            listOf(groupFile("own", ownerId = OWNER_ID), JDRFile("notes", ownerId = OWNER_ID))
        )
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER, groupRepository = groupRepository)
    runCurrent()

    groupRepository.group.value = null
    runCurrent()

    assertEquals(emptyMap<String, ItemPermissions>(), player.uiState.value.permissions)
    assertEquals(emptyList<JDRFile>(), player.uiState.value.shareableItems)
  }

  @Test
  fun theShareableItemsAreThePersonalItemsNotYetInTheGroupInTheSameOrder() = runTest {
    val notes = JDRFile("notes", ownerId = OWNER_ID)
    val inGroup = JDRFile("in-group", ownerId = OWNER_ID, sharedGroupsIds = listOf(GROUP_ID))
    val elsewhere =
        JDRFile("elsewhere", ownerId = OWNER_ID, sharedGroupsIds = listOf(OTHER_GROUP_ID))
    val folder = JDRFile("folder", ownerId = OWNER_ID, type = DocumentType.FOLDER)
    val player =
        viewModel(
            FakeWorkspaceRepository(listOf(notes, inGroup, elsewhere, folder)),
            GroupWorkspaceRole.PLAYER,
        )

    runCurrent()

    assertEquals(
        listOf(notes.id, elsewhere.id, folder.id),
        player.uiState.value.shareableItems.map { it.id },
    )
  }

  @Test
  fun aSharedItemIsNoLongerShareable() = runTest {
    val groupRoot =
        JDRFile(
            id = GROUP_ID,
            ownerId = OTHER_USER_ID,
            type = DocumentType.GROUP_ROOT,
            sharedGroupsIds = listOf(GROUP_ID),
        )
    val notes = JDRFile("notes", ownerId = OWNER_ID)
    val player =
        viewModel(FakeWorkspaceRepository(listOf(groupRoot, notes)), GroupWorkspaceRole.PLAYER)
    runCurrent()

    player.shareItem(notes.id)
    runCurrent()

    assertEquals(emptyList<JDRFile>(), player.uiState.value.shareableItems)
  }

  @Test
  fun repeatedGroupUpdatesDoNotReloadWorkspace() = runTest {
    val groupRepository = FakeGroupRepository(groupForRole(GroupWorkspaceRole.GAME_MASTER))
    val repository = FakeWorkspaceRepository()
    val viewModel =
        viewModel(
            repository,
            GroupWorkspaceRole.GAME_MASTER,
            groupRepository = groupRepository,
        )
    runCurrent()

    val initialGroupLoads = repository.groupRootLoads
    val initialPersonalLoads = repository.personalRootLoads
    groupRepository.group.value =
        groupForRole(GroupWorkspaceRole.GAME_MASTER).copy(description = "updated")
    runCurrent()

    assertEquals(initialGroupLoads, repository.groupRootLoads)
    assertEquals(initialPersonalLoads, repository.personalRootLoads)
    assertEquals(GROUP_ID, viewModel.uiState.value.groupId)
  }

  @Test
  fun openFolderSuccessfullyOpensSelectedFolder() = runTest {
    val folder = groupFolder("folder")
    val child = groupFile("child", parentId = folder.id)
    val viewModel =
        viewModel(
            FakeWorkspaceRepository(listOf(folder, child)),
            GroupWorkspaceRole.GAME_MASTER,
        )
    runCurrent()

    viewModel.openFolder(folder.id)
    runCurrent()

    assertEquals(folder.id, viewModel.uiState.value.currentFolderId)
    assertEquals(listOf(""), viewModel.uiState.value.folderHistory)
    assertEquals(listOf(child), viewModel.uiState.value.items)
  }

  @Test
  fun openFolderAtShowsTheFolderAndBackGoesUpThroughItsAncestors() = runTest {
    val parent = groupFolder("parent")
    val childFolder = groupFolder("child-folder", parentId = parent.id)
    val child = groupFile("child", parentId = childFolder.id)
    val viewModel =
        viewModel(
            FakeWorkspaceRepository(listOf(parent, childFolder, child)),
            GroupWorkspaceRole.GAME_MASTER,
        )
    runCurrent()

    viewModel.openFolderAt(childFolder.id, listOf(parent.id))
    runCurrent()

    assertEquals(childFolder.id, viewModel.uiState.value.currentFolderId)
    assertEquals(listOf("", parent.id), viewModel.uiState.value.folderHistory)
    assertEquals(listOf(child), viewModel.uiState.value.items)

    assertTrue(viewModel.navigateBack())
    runCurrent()

    assertEquals(parent.id, viewModel.uiState.value.currentFolderId)
    assertEquals(listOf(childFolder), viewModel.uiState.value.items)

    assertTrue(viewModel.navigateBack())
    runCurrent()

    assertEquals("", viewModel.uiState.value.currentFolderId)
    assertEquals(emptyList<String>(), viewModel.uiState.value.folderHistory)
  }

  @Test
  fun openFolderAtBeforeTheRoleIsKnownOpensTheFolderOnceItIs() = runTest {
    val parent = groupFolder("parent")
    val childFolder = groupFolder("child-folder", parentId = parent.id)
    val child = groupFile("child", parentId = childFolder.id)
    val viewModel =
        viewModel(
            FakeWorkspaceRepository(listOf(parent, childFolder, child)),
            GroupWorkspaceRole.GAME_MASTER,
        )

    // Before runCurrent: the membership has not been read yet.
    viewModel.openFolderAt(childFolder.id, listOf(parent.id))
    runCurrent()

    assertEquals(childFolder.id, viewModel.uiState.value.currentFolderId)
    assertEquals(listOf("", parent.id), viewModel.uiState.value.folderHistory)
    assertEquals(listOf(child), viewModel.uiState.value.items)
  }

  @Test
  fun openFolderAtBeforeTheRoleIsKnownIsDroppedWhenTheUserChanges() = runTest {
    val folder = groupFolder("folder")
    val authRepository = FakeAuthRepository()
    val viewModel =
        viewModel(
            FakeWorkspaceRepository(listOf(folder)),
            GroupWorkspaceRole.GAME_MASTER,
            authRepository = authRepository,
        )

    viewModel.openFolderAt(folder.id, emptyList())
    authRepository.setUser(null)
    runCurrent()
    authRepository.setUser(AuthUser(OWNER_ID, "owner@example.com", "Owner"))
    runCurrent()

    assertEquals("", viewModel.uiState.value.currentFolderId)
    assertEquals(emptyList<String>(), viewModel.uiState.value.folderHistory)
  }

  @Test
  fun openFolderAtReplacesTheHistoryOfTheFolderTheUserWasIn() = runTest {
    val other = groupFolder("other")
    val target = groupFolder("target")
    val viewModel =
        viewModel(FakeWorkspaceRepository(listOf(other, target)), GroupWorkspaceRole.GAME_MASTER)
    runCurrent()
    viewModel.openFolder(other.id)
    runCurrent()

    viewModel.openFolderAt(target.id, emptyList())
    runCurrent()

    assertEquals(target.id, viewModel.uiState.value.currentFolderId)
    assertEquals(listOf(""), viewModel.uiState.value.folderHistory)
  }

  @Test
  fun navigateBackReturnsToPreviousFolder() = runTest {
    val parent = groupFolder("parent")
    val childFolder = groupFolder("child-folder", parentId = parent.id)
    val child = groupFile("child", parentId = childFolder.id)
    val viewModel =
        viewModel(
            FakeWorkspaceRepository(listOf(parent, childFolder, child)),
            GroupWorkspaceRole.GAME_MASTER,
        )
    runCurrent()

    viewModel.openFolder(parent.id)
    runCurrent()
    viewModel.openFolder(childFolder.id)
    runCurrent()

    assertTrue(viewModel.navigateBack())
    runCurrent()

    assertEquals(parent.id, viewModel.uiState.value.currentFolderId)
    assertEquals(listOf(""), viewModel.uiState.value.folderHistory)
    assertEquals(listOf(childFolder), viewModel.uiState.value.items)
  }

  @Test
  fun navigateBackRecoversWhenHistoryFolderNoLongerExists() = runTest {
    val parent = groupFolder("parent")
    val childFolder = groupFolder("child-folder", parentId = parent.id)
    val repository = FakeWorkspaceRepository(listOf(parent, childFolder))
    val viewModel = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()

    viewModel.openFolder(parent.id)
    runCurrent()
    viewModel.openFolder(childFolder.id)
    runCurrent()
    repository.deleteFile(parent.id)

    assertTrue(viewModel.navigateBack())
    runCurrent()

    assertEquals("", viewModel.uiState.value.currentFolderId)
    assertTrue(viewModel.uiState.value.folderHistory.isEmpty())
    assertEquals(WorkspaceError.FOLDER_UNAVAILABLE, viewModel.uiState.value.errorMessage)
  }

  @Test
  fun disappearingFolderResetsHistoryAndAllowsRecoveryAtRoot() = runTest {
    val folder = groupFolder("folder")
    val replacement = groupFolder("replacement")
    val repository = FakeWorkspaceRepository(listOf(folder, replacement))
    val viewModel = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()

    viewModel.openFolder(folder.id)
    runCurrent()
    repository.deleteFile(folder.id)
    runCurrent()

    assertEquals("", viewModel.uiState.value.currentFolderId)
    assertTrue(viewModel.uiState.value.folderHistory.isEmpty())
    assertEquals(listOf(replacement), viewModel.uiState.value.items)

    viewModel.openFolder(replacement.id)
    runCurrent()
    assertEquals(replacement.id, viewModel.uiState.value.currentFolderId)
    assertEquals(listOf(""), viewModel.uiState.value.folderHistory)
  }

  // A user outside the participant list and a deleted group both deny workspace access.
  @Test
  fun nonMemberAndDeletedGroupCannotAccessWorkspace() = runTest {
    val groupRepository =
        FakeGroupRepository(
            CampaignGroup(
                id = GROUP_ID,
                gameMasterId = OTHER_USER_ID,
                participantIds = listOf(OTHER_USER_ID),
            )
        )
    val repository = FakeWorkspaceRepository(listOf(groupFile("file")))
    val viewModel =
        viewModel(
            repository,
            GroupWorkspaceRole.PLAYER,
            groupRepository = groupRepository,
        )

    runCurrent()

    assertEquals(
        LoadState.Error(WorkspaceError.MEMBERSHIP_LOST),
        viewModel.uiState.value.loadState,
    )
    assertTrue(viewModel.uiState.value.items.isEmpty())
    assertFalse(viewModel.uiState.value.isGameMaster)

    groupRepository.group.value = null
    runCurrent()

    assertEquals(
        LoadState.Error(WorkspaceError.MEMBERSHIP_LOST),
        viewModel.uiState.value.loadState,
    )
    assertTrue(viewModel.uiState.value.items.isEmpty())
  }

  // Changing the Game Master to a player reloads visibility and removes privileged permissions.
  @Test
  fun gameMasterLosesPermissionsWhenDemotedToPlayer() = runTest {
    val visible = groupFile("visible")
    val hidden = groupFile("hidden", hidden = true)
    val groupRepository = FakeGroupRepository(groupForRole(GroupWorkspaceRole.GAME_MASTER))
    val viewModel =
        viewModel(
            FakeWorkspaceRepository(listOf(visible, hidden)),
            GroupWorkspaceRole.GAME_MASTER,
            groupRepository = groupRepository,
        )

    runCurrent()
    assertEquals(setOf(visible.id, hidden.id), viewModel.uiState.value.items.map { it.id }.toSet())
    assertTrue(viewModel.uiState.value.isGameMaster)

    groupRepository.group.value =
        CampaignGroup(
            id = GROUP_ID,
            gameMasterId = OTHER_USER_ID,
            participantIds = listOf(OWNER_ID),
        )
    runCurrent()

    assertEquals(listOf(visible.id), viewModel.uiState.value.items.map { it.id })
    assertEquals(LoadState.Success, viewModel.uiState.value.loadState)
    assertFalse(viewModel.uiState.value.isGameMaster)
  }

  // Removing and re-adding a player clears access, then restores the workspace without GM access.
  @Test
  fun playerLosesAndRegainsAccessWhenMembershipChanges() = runTest {
    val file = groupFile("file")
    val groupRepository = FakeGroupRepository(groupForRole(GroupWorkspaceRole.PLAYER))
    val viewModel =
        viewModel(
            FakeWorkspaceRepository(listOf(file)),
            GroupWorkspaceRole.PLAYER,
            groupRepository = groupRepository,
        )

    runCurrent()
    assertEquals(listOf(file), viewModel.uiState.value.items)

    groupRepository.group.value = groupRepository.group.value!!.copy(participantIds = emptyList())
    runCurrent()

    assertEquals(
        LoadState.Error(WorkspaceError.MEMBERSHIP_LOST),
        viewModel.uiState.value.loadState,
    )
    assertTrue(viewModel.uiState.value.items.isEmpty())
    assertEquals("", viewModel.uiState.value.currentFolderId)
    assertFalse(viewModel.uiState.value.isGameMaster)

    groupRepository.group.value = groupForRole(GroupWorkspaceRole.PLAYER)
    runCurrent()

    assertEquals(LoadState.Success, viewModel.uiState.value.loadState)
    assertEquals(listOf(file), viewModel.uiState.value.items)
    assertFalse(viewModel.uiState.value.isGameMaster)
  }

  // Promoting a player to Game Master restores privileged permissions and access to hidden items.
  @Test
  fun playerReceivesGameMasterPermissionsAfterPromotion() = runTest {
    val visible = groupFile("visible")
    val hidden = groupFile("hidden", hidden = true)
    val groupRepository = FakeGroupRepository(groupForRole(GroupWorkspaceRole.PLAYER))
    val viewModel =
        viewModel(
            FakeWorkspaceRepository(listOf(visible, hidden)),
            GroupWorkspaceRole.PLAYER,
            groupRepository = groupRepository,
        )

    runCurrent()
    assertEquals(listOf(visible.id), viewModel.uiState.value.items.map { it.id })
    assertFalse(viewModel.uiState.value.isGameMaster)

    groupRepository.group.value =
        CampaignGroup(
            id = GROUP_ID,
            gameMasterId = OWNER_ID,
            participantIds = listOf(OWNER_ID),
        )
    runCurrent()

    assertEquals(setOf(visible.id, hidden.id), viewModel.uiState.value.items.map { it.id }.toSet())
    assertEquals(LoadState.Success, viewModel.uiState.value.loadState)
    assertTrue(viewModel.uiState.value.isGameMaster)
  }

  // A membership flow failure clears the selected workspace, identity, and permissions.
  @Test
  fun membershipFlowFailureClearsWorkspaceAccess() = runTest {
    val folder = groupFolder("selected", ownerId = OWNER_ID)
    val file = groupFile("file", parentId = folder.id, ownerId = OWNER_ID)
    val groupRepository = FakeGroupRepository(groupForRole(GroupWorkspaceRole.GAME_MASTER))
    val viewModel =
        viewModel(
            FakeWorkspaceRepository(listOf(folder, file)),
            GroupWorkspaceRole.GAME_MASTER,
            groupRepository = groupRepository,
        )
    runCurrent()
    viewModel.loadWorkspace(folder.id)
    runCurrent()
    assertEquals(listOf(file), viewModel.uiState.value.items)

    groupRepository.fail(IllegalStateException("membership unavailable"))
    runCurrent()

    assertEquals("", viewModel.uiState.value.currentUserId)
    assertTrue(viewModel.uiState.value.items.isEmpty())
    assertEquals("", viewModel.uiState.value.currentFolderId)
    assertEquals("", viewModel.uiState.value.currentFolderName)
    assertFalse(viewModel.uiState.value.isGameMaster)
    assertEquals(
        LoadState.Error(WorkspaceError.MEMBERSHIP_LOAD_FAILED),
        viewModel.uiState.value.loadState,
    )
  }

  // Being removed from the group and failing to read the membership clear the same access: the
  // Game Master's role, the user, the group, the open folder and its history. Only the error
  // differs.
  @Test
  fun removalAndMembershipFailureClearTheSameAccess() = runTest {
    val folder = groupFolder("selected", ownerId = OWNER_ID)
    val file = groupFile("file", parentId = folder.id, ownerId = OWNER_ID)
    val group =
        CampaignGroup(
            id = GROUP_ID,
            name = GROUP_NAME,
            gameMasterId = OWNER_ID,
            participantIds = listOf(OWNER_ID),
        )
    val removedGroup = FakeGroupRepository(group)
    val failedGroup = FakeGroupRepository(group)
    val removed =
        viewModel(
            FakeWorkspaceRepository(listOf(folder, file)),
            GroupWorkspaceRole.GAME_MASTER,
            groupRepository = removedGroup,
        )
    val failed =
        viewModel(
            FakeWorkspaceRepository(listOf(folder, file)),
            GroupWorkspaceRole.GAME_MASTER,
            groupRepository = failedGroup,
        )
    runCurrent()
    removed.openFolder(folder.id)
    failed.openFolder(folder.id)
    runCurrent()
    for (viewModel in listOf(removed, failed)) {
      val before = viewModel.uiState.value
      assertTrue(before.isGameMaster)
      assertEquals(OWNER_ID, before.currentUserId)
      assertEquals(GROUP_NAME, before.groupName)
      assertEquals(folder.id, before.currentFolderId)
      assertEquals(listOf(""), before.folderHistory)
      assertEquals(listOf(file), before.items)
    }

    removedGroup.group.value =
        group.copy(gameMasterId = OTHER_USER_ID, participantIds = listOf(OTHER_USER_ID))
    failedGroup.fail(IllegalStateException("membership unavailable"))
    runCurrent()

    val afterRemoval = removed.uiState.value
    assertEquals("", afterRemoval.currentUserId)
    assertEquals("", afterRemoval.groupId)
    assertEquals("", afterRemoval.groupName)
    assertEquals(emptyList<JDRFile>(), afterRemoval.items)
    assertEquals("", afterRemoval.currentFolderId)
    assertEquals(emptyList<String>(), afterRemoval.folderHistory)
    assertFalse(afterRemoval.isGameMaster)
    assertEquals(
        LoadState.Error(WorkspaceError.MEMBERSHIP_LOST),
        afterRemoval.loadState,
    )
    assertEquals(
        afterRemoval.copy(loadState = LoadState.Error(WorkspaceError.MEMBERSHIP_LOAD_FAILED)),
        failed.uiState.value,
    )
  }

  // Membership-flow cancellation stops observation without turning cancellation into an error.
  @Test
  fun membershipFlowCancellationIsNotReportedAsAnError() = runTest {
    val file = groupFile("file")
    val groupRepository = FakeGroupRepository(groupForRole(GroupWorkspaceRole.PLAYER))
    val viewModel =
        viewModel(
            FakeWorkspaceRepository(listOf(file)),
            GroupWorkspaceRole.PLAYER,
            groupRepository = groupRepository,
        )
    runCurrent()
    assertEquals(listOf(file), viewModel.uiState.value.items)

    groupRepository.fail(CancellationException("membership observation cancelled"))
    runCurrent()

    assertEquals(LoadState.Success, viewModel.uiState.value.loadState)
    assertEquals(listOf(file), viewModel.uiState.value.items)
    assertFalse(viewModel.uiState.value.isGameMaster)
  }

  // Players retain access to their own hidden items and folders containing them, but not unrelated
  // hidden content.
  @Test
  fun playersSeeOwnedHiddenItemsAndFoldersWithOwnedDescendantsOnly() = runTest {
    val hiddenOwned = groupFile("hidden-owned", ownerId = OWNER_ID, hidden = true)
    val hiddenFolder = groupFolder("owned-folder", hidden = true)
    val ownedChild =
        groupFile("owned-child", parentId = hiddenFolder.id, ownerId = OWNER_ID, hidden = true)
    val unrelatedHiddenFolder = groupFolder("unrelated-hidden", hidden = true)
    val unrelatedHiddenChild =
        groupFile("unrelated-child", parentId = unrelatedHiddenFolder.id, hidden = true)
    val hiddenFile = groupFile("hidden-file", hidden = true)
    val repository =
        FakeWorkspaceRepository(
            listOf(
                hiddenOwned,
                hiddenFolder,
                ownedChild,
                unrelatedHiddenFolder,
                unrelatedHiddenChild,
                hiddenFile,
            )
        )
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()

    assertEquals(
        setOf(hiddenOwned.id, hiddenFolder.id),
        player.uiState.value.items.map { it.id }.toSet(),
    )
    player.loadWorkspace(hiddenFolder.id)
    runCurrent()
    assertEquals(listOf(ownedChild.id), player.uiState.value.items.map { it.id })

    player.loadWorkspace(unrelatedHiddenFolder.id)
    runCurrent()
    assertEquals(
        LoadState.Error(WorkspaceError.FOLDER_FORBIDDEN),
        player.uiState.value.loadState,
    )
    assertTrue(player.uiState.value.items.isEmpty())
  }

  // A hidden ancestor conceals unowned descendants without concealing a player's own placed items.
  @Test
  fun hiddenAncestorHidesUnownedDescendantsButNotOwnedItems() = runTest {
    val hiddenParent = groupFolder("hidden-parent", hidden = true)
    val nested = groupFolder("nested", parentId = hiddenParent.id)
    val unowned = groupFile("unowned", parentId = nested.id)
    val owned = groupFile("owned", parentId = nested.id, ownerId = OWNER_ID)
    val nestedOwned = groupFile("nested-owned", parentId = nested.id, ownerId = OWNER_ID)
    val repository =
        FakeWorkspaceRepository(listOf(hiddenParent, nested, unowned, owned, nestedOwned))
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()

    player.loadWorkspace(nested.id)
    runCurrent()

    assertEquals(setOf(owned.id, nestedOwned.id), player.uiState.value.items.map { it.id }.toSet())
    assertEquals(LoadState.Success, player.uiState.value.loadState)
  }

  @Test
  fun aPlayerOpeningANestedFolderReadsNoParentFolderOneByOne() = runTest {
    val top = groupFolder("top")
    val middle = groupFolder("middle", parentId = top.id)
    val deep = groupFolder("deep", parentId = middle.id)
    val file = groupFile("file", parentId = deep.id)
    val repository = FakeWorkspaceRepository(listOf(top, middle, deep, file))
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()
    repository.fileReads.clear()

    player.loadWorkspace(deep.id)
    runCurrent()

    assertEquals(listOf(file.id), player.uiState.value.items.map { it.id })
    assertEquals(setOf(deep.id), repository.fileReads.toSet())
  }

  @Test
  fun aPlayerListingTheGroupRootReadsTheGroupOnce() = runTest {
    val file = groupFile("file")
    val repository = FakeWorkspaceRepository(listOf(file))

    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()

    assertEquals(listOf(file.id), player.uiState.value.items.map { it.id })
    assertEquals(1, repository.groupReads)
  }

  @Test
  fun aPlayerOpeningAFolderReadsTheGroupOnce() = runTest {
    val folder = groupFolder("folder")
    val file = groupFile("file", parentId = folder.id)
    val repository = FakeWorkspaceRepository(listOf(folder, file))
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()
    val readsBefore = repository.groupReads

    player.loadWorkspace(folder.id)
    runCurrent()

    assertEquals(listOf(file.id), player.uiState.value.items.map { it.id })
    assertEquals(1, repository.groupReads - readsBefore)
  }

  // Game Masters can enter hidden group folders, but folders outside the group are inaccessible to
  // either role.
  @Test
  fun gameMasterCanNavigateHiddenFoldersButNeitherRoleCanOpenUnsharedFolders() = runTest {
    val hidden = groupFolder("hidden", hidden = true)
    val hiddenChild = groupFile("child", parentId = hidden.id, hidden = true)
    val unshared =
        groupFolder(
            "unshared",
            groups = emptyList(),
        )
    val repository = FakeWorkspaceRepository(listOf(hidden, hiddenChild, unshared))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()

    gm.loadWorkspace(hidden.id)
    runCurrent()
    assertEquals(listOf(hiddenChild), gm.uiState.value.items)

    gm.loadWorkspace(unshared.id)
    runCurrent()
    assertTrue(gm.uiState.value.loadState is LoadState.Error)
    player.loadWorkspace(hidden.id)
    runCurrent()
    assertEquals(LoadState.Error(WorkspaceError.FOLDER_FORBIDDEN), player.uiState.value.loadState)
  }

  // Ancestor visibility is rechecked on reload, not observed live while a player stays in a nested
  // folder.
  @Test
  fun reloadingRechecksAncestorVisibilityButDoesNotSubscribeToAncestorChanges() = runTest {
    val ancestor = groupFolder("ancestor")
    val nested = groupFolder("nested", parentId = ancestor.id)
    val child = groupFile("child", parentId = nested.id)
    val repository = FakeWorkspaceRepository(listOf(ancestor, nested, child))
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()
    player.loadWorkspace(nested.id)
    runCurrent()
    assertEquals(listOf(child), player.uiState.value.items)

    repository.replaceFile(
        ancestor.copy(placements = ancestor.placements + (GROUP_ID to Placement(GROUP_ID, true)))
    )
    runCurrent()

    // The selected folder flow is unchanged; ancestor metadata is checked on the next load.
    assertEquals(LoadState.Success, player.uiState.value.loadState)
    assertEquals(listOf(child), player.uiState.value.items)

    player.loadWorkspace("")
    runCurrent()
    assertTrue(player.uiState.value.items.isEmpty())

    player.loadWorkspace(nested.id)
    runCurrent()
    assertEquals(LoadState.Error(WorkspaceError.FOLDER_FORBIDDEN), player.uiState.value.loadState)
    assertTrue(player.uiState.value.items.isEmpty())

    repository.replaceFile(ancestor.withoutPlacement(GROUP_ID))
    player.loadWorkspace(nested.id)
    runCurrent()
    assertEquals(LoadState.Error(WorkspaceError.FOLDER_FORBIDDEN), player.uiState.value.loadState)
  }

  // An exception while evaluating visible folders becomes a workspace error with a clear fallback
  // message.
  @Test
  fun workspaceVisibilityFailureClearsItemsAndReportsFallbackMessage() = runTest {
    val repository = FakeWorkspaceRepository(listOf(groupFolder("folder")))
    repository.groupReadFailure = IllegalStateException()
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)

    runCurrent()

    assertTrue(player.uiState.value.items.isEmpty())
    assertEquals(
        LoadState.Error(WorkspaceError.CONTENTS_LOAD_FAILED),
        player.uiState.value.loadState,
    )
    assertEquals(WorkspaceError.CONTENTS_LOAD_FAILED, player.uiState.value.errorMessage)
  }

  // Cancellation during workspace collection is propagated and does not become an error state.
  @Test
  fun workspaceLoadCancellationIsNotReportedAsAnError() = runTest {
    val cancellation = CancellationException("workspace collection cancelled")
    val repository =
        FakeWorkspaceRepository(
            listOf(groupFile("file")),
            folderFailures = mapOf(GROUP_ID to cancellation),
        )
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)

    runCurrent()

    assertEquals(LoadState.Loading, player.uiState.value.loadState)
    assertTrue(player.uiState.value.items.isEmpty())
    assertEquals(null, player.uiState.value.errorMessage)
  }

  // A suspended older request is canceled, and its later folder emissions cannot replace current
  // content.
  @Test
  fun loadsCancelStaleRequestsAndKeepCurrentFolderItems() = runTest {
    val slowFolder = groupFolder("slow")
    val fastFolder = groupFolder("fast")
    val slow = groupFile("slow-item", parentId = slowFolder.id)
    val fast = groupFile("fast-item", parentId = fastFolder.id)
    val slowGate = CompletableDeferred<Unit>()
    val repository =
        FakeWorkspaceRepository(
            listOf(slowFolder, fastFolder, slow, fast),
            folderGates = mapOf(slowFolder.id to slowGate),
        )
    val viewModel = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()

    viewModel.loadWorkspace(slowFolder.id)
    runCurrent()
    assertTrue(repository.folderStarts.getValue(slowFolder.id).isCompleted)
    assertTrue(viewModel.uiState.value.loadState is LoadState.Loading)

    viewModel.loadWorkspace(fastFolder.id)
    runCurrent()
    assertTrue(slowFolder.id in repository.cancelledFolderRequests)
    assertTrue(fastFolder.id in repository.folderRequests)
    assertEquals(listOf(fast), viewModel.uiState.value.items)

    // The old collection has been canceled, but its repository flow remains independently
    // writable.
    slowGate.complete(Unit)
    repository.emitFolderItems(
        slowFolder.id,
        listOf(groupFile("late-slow", parentId = slowFolder.id)),
    )
    runCurrent()

    assertEquals(fastFolder.id, viewModel.uiState.value.currentFolderId)
    assertEquals(listOf(fast), viewModel.uiState.value.items)
    assertEquals(LoadState.Success, viewModel.uiState.value.loadState)
  }

  // A Game Master's new folder uses the placement of the selected parent.
  @Test
  fun gameMasterCreatesFolderInSelectedWorkspace() = runTest {
    val parent = groupFolder("parent")
    val repository = FakeWorkspaceRepository(listOf(parent))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()
    gm.loadWorkspace(parent.id)
    runCurrent()

    gm.createFolder(" New folder ")
    runCurrent()

    val created = repository.files.getValue("new-folder-1")
    assertEquals("New folder", created.name)
    assertEquals(OWNER_ID, created.ownerId)
    assertEquals(Placement(parent.id, false), created.placements[GROUP_ID])
    assertEquals(listOf(created), gm.uiState.value.items)
  }

  // A player's folder at the group root is stored with all its expected fields.
  @Test
  fun playerCreatesFolderInGroupRootWithExpectedFields() = runTest {
    val repository = FakeWorkspaceRepository()
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()

    player.createFolder(" Maps ")
    runCurrent()

    val expected =
        JDRFile(
            id = "new-folder-1",
            name = "Maps",
            ownerId = OWNER_ID,
            sharedGroupsIds = listOf(GROUP_ID),
            placements = mapOf(GROUP_ID to Placement(GROUP_ID, false)),
            personalParentId = PERSONAL_ROOT_ID,
            type = DocumentType.FOLDER,
            content = "",
        )
    assertEquals(expected, repository.files.getValue("new-folder-1"))
    assertEquals(listOf(expected), player.uiState.value.items)
    assertEquals(null, player.uiState.value.errorMessage)
  }

  // Each created item gets its own document ID.
  @Test
  fun playerCreatedFoldersReceiveDistinctIds() = runTest {
    val repository = FakeWorkspaceRepository()
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()

    player.createFolder("First")
    player.createFolder("Second")
    runCurrent()

    assertEquals(
        mapOf("new-folder-1" to "First", "new-folder-2" to "Second"),
        repository.files.mapValues { it.value.name },
    )
  }

  // A folder created inside a visible folder stays visible.
  @Test
  fun playerCreatesVisibleFolderInsideVisibleFolder() = runTest {
    val parent = groupFolder("visible-parent")

    val created = createFolderAsPlayerIn(parent.id, listOf(parent))

    assertEquals(Placement(parent.id, false), created.placements[GROUP_ID])
  }

  // A player can create inside their own hidden folder, and the new folder is hidden.
  @Test
  fun playerCreatesHiddenFolderInsideOwnHiddenFolder() = runTest {
    val parent = groupFolder("own-hidden", ownerId = OWNER_ID, hidden = true)

    val created = createFolderAsPlayerIn(parent.id, listOf(parent))

    assertEquals(Placement(parent.id, true), created.placements[GROUP_ID])
  }

  // A foreign hidden folder directly holding the player's item accepts new folders.
  @Test
  fun playerCreatesHiddenFolderInsideHiddenFolderHoldingOwnedItem() = runTest {
    val parent = groupFolder("foreign-hidden", hidden = true)
    val owned = groupFile("owned", parentId = parent.id, ownerId = OWNER_ID, hidden = true)

    val created = createFolderAsPlayerIn(parent.id, listOf(parent, owned))

    assertEquals(Placement(parent.id, true), created.placements[GROUP_ID])
  }

  // An item owned deeper in the tree also grants access to the hidden ancestor.
  @Test
  fun playerCreatesHiddenFolderInsideHiddenFolderWithOwnedDescendant() = runTest {
    val parent = groupFolder("foreign-hidden", hidden = true)
    val child = groupFolder("foreign-child", parentId = parent.id, hidden = true)
    val owned = groupFile("owned", parentId = child.id, ownerId = OWNER_ID, hidden = true)

    val created = createFolderAsPlayerIn(parent.id, listOf(parent, child, owned))

    assertEquals(Placement(parent.id, true), created.placements[GROUP_ID])
  }

  // A player can also create a character inside a hidden folder they can access.
  @Test
  fun playerCreatesHiddenCharacterInsideAccessibleHiddenFolder() = runTest {
    val parent = groupFolder("own-hidden", ownerId = OWNER_ID, hidden = true)
    val repository = FakeWorkspaceRepository(listOf(parent))
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()
    player.loadWorkspace(parent.id)
    runCurrent()

    player.createSheet(DocumentType.CHARACTER, CHARACTER_NAME) {}
    runCurrent()

    assertEquals(
        Placement(parent.id, true),
        repository.files.getValue("new-folder-1").placements[GROUP_ID],
    )
  }

  // A hidden folder with nothing owned by the player can be neither opened nor filled.
  @Test
  fun playerCannotOpenOrCreateInsideForeignHiddenFolder() = runTest {
    val hidden = groupFolder("foreign-hidden", hidden = true)
    val foreignChild = groupFile("foreign-file", parentId = hidden.id, hidden = true)
    val repository = FakeWorkspaceRepository(listOf(hidden, foreignChild))
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    val createdIds = mutableListOf<String>()
    runCurrent()
    assertEquals(emptyList<JDRFile>(), player.uiState.value.items)

    player.loadWorkspace(hidden.id)
    runCurrent()
    assertEquals(WorkspaceError.FOLDER_FORBIDDEN, player.uiState.value.errorMessage)
    assertEquals(emptyList<JDRFile>(), player.uiState.value.items)

    player.clearError()
    player.createFolder("Intruder")
    runCurrent()
    assertEquals(WorkspaceError.FOLDER_FORBIDDEN, player.uiState.value.errorMessage)

    player.clearError()
    player.createSheet(DocumentType.CHARACTER, CHARACTER_NAME) { createdIds += it.id }
    runCurrent()
    assertEquals(WorkspaceError.FOLDER_FORBIDDEN, player.uiState.value.errorMessage)
    assertEquals(emptyList<String>(), createdIds)
    assertEquals(setOf(hidden, foreignChild), repository.files.values.toSet())
  }

  // The Game Master can still create inside any hidden folder.
  @Test
  fun gameMasterCreatesHiddenFolderInsideForeignHiddenFolder() = runTest {
    val parent = groupFolder("foreign-hidden", hidden = true)
    val repository = FakeWorkspaceRepository(listOf(parent))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()
    gm.loadWorkspace(parent.id)
    runCurrent()

    gm.createFolder("Secrets")
    runCurrent()

    assertEquals(
        Placement(parent.id, true),
        repository.files.getValue("new-folder-1").placements[GROUP_ID],
    )
  }

  // Owning a folder gives a player no rights over other members' files inside it.
  @Test
  fun playerFolderOwnershipDoesNotGrantManagementOfForeignFiles() = runTest {
    val folder = groupFolder("own-folder", ownerId = OWNER_ID)
    val foreign = groupFile("foreign", parentId = folder.id)
    val repository = FakeWorkspaceRepository(listOf(folder, foreign))
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()
    player.loadWorkspace(folder.id)
    runCurrent()

    player.editItem(foreign.copy(name = "Renamed"))
    runCurrent()
    assertEquals(
        WorkspaceError.NOT_OWNER,
        player.uiState.value.errorMessage,
    )

    player.clearError()
    player.setItemHidden(foreign, true)
    runCurrent()
    assertEquals(
        WorkspaceError.FORBIDDEN,
        player.uiState.value.errorMessage,
    )

    player.clearError()
    player.removeItem(foreign)
    runCurrent()
    assertEquals(
        WorkspaceError.FORBIDDEN,
        player.uiState.value.errorMessage,
    )
    assertEquals(foreign, repository.files.getValue(foreign.id))
    assertTrue(repository.hiddenRequests.isEmpty())
    assertTrue(repository.removeRequests.isEmpty())
  }

  // A repository failure is shown to the player and leaves nothing behind.
  @Test
  fun failedFolderCreationReportsError() = runTest {
    val repository = FakeWorkspaceRepository().apply { createFailure = Exception("Create denied") }
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()

    player.createFolder("Maps")
    runCurrent()

    assertEquals(WorkspaceError.CREATE_FOLDER_FAILED, player.uiState.value.errorMessage)
    assertFalse(player.uiState.value.isOperationInProgress)
    assertEquals(emptyMap<String, JDRFile>(), repository.files.toMap())
  }

  // Someone outside the group still cannot create a folder.
  @Test
  fun nonMemberCannotCreateFolder() = runTest {
    val repository = FakeWorkspaceRepository()
    val group =
        CampaignGroup(
            id = GROUP_ID,
            gameMasterId = OTHER_USER_ID,
            participantIds = listOf(OTHER_USER_ID),
        )
    val outsider =
        viewModel(
            repository,
            GroupWorkspaceRole.PLAYER,
            groupRepository = FakeGroupRepository(group),
        )
    runCurrent()

    outsider.createFolder("Maps")
    runCurrent()

    assertEquals(WorkspaceError.NOT_MEMBER, outsider.uiState.value.errorMessage)
    assertEquals(emptyMap<String, JDRFile>(), repository.files.toMap())
  }

  // Players may add their own files to an accessible folder using the requested placement.
  @Test
  fun playerAddsOwnedFileToSelectedFolder() = runTest {
    val hiddenParent = groupFolder("hidden-parent", hidden = true)
    val ownedAnchor = groupFile("owned-anchor", parentId = hiddenParent.id, ownerId = OWNER_ID)
    val file = JDRFile(id = "personal", ownerId = OWNER_ID, personalParentId = "personal-root")
    val repository = FakeWorkspaceRepository(listOf(hiddenParent, ownedAnchor, file))
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()
    player.loadWorkspace(hiddenParent.id)
    runCurrent()

    player.shareItem(file.id)
    runCurrent()

    assertEquals(
        listOf(AddRequest(file.id, GROUP_ID, hiddenParent.id, isHidden = false)),
        repository.addRequests,
    )
    val shared = repository.files.getValue(file.id)
    assertEquals(listOf(GROUP_ID), shared.sharedGroupsIds)
    assertEquals(Placement(hiddenParent.id, false), shared.placements[GROUP_ID])
    assertEquals("personal-root", shared.personalParentId)
    assertEquals(
        setOf(ownedAnchor.id, file.id),
        player.uiState.value.items.map { it.id }.toSet(),
    )
  }

  // Game Masters can add their own files but ownership still prevents adding another member's file.
  @Test
  fun gameMasterCanAddOwnedFileButCannotAddAnotherUsersFile() = runTest {
    val groupRoot =
        JDRFile(
            id = GROUP_ID,
            ownerId = OWNER_ID,
            type = DocumentType.GROUP_ROOT,
            sharedGroupsIds = listOf(GROUP_ID),
        )
    val owned = JDRFile(id = "owned", ownerId = OWNER_ID)
    val foreign = JDRFile(id = "foreign", ownerId = OTHER_USER_ID)
    val repository = FakeWorkspaceRepository(listOf(groupRoot, owned, foreign))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()

    gm.shareItem(owned.id)
    runCurrent()
    assertEquals(
        Placement(GROUP_ID, false),
        repository.files.getValue(owned.id).placements[GROUP_ID],
    )
    assertEquals(null, gm.uiState.value.errorMessage)

    gm.shareItem(foreign.id)
    runCurrent()
    assertEquals(WorkspaceError.CANNOT_SHARE_OTHER_OWNERS_ITEM, gm.uiState.value.errorMessage)
    assertTrue(GROUP_ID !in repository.files.getValue(foreign.id).sharedGroupsIds)
    assertEquals(
        listOf(AddRequest(owned.id, GROUP_ID, GROUP_ID, isHidden = false)),
        repository.addRequests,
    )
  }

  // Players cannot add someone else's file or add a file that already has a placement in the group.
  @Test
  fun playersCannotAddFilesTheyDoNotOwnOrItemsAlreadyInGroup() = runTest {
    val groupRoot =
        JDRFile(
            id = GROUP_ID,
            ownerId = OWNER_ID,
            type = DocumentType.GROUP_ROOT,
            sharedGroupsIds = listOf(GROUP_ID),
        )
    val foreign = JDRFile(id = "foreign", ownerId = OTHER_USER_ID)
    val alreadyShared = groupFile("shared", ownerId = OWNER_ID)
    val repository = FakeWorkspaceRepository(listOf(groupRoot, foreign, alreadyShared))
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()

    player.shareItem(foreign.id)
    runCurrent()
    assertEquals(WorkspaceError.CANNOT_SHARE_OTHER_OWNERS_ITEM, player.uiState.value.errorMessage)
    assertTrue(GROUP_ID !in repository.files.getValue(foreign.id).sharedGroupsIds)
    assertTrue(repository.addRequests.isEmpty())

    player.clearError()
    player.shareItem(alreadyShared.id)
    runCurrent()
    assertEquals(WorkspaceError.ALREADY_SHARED, player.uiState.value.errorMessage)
    assertEquals(alreadyShared, repository.files.getValue(alreadyShared.id))
    assertTrue(repository.addRequests.isEmpty())
  }

  // A player removed from the group cannot share into its root, where no folder check runs.
  @Test
  fun removedPlayerCannotShareIntoGroupRoot() = runTest {
    val owned = JDRFile(id = "owned", ownerId = OWNER_ID)
    val repository = FakeWorkspaceRepository(listOf(owned))
    val groupRepository = FakeGroupRepository(groupForRole(GroupWorkspaceRole.PLAYER))
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER, groupRepository = groupRepository)
    runCurrent()
    groupRepository.group.value = groupRepository.group.value!!.copy(participantIds = emptyList())
    runCurrent()

    player.shareItem(owned.id)
    runCurrent()

    assertEquals(WorkspaceError.NOT_MEMBER, player.uiState.value.errorMessage)
    assertEquals(emptyList<AddRequest>(), repository.addRequests)
    assertEquals(emptyList<String>(), repository.files.getValue(owned.id).sharedGroupsIds)
  }

  // The ViewModel forwards hide/reveal requests and reflects the selected folder's visibility.
  @Test
  fun gameMasterCanHideAndRevealFolder() = runTest {
    val folder = groupFolder("folder")
    val nested = groupFolder("nested", parentId = folder.id)
    val child = groupFile("child", parentId = nested.id)
    val repository = FakeWorkspaceRepository(listOf(folder, nested, child))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()

    gm.setItemHidden(folder, true)
    runCurrent()
    assertTrue(repository.files.getValue(folder.id).placements.getValue(GROUP_ID).isHidden)
    assertFalse(repository.files.getValue(nested.id).placements.getValue(GROUP_ID).isHidden)
    assertFalse(repository.files.getValue(child.id).placements.getValue(GROUP_ID).isHidden)
    assertEquals(listOf(folder.id to true), repository.hiddenRequests)
    assertTrue(player.uiState.value.items.isEmpty())

    gm.setItemHidden(repository.files.getValue(folder.id), false)
    runCurrent()
    assertFalse(repository.files.getValue(folder.id).placements.getValue(GROUP_ID).isHidden)
    assertFalse(repository.files.getValue(nested.id).placements.getValue(GROUP_ID).isHidden)
    assertFalse(repository.files.getValue(child.id).placements.getValue(GROUP_ID).isHidden)
    assertEquals(listOf(folder.id to true, folder.id to false), repository.hiddenRequests)

    assertEquals(listOf(folder.id), player.uiState.value.items.map { it.id })
    player.loadWorkspace(nested.id)
    runCurrent()
    assertEquals(listOf(child.id), player.uiState.value.items.map { it.id })
  }

  // check that the game master can reveal any items inside a group
  @Test
  fun gameMasterCanRevealAnotherPlayersHiddenFile() = runTest {
    val foreignFile =
        groupFile(
            "foreign-file",
            ownerId = OTHER_USER_ID,
            hidden = true,
        )
    val repository = FakeWorkspaceRepository(listOf(foreignFile))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)

    runCurrent()

    // Initially, the file is hidden.
    assertTrue(repository.files.getValue(foreignFile.id).placements.getValue(GROUP_ID).isHidden)

    // The GameMaster can reveal another player's file.
    gm.setItemHidden(foreignFile, false)
    runCurrent()

    assertFalse(repository.files.getValue(foreignFile.id).placements.getValue(GROUP_ID).isHidden)
    assertEquals(
        listOf(foreignFile.id to false),
        repository.hiddenRequests,
    )
    assertEquals(null, gm.uiState.value.errorMessage)
  }

  // Players cannot hide or reveal another member's item.
  @Test
  fun playerCannotHideOrRevealForeignItem() = runTest {
    val item = groupFile("foreign")
    val hiddenItem = groupFile("hidden-foreign", hidden = true)
    val repository = FakeWorkspaceRepository(listOf(item, hiddenItem))
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()

    player.setItemHidden(item, true)
    runCurrent()
    assertEquals(
        WorkspaceError.FORBIDDEN,
        player.uiState.value.errorMessage,
    )
    assertFalse(repository.files.getValue(item.id).placements.getValue(GROUP_ID).isHidden)

    player.clearError()
    player.setItemHidden(item, false)
    runCurrent()
    assertEquals(
        WorkspaceError.FORBIDDEN,
        player.uiState.value.errorMessage,
    )
    assertFalse(repository.files.getValue(item.id).placements.getValue(GROUP_ID).isHidden)

    player.clearError()
    player.setItemHidden(hiddenItem, false)
    runCurrent()
    assertEquals(WorkspaceError.ITEM_FORBIDDEN, player.uiState.value.errorMessage)
    assertTrue(repository.files.getValue(hiddenItem.id).placements.getValue(GROUP_ID).isHidden)
    assertTrue(repository.hiddenRequests.isEmpty())
  }

  // Players can hide and reveal their own group items.
  @Test
  fun playerCanHideAndRevealOwnItem() = runTest {
    val item = groupFile("owned", ownerId = OWNER_ID)
    val repository = FakeWorkspaceRepository(listOf(item))
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()

    player.setItemHidden(item, true)
    runCurrent()
    assertEquals(null, player.uiState.value.errorMessage)
    assertTrue(repository.files.getValue(item.id).placements.getValue(GROUP_ID).isHidden)

    player.setItemHidden(repository.files.getValue(item.id), false)
    runCurrent()
    assertEquals(null, player.uiState.value.errorMessage)
    assertFalse(repository.files.getValue(item.id).placements.getValue(GROUP_ID).isHidden)
    assertEquals(listOf(item.id to true, item.id to false), repository.hiddenRequests)
  }

  // A visibility repository failure is exposed through the shared workspace error state.
  @Test
  fun visibilityChangeFailureSetsError() = runTest {
    val item = groupFile("owned", ownerId = OWNER_ID)
    val repository = FakeWorkspaceRepository(listOf(item))
    repository.hiddenFailure = IllegalStateException("visibility update failed")
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()

    player.setItemHidden(item, true)
    runCurrent()

    assertEquals(WorkspaceError.VISIBILITY_FAILED, player.uiState.value.errorMessage)
    assertFalse(player.uiState.value.isOperationInProgress)
    assertFalse(repository.files.getValue(item.id).placements.getValue(GROUP_ID).isHidden)
  }

  // A missing selected folder redirects to the root while preserving its transient error.
  @Test
  fun missingFolderErrorSurvivesRedirectToRoot() = runTest {
    val folder = groupFolder("folder")
    val repository = FakeWorkspaceRepository(listOf(folder))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()

    gm.loadWorkspace(folder.id)
    runCurrent()
    repository.deleteFile(folder.id)
    runCurrent()

    assertEquals("", gm.uiState.value.currentFolderId)
    assertEquals(WorkspaceError.FOLDER_UNAVAILABLE, gm.uiState.value.errorMessage)
    assertEquals(LoadState.Success, gm.uiState.value.loadState)
  }

  // Revealing an owned item inside a hidden folder reaches the repository, and its refusal is
  // shown.
  // The reveal rule itself is tested in WorkspaceRepositoryFirestoreTest.
  @Test
  fun revealInsideHiddenParentShowsTheRepositoryRefusal() = runTest {
    val parent = groupFolder("hidden-parent", ownerId = OWNER_ID, hidden = true)
    val item = groupFile("owned-child", parentId = parent.id, ownerId = OWNER_ID, hidden = true)
    val repository = FakeWorkspaceRepository(listOf(parent, item))
    repository.hiddenFailure = WorkspaceException(WorkspaceError.PARENT_HIDDEN)
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()
    player.loadWorkspace(parent.id)
    runCurrent()

    player.setItemHidden(item, false)
    runCurrent()

    assertEquals(listOf(item.id to false), repository.hiddenRequests)
    assertEquals(WorkspaceError.PARENT_HIDDEN, player.uiState.value.errorMessage)
    assertTrue(repository.files.getValue(item.id).placements.getValue(GROUP_ID).isHidden)
  }

  // Players can edit and remove their own group items, but cannot use a forged owner field.
  @Test
  fun playersMayEditAndRemoveOnlyTheirOwnGroupItems() = runTest {
    val folder = groupFolder("folder")
    val owned = groupFile("owned", parentId = folder.id, ownerId = OWNER_ID)
    val foreign = groupFile("foreign", parentId = folder.id)
    val repository = FakeWorkspaceRepository(listOf(folder, owned, foreign))
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()
    player.loadWorkspace(folder.id)
    runCurrent()

    player.editItem(foreign.copy(name = "forged", ownerId = OWNER_ID))
    runCurrent()
    assertEquals(WorkspaceError.NOT_OWNER, player.uiState.value.errorMessage)
    assertEquals(foreign, repository.files.getValue(foreign.id))

    player.clearError()
    player.removeItem(foreign)
    runCurrent()
    assertEquals(
        WorkspaceError.FORBIDDEN,
        player.uiState.value.errorMessage,
    )
    assertEquals(foreign, repository.files.getValue(foreign.id))

    player.clearError()
    player.editItem(owned.copy(name = " edited ", content = LORE_SHEET_JSON))
    runCurrent()
    assertEquals("edited", repository.files.getValue(owned.id).name)
    assertEquals(
        LoreFile("edited", listOf(LoreSection("castle", "Castle", "Stone walls"))),
        JDRFileJsonCodec.deserializeLore(repository.files.getValue(owned.id).content),
    )

    player.removeItem(owned)
    runCurrent()
    assertFalse(GROUP_ID in repository.files.getValue(owned.id).sharedGroupsIds)
    assertTrue(owned.id in repository.files)
    assertTrue(GROUP_ID in repository.files.getValue(foreign.id).sharedGroupsIds)
  }

  // Game Masters and players can edit only the items they own.
  @Test
  fun gameMastersAndPlayersCanEditOnlyTheirOwnItems() = runTest {
    val folder = groupFolder("folder")
    val file = groupFile("file", parentId = folder.id)
    val gmFile = groupFile("gm-file", parentId = folder.id, ownerId = OWNER_ID)
    val repository = FakeWorkspaceRepository(listOf(folder, file, gmFile))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()
    gm.loadWorkspace(folder.id)
    runCurrent()
    gm.editItem(file.copy(name = "Updated"))
    runCurrent()
    assertEquals(WorkspaceError.NOT_OWNER, gm.uiState.value.errorMessage)
    assertEquals(file, repository.files.getValue(file.id))

    gm.clearError()
    gm.editItem(gmFile.copy(name = "GM updated"))
    runCurrent()
    assertEquals(null, gm.uiState.value.errorMessage)
    assertEquals("GM updated", repository.files.getValue(gmFile.id).name)

    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()
    player.loadWorkspace(folder.id)
    runCurrent()
    player.editItem(file.copy(name = "Not allowed"))
    runCurrent()
    assertEquals(WorkspaceError.NOT_OWNER, player.uiState.value.errorMessage)
    assertEquals(file, repository.files.getValue(file.id))
  }

  // Folder removal is delegated with the selected parent and group; repository tests cover subtree
  // effects.
  @Test
  fun removingFolderPassesItsPlacementToRepository() = runTest {
    val folder =
        groupFolder(
            "folder",
            groups = listOf(GROUP_ID, OTHER_GROUP_ID),
        )
    val child =
        groupFile(
            "child",
            parentId = folder.id,
            groups = listOf(GROUP_ID, OTHER_GROUP_ID),
        )
    val repository = FakeWorkspaceRepository(listOf(folder, child))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()

    gm.removeItem(folder)
    runCurrent()

    assertEquals(
        listOf(RemovalRequest(folder.id, GROUP_ID)),
        repository.removeRequests,
    )
    assertEquals(listOf(OTHER_GROUP_ID), repository.files.getValue(folder.id).sharedGroupsIds)
    assertEquals(
        listOf(GROUP_ID, OTHER_GROUP_ID),
        repository.files.getValue(child.id).sharedGroupsIds,
    )
    assertEquals(
        Placement(OTHER_GROUP_ID, false),
        repository.files.getValue(child.id).placements[OTHER_GROUP_ID],
    )
    assertTrue(folder.id in repository.files)
    assertTrue(child.id in repository.files)
  }

  // A failed repository update reports an error without changing the item or leaving the operation
  // busy.
  @Test
  fun operationErrorsDoNotMutateItemsAndOperationStateRecovers() = runTest {
    val folder = groupFolder("folder")
    // The GM owns the file, so the edit passes the ownership check and reaches the repository.
    val file = groupFile("file", parentId = folder.id, ownerId = OWNER_ID)
    val repository = FakeWorkspaceRepository(listOf(folder, file))
    repository.updateFailure = IllegalStateException("write failed")
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()
    gm.loadWorkspace(folder.id)
    runCurrent()

    gm.editItem(file.copy(name = "Changed"))
    runCurrent()

    assertEquals(file, repository.files.getValue(file.id))
    assertEquals(WorkspaceError.EDIT_FAILED, gm.uiState.value.errorMessage)
    assertFalse(gm.uiState.value.isOperationInProgress)
  }

  // Blank inputs are rejected up front, before any repository call.
  @Test
  fun blankInputsAreRejectedWithoutRepositoryCalls() = runTest {
    val file = groupFile("file", ownerId = OWNER_ID)
    val repository = FakeWorkspaceRepository(listOf(file))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()

    assertEquals(null, gm.createFolder("   "))
    assertEquals(WorkspaceError.FOLDER_NAME_REQUIRED, gm.uiState.value.errorMessage)
    assertEquals(null, gm.shareItem(" "))
    assertEquals(WorkspaceError.ITEM_ID_REQUIRED, gm.uiState.value.errorMessage)
    assertEquals(null, gm.editItem(file.copy(name = " ")))
    assertEquals(WorkspaceError.ITEM_NAME_REQUIRED, gm.uiState.value.errorMessage)
    assertEquals(listOf(file), repository.files.values.toList())
    assertThrows(IllegalArgumentException::class.java) {
      GroupWorkspaceViewModel(
          " ",
          FakeGroupRepository(null),
          repository,
          FakeAuthRepository(),
          FakeConnectivityRepository(),
          FakeImageRepository(),
      )
    }
  }

  // A signed-out user gets a signed-out state and later loads are ignored.
  @Test
  fun signedOutUserCannotLoadWorkspace() = runTest {
    val folder = groupFolder("folder")
    val viewModel =
        viewModel(
            FakeWorkspaceRepository(listOf(folder)),
            GroupWorkspaceRole.PLAYER,
            authRepository = FakeAuthRepository(user = null),
        )
    runCurrent()

    assertEquals(LoadState.SignedOut, viewModel.uiState.value.loadState)

    viewModel.loadWorkspace(folder.id)
    runCurrent()

    assertEquals("", viewModel.uiState.value.currentFolderId)
    assertEquals(LoadState.SignedOut, viewModel.uiState.value.loadState)
  }

  @Test
  fun signingOutClearsLoadedWorkspaceAndPermissions() = runTest {
    val authRepository = FakeAuthRepository()
    val viewModel =
        viewModel(
            FakeWorkspaceRepository(listOf(groupFile("notes"))),
            GroupWorkspaceRole.GAME_MASTER,
            authRepository = authRepository,
        )
    runCurrent()

    assertEquals(LoadState.Success, viewModel.uiState.value.loadState)
    assertEquals(listOf(groupFile("notes")), viewModel.uiState.value.items)
    assertTrue(viewModel.uiState.value.isGameMaster)

    authRepository.setUser(null)
    runCurrent()

    assertEquals(LoadState.SignedOut, viewModel.uiState.value.loadState)
    assertEquals(emptyList<JDRFile>(), viewModel.uiState.value.items)
    assertFalse(viewModel.uiState.value.isGameMaster)
  }

  // Root folders are placed under the group, and folders inherit a hidden parent's visibility.
  @Test
  fun createdFoldersUseRootOrInheritHiddenParent() = runTest {
    val hiddenParent = groupFolder("hidden-parent", hidden = true)
    val repository = FakeWorkspaceRepository(listOf(hiddenParent))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()

    gm.createFolder("Root folder")
    runCurrent()
    assertEquals(
        Placement(GROUP_ID, false),
        repository.files.getValue("new-folder-1").placements[GROUP_ID],
    )

    gm.loadWorkspace(hiddenParent.id)
    runCurrent()
    gm.createFolder("Nested folder")
    runCurrent()
    assertEquals(
        Placement(hiddenParent.id, true),
        repository.files.getValue("new-folder-2").placements[GROUP_ID],
    )
  }

  // A player can create a character at the group root and receives its ID.
  @Test
  fun playerCreatesCharacterInGroupRootAndReceivesItsId() = runTest {
    val repository = FakeWorkspaceRepository()
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    val createdIds = mutableListOf<String>()
    runCurrent()

    player.createSheet(DocumentType.CHARACTER, CHARACTER_NAME) { createdIds += it.id }
    runCurrent()

    val created = repository.files.getValue("new-folder-1")
    assertEquals(listOf("new-folder-1"), createdIds)
    assertEquals(CHARACTER_NAME, created.name)
    assertEquals(DocumentType.CHARACTER, created.type)
    assertEquals(OWNER_ID, created.ownerId)
    assertEquals(JDRFileJsonCodec.serializeCharacter(null), created.content)
    assertEquals(listOf(GROUP_ID), created.sharedGroupsIds)
    assertEquals(Placement(GROUP_ID, false), created.placements[GROUP_ID])
    assertEquals(listOf(created), player.uiState.value.items)
  }

  // A character created in a hidden folder is hidden too.
  @Test
  fun createdCharacterInheritsCurrentHiddenFolder() = runTest {
    val hiddenParent = groupFolder("hidden-parent", hidden = true)
    val repository = FakeWorkspaceRepository(listOf(hiddenParent))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()
    gm.loadWorkspace(hiddenParent.id)
    runCurrent()

    gm.createSheet(DocumentType.CHARACTER, CHARACTER_NAME) {}
    runCurrent()

    assertEquals(
        Placement(hiddenParent.id, true),
        repository.files.getValue("new-folder-1").placements[GROUP_ID],
    )
  }

  // A failed creation exposes the error, stores nothing and skips the callback.
  @Test
  fun failedCharacterCreationReportsErrorWithoutCallback() = runTest {
    val repository = FakeWorkspaceRepository().apply { createFailure = Exception("Create denied") }
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    val createdIds = mutableListOf<String>()
    runCurrent()

    gm.createSheet(DocumentType.CHARACTER, CHARACTER_NAME) { createdIds += it.id }
    runCurrent()

    assertEquals(emptyList<String>(), createdIds)
    assertEquals(WorkspaceError.CREATE_FILE_ERROR, gm.uiState.value.errorMessage)
    assertFalse(gm.uiState.value.isOperationInProgress)
    assertEquals(emptyMap<String, JDRFile>(), repository.files.toMap())
  }

  // ============ Image upload ============

  // A player's image at the group root is placed like their other items and listed.
  @Test
  fun playerUploadsImageToGroupRootWithExpectedFields() = runTest {
    val repository = FakeWorkspaceRepository()
    val images = FakeImageRepository(workspaceRepository = repository)
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER, images = images)
    runCurrent()

    player.uploadImage(picture, "Harbour map")
    runCurrent()

    val requested =
        JDRFile(
            id = "new-folder-1",
            name = "Harbour map",
            ownerId = OWNER_ID,
            sharedGroupsIds = listOf(GROUP_ID),
            placements = mapOf(GROUP_ID to Placement(GROUP_ID, false)),
            personalParentId = PERSONAL_ROOT_ID,
            type = DocumentType.IMAGE,
        )
    assertEquals(listOf(requested to picture), images.uploads)
    val stored = requested.copy(content = "images/$OWNER_ID/new-folder-1")
    assertEquals(listOf(stored), player.uiState.value.items)
    assertEquals(ImageUploadState(), player.uiState.value.imageUpload)
    assertFalse(player.uiState.value.isOperationInProgress)
    assertEquals(null, player.uiState.value.errorMessage)
  }

  // An image added in a hidden folder is hidden too.
  @Test
  fun uploadedImageInheritsCurrentHiddenFolder() = runTest {
    val hiddenParent = groupFolder("hidden-parent", hidden = true)
    val repository = FakeWorkspaceRepository(listOf(hiddenParent))
    val images = FakeImageRepository()
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER, images = images)
    runCurrent()
    gm.loadWorkspace(hiddenParent.id)
    runCurrent()

    gm.uploadImage(picture, "Secret map")
    runCurrent()

    assertEquals(
        Placement(hiddenParent.id, true),
        images.uploads.single().first.placements[GROUP_ID],
    )
  }

  // While an upload runs, its progress is shown, other actions are disabled and a second pick is
  // ignored.
  @Test
  fun uploadShowsProgressAndIgnoresASecondPickWhileUploading() = runTest {
    val gate = CompletableDeferred<Unit>()
    val images = FakeImageRepository(progressSteps = listOf(0.4f), gate = gate)
    val gm = viewModel(FakeWorkspaceRepository(), GroupWorkspaceRole.GAME_MASTER, images = images)
    runCurrent()

    gm.uploadImage(picture, "First")
    assertEquals(null, gm.uploadImage(picture, "Second"))
    runCurrent()

    assertEquals(0.4f, gm.uiState.value.imageUpload.progress)
    assertTrue(gm.uiState.value.isOperationInProgress)
    assertEquals(listOf("First"), images.uploads.map { it.first.name })

    gate.complete(Unit)
    runCurrent()
    assertFalse(gm.uiState.value.imageUpload.isUploading)
    assertFalse(gm.uiState.value.isOperationInProgress)
  }

  // An upload failure is kept as its error until the screen has shown it.
  @Test
  fun uploadFailureIsExposedUntilCleared() = runTest {
    val images = FakeImageRepository(failure = ImageError.TOO_LARGE)
    val gm = viewModel(FakeWorkspaceRepository(), GroupWorkspaceRole.GAME_MASTER, images = images)
    runCurrent()

    gm.uploadImage(picture, "Huge map")
    runCurrent()

    assertEquals(
        ImageUploadState(error = ImageError.TOO_LARGE),
        gm.uiState.value.imageUpload,
    )
    assertEquals(null, gm.uiState.value.errorMessage)
    gm.clearImageUploadError()
    assertEquals(ImageUploadState(), gm.uiState.value.imageUpload)
  }

  // Someone outside the group cannot upload, and the reason is shown like other operations.
  @Test
  fun nonMemberCannotUploadImage() = runTest {
    val group =
        CampaignGroup(
            id = GROUP_ID,
            gameMasterId = OTHER_USER_ID,
            participantIds = listOf(OTHER_USER_ID),
        )
    val images = FakeImageRepository()
    val outsider =
        viewModel(
            FakeWorkspaceRepository(),
            GroupWorkspaceRole.PLAYER,
            groupRepository = FakeGroupRepository(group),
            images = images,
        )
    runCurrent()

    outsider.uploadImage(picture, "Map")
    runCurrent()

    assertEquals(WorkspaceError.NOT_MEMBER, outsider.uiState.value.errorMessage)
    assertEquals(ImageUploadState(), outsider.uiState.value.imageUpload)
    assertEquals(emptyList<Pair<JDRFile, Uri>>(), images.uploads)
  }

  // A player cannot add an image inside a hidden folder they may not access.
  @Test
  fun playerCannotUploadInsideForeignHiddenFolder() = runTest {
    val hidden = groupFolder("foreign-hidden", hidden = true)
    val images = FakeImageRepository()
    val player =
        viewModel(
            FakeWorkspaceRepository(listOf(hidden)),
            GroupWorkspaceRole.PLAYER,
            images = images,
        )
    runCurrent()
    player.loadWorkspace(hidden.id)
    runCurrent()
    player.clearError()

    player.uploadImage(picture, "Map")
    runCurrent()

    assertEquals(WorkspaceError.FOLDER_FORBIDDEN, player.uiState.value.errorMessage)
    assertEquals(emptyList<Pair<JDRFile, Uri>>(), images.uploads)
  }

  // Leaving the screen clears the ViewModel, which cancels the running upload.
  @Test
  fun clearingTheViewModelCancelsTheUpload() = runTest {
    val images = FakeImageRepository(gate = CompletableDeferred())
    val store = ViewModelStore()
    val gm = viewModel(FakeWorkspaceRepository(), GroupWorkspaceRole.GAME_MASTER, images = images)
    store.put("workspace", gm)
    runCurrent()
    gm.uploadImage(picture, "Map")
    runCurrent()

    store.clear()
    runCurrent()

    assertTrue(images.uploadCancelled)
  }

  // Any member can create a lore sheet in the open folder; the callback receives the stored file.
  @Test
  fun playerCreatesLoreInCurrentFolderAndReceivesTheFile() = runTest {
    val folder = groupFolder("folder")
    val repository = FakeWorkspaceRepository(listOf(folder))
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    val created = mutableListOf<JDRFile>()
    runCurrent()
    player.loadWorkspace(folder.id)
    runCurrent()

    player.createSheet(DocumentType.TEXT, LORE_NAME) { created += it }
    runCurrent()

    val stored = repository.files.getValue("new-folder-1")
    assertEquals(listOf(stored), created)
    assertEquals(LORE_NAME, stored.name)
    assertEquals(DocumentType.TEXT, stored.type)
    assertEquals(OWNER_ID, stored.ownerId)
    assertEquals(LORE_TEMPLATE, stored.content)
    assertEquals(Placement(folder.id, false), stored.placements[GROUP_ID])
    assertEquals(listOf(stored), player.uiState.value.items)
  }

  // A second tap while a sheet is being created is ignored: one sheet, one editor opened.
  @Test
  fun secondSheetCreationWhileOneRunsIsIgnored() = runTest {
    val repository = FakeWorkspaceRepository().apply { createGate = CompletableDeferred() }
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    val created = mutableListOf<JDRFile>()
    runCurrent()

    gm.createSheet(DocumentType.TEXT, LORE_NAME) { created += it }
    assertEquals(null, gm.createSheet(DocumentType.CHARACTER, CHARACTER_NAME) { created += it })
    runCurrent()
    repository.createGate?.complete(Unit)
    runCurrent()

    assertEquals(listOf(DocumentType.TEXT), repository.files.values.map { it.type })
    assertEquals(listOf("new-folder-1"), created.map { it.id })
  }

  // A failed creation does not block the next one: the user can try again.
  @Test
  fun sheetCanBeCreatedAgainAfterAFailedCreation() = runTest {
    val repository = FakeWorkspaceRepository().apply { createFailure = Exception("Create denied") }
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    val created = mutableListOf<JDRFile>()
    runCurrent()
    gm.createSheet(DocumentType.TEXT, LORE_NAME) { created += it }
    runCurrent()

    repository.createFailure = null
    gm.clearError()
    gm.createSheet(DocumentType.TEXT, LORE_NAME) { created += it }
    runCurrent()

    assertEquals(listOf(DocumentType.TEXT), created.map { it.type })
    assertEquals(null, gm.uiState.value.errorMessage)
  }

  // Only sheets are created here: a folder has its own dialog and name.
  @Test
  fun createSheetRejectsTypesThatAreNotSheets() = runTest {
    val repository = FakeWorkspaceRepository()
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()

    assertThrows(IllegalArgumentException::class.java) {
      gm.createSheet(DocumentType.FOLDER, CHARACTER_NAME) {}
    }
    runCurrent()

    assertEquals(emptyMap<String, JDRFile>(), repository.files.toMap())
  }

  // Group roots and missing items cannot be shared to the workspace.
  @Test
  fun shareItemRejectsGroupRootsAndMissingItems() = runTest {
    val root = JDRFile(id = "root", ownerId = OWNER_ID, type = DocumentType.GROUP_ROOT)
    val repository = FakeWorkspaceRepository(listOf(root))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()

    gm.shareItem(root.id)
    runCurrent()
    assertEquals(WorkspaceError.CANNOT_SHARE_GROUP_ROOT, gm.uiState.value.errorMessage)
    gm.shareItem("missing")
    runCurrent()
    assertEquals(WorkspaceError.ITEM_MISSING, gm.uiState.value.errorMessage)
    assertTrue(repository.addRequests.isEmpty())
  }

  // A folder is shared into the current folder and asks the repository to include its content.
  @Test
  fun shareItemSharesAFolderWithItsContentInTheCurrentFolder() = runTest {
    val destination = groupFolder("destination")
    val folder = JDRFile(id = "personal-folder", ownerId = OWNER_ID, type = DocumentType.FOLDER)
    val child = JDRFile(id = "child", ownerId = OWNER_ID, personalParentId = folder.id)
    val repository = FakeWorkspaceRepository(listOf(destination, folder, child))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()
    gm.loadWorkspace(destination.id)
    runCurrent()

    gm.shareItem(folder.id)
    runCurrent()

    assertEquals(null, gm.uiState.value.errorMessage)
    assertEquals(
        listOf(
            AddRequest(
                folder.id,
                GROUP_ID,
                destination.id,
                isHidden = false,
                includeContent = true,
            )
        ),
        repository.addRequests,
    )
  }

  // A repository failure is shown and the item stays out of the group.
  @Test
  fun shareItemShowsTheRepositoryFailure() = runTest {
    val groupRoot =
        JDRFile(
            id = GROUP_ID,
            ownerId = OWNER_ID,
            type = DocumentType.GROUP_ROOT,
            sharedGroupsIds = listOf(GROUP_ID),
        )
    val folder = JDRFile(id = "personal-folder", ownerId = OWNER_ID, type = DocumentType.FOLDER)
    val repository = FakeWorkspaceRepository(listOf(groupRoot, folder))
    repository.addFailure = WorkspaceException(WorkspaceError.ADD_TOO_LARGE)
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()

    gm.shareItem(folder.id)
    runCurrent()

    assertEquals(
        WorkspaceError.ADD_TOO_LARGE,
        gm.uiState.value.errorMessage,
    )
    assertEquals(folder, repository.files.getValue(folder.id))
  }

  // Deleting the selected folder sends the user back to the group root.
  @Test
  fun deletedSelectedFolderReturnsToRootWithError() = runTest {
    val folder = groupFolder("folder")
    val rootFile = groupFile("root-file")
    val repository = FakeWorkspaceRepository(listOf(folder, rootFile))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()
    gm.loadWorkspace(folder.id)
    runCurrent()

    repository.deleteFile(folder.id)
    runCurrent()

    assertEquals("", gm.uiState.value.currentFolderId)
    assertEquals(listOf(rootFile), gm.uiState.value.items)
    assertEquals(LoadState.Success, gm.uiState.value.loadState)
  }

  // Opening a file as a folder, or a folder with a broken ancestor path, is refused.
  @Test
  fun invalidFolderPathsCannotBeOpened() = runTest {
    val file = groupFile("file")
    val blankParent = groupFolder("blank-parent", parentId = "")
    val cycleA = groupFolder("cycle-a", parentId = "cycle-b")
    val cycleB = groupFolder("cycle-b", parentId = "cycle-a")
    val underFile = groupFolder("under-file", parentId = file.id)
    val unplacedParent = groupFolder("unplaced").copy(placements = emptyMap())
    val underUnplaced = groupFolder("under-unplaced", parentId = unplacedParent.id)
    val repository =
        FakeWorkspaceRepository(
            listOf(file, blankParent, cycleA, cycleB, underFile, unplacedParent, underUnplaced)
        )
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()

    gm.loadWorkspace(file.id)
    runCurrent()
    assertEquals(
        LoadState.Error(WorkspaceError.NOT_FOLDER),
        gm.uiState.value.loadState,
    )

    for (folder in listOf(blankParent, cycleA, underFile, underUnplaced)) {
      player.loadWorkspace(folder.id)
      runCurrent()
      assertEquals(
          LoadState.Error(WorkspaceError.FOLDER_FORBIDDEN),
          player.uiState.value.loadState,
      )
    }
  }

  // Items outside the current folder or outside the group cannot be modified.
  @Test
  fun itemsOutsideCurrentWorkspaceCannotBeModified() = runTest {
    val folder = groupFolder("folder")
    val nested = groupFile("nested", parentId = folder.id)
    val unshared = JDRFile(id = "unshared", ownerId = OWNER_ID)
    val repository = FakeWorkspaceRepository(listOf(folder, nested, unshared))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()

    gm.removeItem(nested)
    runCurrent()
    assertEquals(
        WorkspaceError.WRONG_FOLDER,
        gm.uiState.value.errorMessage,
    )

    gm.editItem(unshared.copy(name = "renamed"))
    runCurrent()
    assertEquals(WorkspaceError.WRONG_GROUP, gm.uiState.value.errorMessage)
    assertTrue(repository.removeRequests.isEmpty())
    assertEquals(unshared, repository.files.getValue(unshared.id))
  }

  // A document shared with the group but without a place in it is not part of its workspace.
  @Test
  fun sharedItemWithoutAPlacementCannotBeModified() = runTest {
    val unplaced = JDRFile(id = "unplaced", ownerId = OWNER_ID, sharedGroupsIds = listOf(GROUP_ID))
    val repository = FakeWorkspaceRepository(listOf(unplaced))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()

    gm.editItem(unplaced.copy(name = "renamed"))
    runCurrent()

    assertEquals(WorkspaceError.WRONG_GROUP, gm.uiState.value.errorMessage)
    assertEquals(unplaced, repository.files.getValue(unplaced.id))
  }

  // The user signs out between the tap and the write: nothing is saved.
  @Test
  fun editingAfterSigningOutSavesNothing() = runTest {
    val file = groupFile("file", ownerId = OWNER_ID)
    val repository = FakeWorkspaceRepository(listOf(file))
    val auth = FakeAuthRepository()
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER, auth)
    runCurrent()

    gm.editItem(file.copy(name = "Changed"))
    auth.setUser(null)
    runCurrent()

    assertEquals(LoadState.SignedOut, gm.uiState.value.loadState)
    assertEquals(file, repository.files.getValue(file.id))
  }

  // A failure without a message falls back to a generic operation error.
  @Test
  fun operationFailureWithoutMessageUsesFallbackError() = runTest {
    // The GM owns the file, so the edit passes the ownership check and reaches the repository.
    val file = groupFile("file", ownerId = OWNER_ID)
    val repository = FakeWorkspaceRepository(listOf(file))
    repository.updateFailure = IllegalStateException()
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()

    gm.editItem(file.copy(name = "Changed"))
    runCurrent()

    assertEquals(WorkspaceError.EDIT_FAILED, gm.uiState.value.errorMessage)
    assertFalse(gm.uiState.value.isOperationInProgress)
  }

  private fun TestScope.createFolderAsPlayerIn(
      folderId: String,
      files: List<JDRFile>,
  ): JDRFile {
    val repository = FakeWorkspaceRepository(files)
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()
    player.loadWorkspace(folderId)
    runCurrent()

    player.createFolder("New folder")
    runCurrent()

    assertEquals(null, player.uiState.value.errorMessage)
    return repository.files.getValue("new-folder-1")
  }

  // Renaming a character from the workspace renames it in its sheet too, keeping the rest of it.
  @Test
  fun renamingCharacterUpdatesTheNameInItsSheet() = runTest {
    val character =
        groupFile(
            "character",
            ownerId = OWNER_ID,
            type = DocumentType.CHARACTER,
            name = "Aria",
            content = CHARACTER_SHEET_JSON,
        )
    val repository = FakeWorkspaceRepository(listOf(character))
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()

    player.editItem(character.copy(name = "  Brann  "))
    runCurrent()

    val stored = repository.files.getValue(character.id)
    assertEquals(null, player.uiState.value.errorMessage)
    assertEquals("Brann", stored.name)
    assertEquals(
        CharacterFile(
            "Brann",
            listOf(CharacterStat("strength", "Strength", 16.0)),
            listOf(CharacterAction("slash", "Slash", "Swing the sword")),
            CharacterHealthPoints(25, 40),
        ),
        JDRFileJsonCodec.deserializeCharacter(stored.content),
    )
  }

  // The new name is stored, so a workspace opened later shows it in both the file and the sheet.
  @Test
  fun renamedCharacterKeepsItsNameAfterReopeningTheWorkspace() = runTest {
    val character =
        groupFile(
            "character",
            ownerId = OWNER_ID,
            type = DocumentType.CHARACTER,
            name = "New character",
            content = JDRFileJsonCodec.serializeCharacter(null),
        )
    val repository = FakeWorkspaceRepository(listOf(character))
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()
    player.editItem(character.copy(name = "Brann"))
    runCurrent()

    val reopened = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()

    val reloaded = reopened.uiState.value.items.single()
    assertEquals("Brann", reloaded.name)
    assertEquals("Brann", JDRFileJsonCodec.deserializeCharacter(reloaded.content).name)
  }

  // A character whose sheet cannot be read is not renamed, so file and sheet never disagree.
  @Test
  fun renamingCharacterWithUnreadableSheetFailsWithoutWriting() = runTest {
    val character =
        groupFile(
            "character",
            ownerId = OWNER_ID,
            type = DocumentType.CHARACTER,
            name = "Aria",
            content = "not json",
        )
    val repository = FakeWorkspaceRepository(listOf(character))
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()

    player.editItem(character.copy(name = "Brann"))
    runCurrent()

    assertEquals(
        WorkspaceError.CHARACTER_SHEET_UNREADABLE,
        player.uiState.value.errorMessage,
    )
    assertEquals(character, repository.files.getValue(character.id))
  }

  // A folder is renamed alone: its content is left untouched.
  @Test
  fun renamingFolderKeepsItsContentAsIs() = runTest {
    val folder = groupFolder("folder", ownerId = OWNER_ID)
    val repository = FakeWorkspaceRepository(listOf(folder))
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()

    player.editItem(folder.copy(name = "Maps"))
    runCurrent()

    assertEquals(null, player.uiState.value.errorMessage)
    assertEquals(folder.copy(name = "Maps"), repository.files.getValue(folder.id))
  }

  // Renaming a lore from the workspace renames it in its content too, keeping its sections, so
  // the lore editor shows the new title and saving it again keeps it.
  @Test
  fun renamingLoreUpdatesTheTitleInItsContent() = runTest {
    val lore = groupFile("lore", ownerId = OWNER_ID, name = "Kingdom", content = LORE_SHEET_JSON)
    val repository = FakeWorkspaceRepository(listOf(lore))
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()

    player.editItem(lore.copy(name = "  Atlas  "))
    runCurrent()

    val stored = repository.files.getValue(lore.id)
    assertEquals(null, player.uiState.value.errorMessage)
    assertEquals("Atlas", stored.name)
    assertEquals(
        LoreFile("Atlas", listOf(LoreSection("castle", "Castle", "Stone walls"))),
        JDRFileJsonCodec.deserializeLore(stored.content),
    )
  }

  // A lore whose content cannot be read is not renamed, so its name and title never disagree.
  @Test
  fun renamingLoreWithUnreadableContentFailsWithoutWriting() = runTest {
    val lore = groupFile("lore", ownerId = OWNER_ID, name = "Kingdom", content = "Some notes")
    val repository = FakeWorkspaceRepository(listOf(lore))
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()

    player.editItem(lore.copy(name = "Atlas"))
    runCurrent()

    assertEquals(WorkspaceError.LORE_SHEET_UNREADABLE, player.uiState.value.errorMessage)
    assertEquals(lore, repository.files.getValue(lore.id))
    assertEquals(emptyList<Boolean>(), repository.updateWaits)
  }

  // The Group Workspace only works online: its saves wait for the server, so a refusal is shown.
  @Test
  fun createdItemWaitsForTheServer() = runTest {
    val repository = FakeWorkspaceRepository()
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()

    player.createFolder("Maps")
    runCurrent()

    assertEquals(listOf(true), repository.createWaits)
  }

  @Test
  fun editedItemWaitsForTheServer() = runTest {
    val folder = groupFolder("maps", ownerId = OWNER_ID).copy(name = "Maps")
    val repository = FakeWorkspaceRepository(listOf(folder))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()

    gm.editItem(folder.copy(name = "World maps"))
    runCurrent()

    assertEquals(listOf(true), repository.updateWaits)
  }

  // A renamed folder shows its new name in the folder that holds it straight away.
  @Test
  fun renamedFolderAppearsWithItsNewNameInItsParent() = runTest {
    val folder = groupFolder("maps", ownerId = OWNER_ID).copy(name = "Maps")
    val repository = FakeWorkspaceRepository(listOf(folder))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()

    gm.editItem(folder.copy(name = "  World maps  "))
    runCurrent()

    assertEquals(null, gm.uiState.value.errorMessage)
    assertEquals(listOf("World maps"), gm.uiState.value.items.map { it.name })
  }

  // Renaming a folder changes only its name: placement, visibility, content and children stay.
  @Test
  fun renamingFolderKeepsItsPlacementAndContentsUnchanged() = runTest {
    val folder = groupFolder("maps", ownerId = OWNER_ID, hidden = true).copy(name = "Maps")
    val child = groupFile("atlas", parentId = folder.id)
    val nested = groupFolder("regions", parentId = folder.id)
    val nestedChild = groupFile("north", parentId = nested.id)
    val repository = FakeWorkspaceRepository(listOf(folder, child, nested, nestedChild))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()

    gm.editItem(folder.copy(name = "World maps"))
    runCurrent()
    gm.openFolder(folder.id)
    runCurrent()

    assertEquals(folder.copy(name = "World maps"), repository.files.getValue(folder.id))
    assertEquals(child, repository.files.getValue(child.id))
    assertEquals(nested, repository.files.getValue(nested.id))
    assertEquals(nestedChild, repository.files.getValue(nestedChild.id))
    assertEquals(setOf(child.id, nested.id), gm.uiState.value.items.map { it.id }.toSet())
    assertEquals("World maps", gm.uiState.value.currentFolderName)
  }

  // The new name is stored, so a workspace opened later shows it on the card and in the header.
  @Test
  fun renamedFolderKeepsItsNameAfterReopeningTheWorkspace() = runTest {
    val folder = groupFolder("maps", ownerId = OWNER_ID).copy(name = "Maps")
    val repository = FakeWorkspaceRepository(listOf(folder))
    val player = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()
    player.editItem(folder.copy(name = "World maps"))
    runCurrent()

    val reopened = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()
    val cardName = reopened.uiState.value.items.single().name
    reopened.openFolder(folder.id)
    runCurrent()

    assertEquals("World maps", cardName)
    assertEquals("World maps", reopened.uiState.value.currentFolderName)
  }

  // The header of the open folder follows a rename made from another session.
  @Test
  fun openFolderHeaderFollowsARenameMadeElsewhere() = runTest {
    val folder = groupFolder("maps", ownerId = OWNER_ID).copy(name = "Maps")
    val repository = FakeWorkspaceRepository(listOf(folder))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()
    gm.openFolder(folder.id)
    runCurrent()
    assertEquals("Maps", gm.uiState.value.currentFolderName)

    repository.updateFile(FileEdit(folder.id, "World maps", ""))
    runCurrent()

    assertEquals("World maps", gm.uiState.value.currentFolderName)
    assertEquals(folder.id, gm.uiState.value.currentFolderId)
  }

  // Only a folder's owner may rename it, whatever their role.
  @Test
  fun onlyTheOwnerCanRenameAFolder() = runTest {
    val gmFolder = groupFolder("gm-folder", ownerId = OWNER_ID)
    val playerFolder = groupFolder("player-folder", ownerId = OTHER_USER_ID)
    val repository = FakeWorkspaceRepository(listOf(gmFolder, playerFolder))
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    val player =
        viewModel(
            repository,
            GroupWorkspaceRole.PLAYER,
            authRepository = FakeAuthRepository(AuthUser(OTHER_USER_ID, null, null)),
            groupRepository =
                FakeGroupRepository(
                    CampaignGroup(
                        id = GROUP_ID,
                        gameMasterId = OWNER_ID,
                        participantIds = listOf(OTHER_USER_ID),
                    )
                ),
        )
    runCurrent()

    gm.editItem(playerFolder.copy(name = "Taken"))
    runCurrent()
    player.editItem(gmFolder.copy(name = "Taken"))
    runCurrent()

    assertEquals(WorkspaceError.NOT_OWNER, gm.uiState.value.errorMessage)
    assertEquals(WorkspaceError.NOT_OWNER, player.uiState.value.errorMessage)
    assertEquals(gmFolder, repository.files.getValue(gmFolder.id))
    assertEquals(playerFolder, repository.files.getValue(playerFolder.id))
  }

  // Offline, every workspace operation fails at once with the offline error and writes nothing.
  @Test
  fun operationsFailWithNeedsConnectionWhileOffline() = runTest {
    val item = groupFile("item", ownerId = OWNER_ID)
    val personal = JDRFile(id = "personal", ownerId = OWNER_ID)
    val repository = FakeWorkspaceRepository(listOf(item, personal))
    val connectivity = FakeConnectivityRepository(isOnline = false)
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER, connectivity = connectivity)
    runCurrent()
    val errors = mutableListOf<WorkspaceError?>()
    val operations =
        listOf<() -> Unit>(
            { gm.createFolder("Maps") },
            { gm.createSheet(DocumentType.CHARACTER, CHARACTER_NAME) {} },
            { gm.shareItem(personal.id) },
            { gm.setItemHidden(item, isHidden = true) },
            { gm.removeItem(item) },
            { gm.editItem(item.copy(name = "Renamed")) },
        )

    operations.forEach { operation ->
      gm.clearError()
      operation()
      runCurrent()
      errors += gm.uiState.value.errorMessage
    }

    assertEquals(List(operations.size) { WorkspaceError.OFFLINE }, errors)
    assertEquals(emptyList<Boolean>(), repository.createWaits)
    assertEquals(emptyList<Pair<String, Boolean>>(), repository.hiddenRequests)
    assertEquals(0, repository.addRequests.size)
    assertEquals(0, repository.removeRequests.size)
    assertEquals(emptyList<Boolean>(), repository.updateWaits)
    assertFalse(gm.uiState.value.isOperationInProgress)
  }

  // A write waiting for the server stops with the offline error when the connection drops.
  @Test
  fun operationInFlightEndsWithNeedsConnectionWhenTheConnectionDrops() = runTest {
    val repository = FakeWorkspaceRepository().apply { createGate = CompletableDeferred() }
    val connectivity = FakeConnectivityRepository(isOnline = true)
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER, connectivity = connectivity)
    runCurrent()

    gm.createFolder("Maps")
    runCurrent()
    val whileWaiting = gm.uiState.value.isOperationInProgress
    connectivity.online.value = false
    runCurrent()

    assertTrue(whileWaiting)
    assertFalse(gm.uiState.value.isOperationInProgress)
    assertEquals(WorkspaceError.OFFLINE, gm.uiState.value.errorMessage)
  }

  // The loaded content stays visible offline, and actions work again once reconnected.
  @Test
  fun operationsWorkAgainAfterReconnecting() = runTest {
    val repository = FakeWorkspaceRepository()
    val connectivity = FakeConnectivityRepository(isOnline = false)
    val gm = viewModel(repository, GroupWorkspaceRole.GAME_MASTER, connectivity = connectivity)
    runCurrent()

    gm.createFolder("Offline")
    runCurrent()
    connectivity.online.value = true
    gm.clearError()
    gm.createFolder("Online")
    runCurrent()

    assertEquals(LoadState.Success, gm.uiState.value.loadState)
    assertEquals(listOf("Online"), repository.files.values.map { it.name })
    assertEquals(null, gm.uiState.value.errorMessage)
  }

  @Test
  fun isOnlineFollowsTheConnection() = runTest {
    val connectivity = FakeConnectivityRepository(isOnline = true)
    val gm =
        viewModel(FakeWorkspaceRepository(), GroupWorkspaceRole.PLAYER, connectivity = connectivity)
    backgroundScope.launch { gm.isOnline.collect {} }
    runCurrent()

    connectivity.online.value = false
    runCurrent()
    val offline = gm.isOnline.value
    connectivity.online.value = true
    runCurrent()

    assertEquals(listOf(false, true), listOf(offline, gm.isOnline.value))
  }

  // ============ Sort order ============

  private val sortCharacter = groupFile("character", type = DocumentType.CHARACTER, name = "Aria")
  private val sortLore = groupFile("lore", name = "Bestiary")
  private val sortFolder = groupFolder("folder").copy(name = "Cities")

  @Test
  fun itemsFollowTheTypeOrderByDefault() = runTest {
    val repository = FakeWorkspaceRepository(listOf(sortCharacter, sortLore, sortFolder))
    val viewModel = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)

    runCurrent()

    assertEquals(FileSortOrder.TYPE, viewModel.uiState.value.sortOrder)
    assertEquals(listOf(sortFolder, sortLore, sortCharacter), viewModel.uiState.value.items)
  }

  @Test
  fun selectingAnOrderSortsTheShownItems() = runTest {
    val repository = FakeWorkspaceRepository(listOf(sortLore, sortFolder, sortCharacter))
    val viewModel = viewModel(repository, GroupWorkspaceRole.PLAYER)
    runCurrent()

    viewModel.onSortOrderSelected(FileSortOrder.NAME_FOLDERS_FIRST)

    assertEquals(FileSortOrder.NAME_FOLDERS_FIRST, viewModel.uiState.value.sortOrder)
    assertEquals(listOf(sortFolder, sortCharacter, sortLore), viewModel.uiState.value.items)
  }

  @Test
  fun selectedOrderAppliesToTheFolderOpenedNext() = runTest {
    // By type the subfolder would come first; by name the lore "Atlas" does.
    val zones = groupFolder("zones", parentId = sortFolder.id).copy(name = "Zones")
    val atlas = groupFile("atlas", parentId = sortFolder.id, name = "Atlas")
    val repository = FakeWorkspaceRepository(listOf(sortFolder, zones, atlas))
    val viewModel = viewModel(repository, GroupWorkspaceRole.GAME_MASTER)
    runCurrent()

    viewModel.onSortOrderSelected(FileSortOrder.NAME)
    viewModel.openFolder(sortFolder.id)
    runCurrent()

    assertEquals(listOf(atlas, zones), viewModel.uiState.value.items)
  }

  private fun viewModel(
      repository: FakeWorkspaceRepository,
      role: GroupWorkspaceRole,
      authRepository: FakeAuthRepository = FakeAuthRepository(),
      groupRepository: FakeGroupRepository = FakeGroupRepository(groupForRole(role)),
      connectivity: FakeConnectivityRepository = FakeConnectivityRepository(),
      images: FakeImageRepository = FakeImageRepository(),
  ) =
      GroupWorkspaceViewModel(
          GROUP_ID,
          groupRepository,
          repository,
          authRepository,
          connectivity,
          images,
      )

  private fun groupForRole(role: GroupWorkspaceRole) =
      CampaignGroup(
          id = GROUP_ID,
          gameMasterId = if (role == GroupWorkspaceRole.GAME_MASTER) OWNER_ID else OTHER_USER_ID,
          participantIds = listOf(OWNER_ID),
      )

  private class FakeGroupRepository(group: CampaignGroup?) :
      GroupRepository by unusedGroupRepository {
    val group = MutableStateFlow(group)
    private val failures = MutableSharedFlow<Exception>(extraBufferCapacity = 1)

    override fun getGroupFlow(groupId: String): Flow<CampaignGroup?> {
      require(groupId == GROUP_ID)
      return merge(group.asStateFlow(), failures.map { throw it })
    }

    fun fail(error: Exception) {
      check(failures.tryEmit(error))
    }
  }

  private data class AddRequest(
      val itemId: String,
      val groupId: String,
      val folderId: String,
      val isHidden: Boolean,
      val includeContent: Boolean = false,
  )

  private data class RemovalRequest(
      val itemId: String,
      val groupId: String,
  )

  private class FakeWorkspaceRepository(
      initialFiles: List<JDRFile> = emptyList(),
      private val folderGates: Map<String, CompletableDeferred<Unit>> = emptyMap(),
      private val folderFailures: Map<String, Exception> = emptyMap(),
      var personalRootFailure: Exception? = null,
  ) : WorkspaceRepository {
    val files = initialFiles.associateByTo(linkedMapOf(), JDRFile::id)
    private val folderFlows = mutableMapOf<Pair<String, String>, MutableStateFlow<List<JDRFile>>>()
    private val fileFlows = mutableMapOf<String, MutableStateFlow<JDRFile?>>()
    private val personalFlows =
        mutableMapOf<Pair<String, String>, MutableStateFlow<List<JDRFile>>>()
    private var nextId = 0
    var createFailure: Exception? = null
    /** When set, createFile waits for it, like a write waiting for a server that never answers. */
    var createGate: CompletableDeferred<Unit>? = null
    var updateFailure: Exception? = null
    /** The `waitForServer` argument of each createFile / updateFile call, in order. */
    val createWaits = mutableListOf<Boolean>()
    val updateWaits = mutableListOf<Boolean>()
    var hiddenFailure: Exception? = null
    var addFailure: Exception? = null
    var groupRootLoads = 0
    var personalRootLoads = 0
    val addRequests = mutableListOf<AddRequest>()
    val removeRequests = mutableListOf<RemovalRequest>()
    val hiddenRequests = mutableListOf<Pair<String, Boolean>>()
    val folderRequests = mutableListOf<String>()
    /** The ids passed to [getFile], in order. */
    val fileReads = mutableListOf<String>()
    val folderStarts =
        folderGates.keys.associateWithTo(mutableMapOf()) { CompletableDeferred<Unit>() }
    val cancelledFolderRequests = mutableListOf<String>()

    override fun getNewUid(): String = "new-folder-${++nextId}"

    override suspend fun createFile(file: JDRFile, waitForServer: Boolean): Result<Unit> {
      createWaits += waitForServer
      createGate?.await()
      createFailure?.let {
        return Result.failure(it)
      }
      if (file.id in files)
          return Result.failure(IllegalStateException("A document with this ID already exists."))
      files[file.id] = file
      refresh()
      return Result.success(Unit)
    }

    override suspend fun updateFile(edit: FileEdit, waitForServer: Boolean): Result<Unit> {
      updateWaits += waitForServer
      updateFailure?.let {
        return Result.failure(it)
      }
      val existing =
          files[edit.id] ?: return Result.failure(IllegalStateException("Document not found"))
      files[edit.id] = existing.copy(name = edit.name, content = edit.content)
      refresh()
      return Result.success(Unit)
    }

    override suspend fun deleteFile(fileId: String): Result<List<JDRFile>> {
      val deleted = listOfNotNull(files.remove(fileId))
      refresh()
      return Result.success(deleted)
    }

    /** How many times the whole group was read with [fetchAllGroupFiles]. */
    var groupReads = 0
    /** When set, [fetchAllGroupFiles] throws it, like the group query failing. */
    var groupReadFailure: Exception? = null

    // Like WorkspaceRepositoryFirestore.fetchAllGroupFiles: one query on sharedGroupsIds.
    override suspend fun fetchAllGroupFiles(groupId: String): List<JDRFile> {
      groupReads++
      groupReadFailure?.let { throw it }
      return files.values.filter { groupId in it.sharedGroupsIds }
    }

    // Like WorkspaceRepositoryFirestore.getFile: a missing file is null, not a failure.
    override suspend fun getFile(fileId: String): Result<JDRFile?> {
      fileReads += fileId
      return Result.success(files[fileId])
    }

    override suspend fun removeItemFromGroup(
        itemId: String,
        groupId: String,
    ): Result<Unit> = runCatching {
      removeRequests += RemovalRequest(itemId, groupId)
      val item = requireNotNull(files[itemId])
      files[itemId] = item.withoutPlacement(groupId)
      refresh()
    }

    override suspend fun addItemToGroup(
        itemId: String,
        groupId: String,
        folderId: String,
        isHidden: Boolean,
        includeContent: Boolean,
    ): Result<Unit> = runCatching {
      addRequests += AddRequest(itemId, groupId, folderId, isHidden, includeContent)
      addFailure?.let { throw it }
      val item = requireNotNull(files[itemId])
      val folder = requireNotNull(files[folderId])
      check(folder.type == DocumentType.GROUP_ROOT || folder.type == DocumentType.FOLDER)
      check(groupId in folder.sharedGroupsIds)
      files[itemId] = item.withPlacement(groupId, Placement(folderId, isHidden))
      refresh()
    }

    override suspend fun hasPendingWrites(): Boolean = false

    override suspend fun setItemHidden(
        itemId: String,
        groupId: String,
        isHidden: Boolean,
    ): Result<Unit> = runCatching {
      // The repository's own rules (such as revealing a parent first) are tested in its own tests.
      hiddenRequests += itemId to isHidden
      hiddenFailure?.let { throw it }
      val item = requireNotNull(files[itemId])
      files[itemId] =
          item.copy(
              placements =
                  item.placements +
                      (groupId to item.placements.getValue(groupId).copy(isHidden = isHidden))
          )
      refresh()
    }

    override fun getFileFlow(fileId: String): Flow<JDRFile?> =
        fileFlows.getOrPut(fileId) { MutableStateFlow(files[fileId]) }.asStateFlow()

    override fun getPersonalFolderFiles(folderId: String, ownerId: String): Flow<List<JDRFile>> {
      if (folderId == PERSONAL_ROOT_ID) {
        personalRootLoads++
        personalRootFailure?.let { failure ->
          return flow { throw failure }
        }
      }
      return personalFlows
          .getOrPut(folderId to ownerId) {
            MutableStateFlow(
                files.values.filter {
                  it.ownerId == ownerId &&
                      it.personalParentId == folderId &&
                      it.type != DocumentType.GROUP_ROOT
                }
            )
          }
          .asStateFlow()
    }

    override fun getGroupFolderFiles(folderId: String, groupId: String): Flow<List<JDRFile>> {
      if (folderId == groupId) groupRootLoads++
      folderRequests += folderId
      val source =
          folderFlows
              .getOrPut(folderId to groupId) { MutableStateFlow(children(folderId, groupId)) }
              .asStateFlow()
      return source
          .onStart {
            folderStarts.getOrPut(folderId) { CompletableDeferred() }.complete(Unit)
            folderGates[folderId]?.await()
            folderFailures[folderId]?.let { throw it }
          }
          .onCompletion { cause ->
            if (cause is CancellationException) cancelledFolderRequests += folderId
          }
    }

    fun emitFolderItems(folderId: String, items: List<JDRFile>) {
      folderFlows
          .getOrPut(folderId to GROUP_ID) { MutableStateFlow(children(folderId, GROUP_ID)) }
          .value = items
    }

    fun replaceFile(file: JDRFile) {
      files[file.id] = file
      refresh()
    }

    private fun children(folderId: String, groupId: String): List<JDRFile> =
        files.values
            .filter {
              groupId in it.sharedGroupsIds && it.placements[groupId]?.folderId == folderId
            }
            .sortedBy { it.name.lowercase() }

    private fun refresh() {
      folderFlows.forEach { (key, flow) -> flow.value = children(key.first, key.second) }
      fileFlows.forEach { (id, flow) -> flow.value = files[id] }
      personalFlows.forEach { (key, flow) ->
        flow.value =
            files.values.filter {
              it.ownerId == key.second &&
                  it.personalParentId == key.first &&
                  it.type != DocumentType.GROUP_ROOT
            }
      }
    }
  }

  private class FakeAuthRepository(
      user: AuthUser? = AuthUser(OWNER_ID, "owner@example.com", "Owner"),
  ) : AuthRepository {
    private val mutableAuthState = MutableStateFlow(user)
    override val authState: StateFlow<AuthUser?> = mutableAuthState.asStateFlow()

    fun setUser(user: AuthUser?) {
      mutableAuthState.value = user
    }

    override suspend fun signUpWithEmail(
        email: String,
        password: String,
        username: String,
    ): AuthResult<AuthUser> = AuthResult.Success(requireNotNull(authState.value))

    override suspend fun signInWithEmail(email: String, password: String): AuthResult<AuthUser> =
        AuthResult.Success(requireNotNull(authState.value))

    override suspend fun signInWithGoogle(idToken: String): AuthResult<AuthUser> =
        AuthResult.Success(requireNotNull(authState.value))

    override suspend fun signOut(): AuthResult<Unit> = AuthResult.Success(Unit)
  }

  private companion object {
    val unusedGroupRepository =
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

    const val GROUP_ID = "group-7"
    const val GROUP_NAME = "The Sunken Crown"
    const val OTHER_GROUP_ID = "group-8"
    const val OWNER_ID = "authenticated-user-42"
    const val OTHER_USER_ID = "another-user"
    // Default sheet names the screen would read from strings.xml, unlike the English ones, so a
    // test fails if the ViewModel names the sheet itself.
    const val CHARACTER_NAME = "Nouveau personnage"
    const val LORE_NAME = "Nouveau lore"
    // The codec's empty lore: its key order depends on the JSON library, so it is not written out.
    val LORE_TEMPLATE = JDRFileJsonCodec.serializeLore(null)
    const val LORE_SHEET_JSON =
        """{"version":1,"type":"lore","title":"Kingdom","sections":[{"sectionID":"castle","title":"Castle","content":"Stone walls"}]}"""
    const val CHARACTER_SHEET_JSON =
        """{"version":1,"type":"character","character":{"name":"Aria","stats":[{"statID":"strength","name":"Strength","value":16}],"actions":[{"actionID":"slash","name":"Slash","description":"Swing the sword"}],"hp":{"current":25,"max":40}}}"""
  }
}

@OptIn(ExperimentalCoroutinesApi::class)
class GroupWorkspaceMainDispatcherRule : TestWatcher() {
  private val dispatcher = StandardTestDispatcher()

  override fun starting(description: Description) {
    Dispatchers.setMain(dispatcher)
  }

  override fun finished(description: Description) {
    Dispatchers.resetMain()
  }
}
