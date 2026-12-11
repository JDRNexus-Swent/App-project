// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.github.se.jdrnexus.ui.search

import android.os.Looper
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthResult
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.group.GroupRepository
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.FileEdit
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.Placement
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class DocumentSearchViewModelTest {
  private val debounceMillis = 250L
  private val personalFolder = JDRFile("folder", "Campaign", type = DocumentType.FOLDER)
  private val personalFile = JDRFile("personal-file", "Dragon Lore")
  private val nestedCharacter =
      JDRFile(
          "character",
          "Dragon Slayer",
          type = DocumentType.CHARACTER,
          personalParentId = personalFolder.id,
      )

  private fun idleMainLooperForSearch() {
    shadowOf(Looper.getMainLooper()).idleFor(debounceMillis, TimeUnit.MILLISECONDS)
    shadowOf(Looper.getMainLooper()).idle()
  }

  @Test
  fun searchesNamesRecursivelyAndClearsQueryAndResults() {
    val repository =
        FakeWorkspaceRepository(
            personalFiles = listOf(personalFolder, personalFile, nestedCharacter),
        )
    val viewModel =
        DocumentSearchViewModel(
            repository = repository,
            authRepository = FakeAuthRepository(),
        )

    viewModel.retry()
    assertEquals(0, repository.personalReads)
    viewModel.onQueryChanged(" ")
    assertEquals(DocumentSearchStatus.Blank, viewModel.uiState.value.status)
    assertEquals(0, repository.personalReads)

    viewModel.onQueryChanged("dRaGoN")
    assertEquals(DocumentSearchStatus.Loading, viewModel.uiState.value.status)
    idleMainLooperForSearch()

    assertEquals(
        listOf(personalFile, nestedCharacter),
        viewModel.uiState.value.results.map { it.file },
    )
    assertEquals(listOf("Campaign"), viewModel.uiState.value.results.last().folderPath)
    assertEquals(DocumentSearchStatus.Results, viewModel.uiState.value.status)

    viewModel.clearQuery()
    assertEquals("", viewModel.uiState.value.query)
    assertTrue(viewModel.uiState.value.results.isEmpty())
    assertEquals(DocumentSearchStatus.Blank, viewModel.uiState.value.status)
  }

  @Test
  fun personalSearchFindsFoldersLoreAndCharactersAtEveryDepth() {
    val rootFolder = JDRFile("root-folder", "Dragon Den", type = DocumentType.FOLDER)
    val nestedFolder =
        JDRFile(
            "nested-folder",
            "Dragon Eggs",
            type = DocumentType.FOLDER,
            personalParentId = rootFolder.id,
        )
    val lore = JDRFile("lore", "Dragon History", type = DocumentType.TEXT)
    val character =
        JDRFile(
            "hero",
            "Dragon Rider",
            type = DocumentType.CHARACTER,
            personalParentId = nestedFolder.id,
        )
    val viewModel =
        DocumentSearchViewModel(
            repository =
                FakeWorkspaceRepository(
                    // Children come before their folders: the read order must not matter.
                    personalFiles = listOf(character, nestedFolder, lore, rootFolder),
                ),
            authRepository = FakeAuthRepository(),
        )

    viewModel.onQueryChanged("dragon")
    idleMainLooperForSearch()

    assertEquals(
        listOf(rootFolder, nestedFolder, lore, character),
        viewModel.uiState.value.results.map { it.file },
    )
    assertEquals(
        listOf(emptyList(), listOf("Dragon Den"), emptyList(), listOf("Dragon Den", "Dragon Eggs")),
        viewModel.uiState.value.results.map { it.folderPath },
    )
    assertEquals(
        listOf(emptyList(), listOf(rootFolder), emptyList(), listOf(rootFolder, nestedFolder)),
        viewModel.uiState.value.results.map { it.folders },
    )
    assertEquals(DocumentSearchStatus.Results, viewModel.uiState.value.status)
  }

  @Test
  fun personalSearchSkipsFilesOutsideTheFolderTree() {
    val folder = JDRFile("folder", "Dragon Den", type = DocumentType.FOLDER)
    val inFolder = JDRFile("inside", "Dragon Egg", personalParentId = folder.id)
    val orphan = JDRFile("orphan", "Dragon Bone", personalParentId = "deleted-folder")
    val viewModel =
        DocumentSearchViewModel(
            repository = FakeWorkspaceRepository(personalFiles = listOf(folder, inFolder, orphan)),
            authRepository = FakeAuthRepository(),
        )

    viewModel.onQueryChanged("dragon")
    idleMainLooperForSearch()

    assertEquals(listOf(folder, inFolder), viewModel.uiState.value.results.map { it.file })
    assertEquals(listOf(folder), viewModel.uiState.value.results.last().folders)
  }

  @Test
  fun personalSearchReadsTheWholeSpaceOnce() {
    val folder = JDRFile("folder", "Folder", type = DocumentType.FOLDER)
    val subfolder =
        JDRFile("subfolder", "Subfolder", type = DocumentType.FOLDER, personalParentId = folder.id)
    val deepFile = JDRFile("deep", "Dragon deep", personalParentId = subfolder.id)
    val repository = FakeWorkspaceRepository(personalFiles = listOf(folder, subfolder, deepFile))
    val viewModel =
        DocumentSearchViewModel(repository = repository, authRepository = FakeAuthRepository())

    viewModel.onQueryChanged("dragon")
    idleMainLooperForSearch()

    assertEquals(listOf(deepFile), viewModel.uiState.value.results.map { it.file })
    assertEquals(1, repository.personalReads)
  }

  @Test
  fun personalSearchFindsImagesButNeverAGroupRoot() {
    // A group root is the workspace itself; an image opens in the image viewer.
    val groupRoot = JDRFile("group-root", "Dragon Campaign", type = DocumentType.GROUP_ROOT)
    val image = JDRFile("image", "Dragon portrait", type = DocumentType.IMAGE)
    val folder = JDRFile("folder", "Dragon Maps", type = DocumentType.FOLDER)
    val viewModel =
        DocumentSearchViewModel(
            repository = FakeWorkspaceRepository(personalFiles = listOf(groupRoot, image, folder)),
            authRepository = FakeAuthRepository(),
        )

    viewModel.onQueryChanged("dragon")
    idleMainLooperForSearch()

    assertEquals(listOf(folder, image), viewModel.uiState.value.results.map { it.file })
  }

  @Test
  fun groupSearchFindsAnImageWithItsFolderPath() {
    val groupId = "group"
    val folder = groupFile("Maps", groupId, "gm", groupId, DocumentType.FOLDER)
    val image = groupFile("Harbour map", groupId, "player", folder.id, DocumentType.IMAGE)
    val viewModel =
        DocumentSearchViewModel(
            scope = DocumentSearchScope.Group(groupId),
            repository = FakeWorkspaceRepository(groupFiles = listOf(folder, image)),
            authRepository = FakeAuthRepository(AuthUser("player", null, null)),
            groupRepository =
                FakeGroupRepository(
                    CampaignGroup(
                        id = groupId,
                        gameMasterId = "gm",
                        participantIds = listOf("player"),
                    )
                ),
        )

    viewModel.onQueryChanged("harbour")
    idleMainLooperForSearch()

    val result = viewModel.uiState.value.results.single()
    assertEquals(image, result.file)
    assertEquals(listOf("Maps"), result.folderPath)
  }

  @Test
  fun groupSearchFindsVisibleFoldersAndHidesUnownedHiddenFoldersFromPlayers() {
    val groupId = "group"
    val visibleFolder = groupFile("Map folder", groupId, "gm", groupId, DocumentType.FOLDER)
    val nestedFolder =
        groupFile("Map archive", groupId, "gm", visibleFolder.id, DocumentType.FOLDER)
    val hiddenFolder =
        groupFile("Map secrets", groupId, "gm", groupId, DocumentType.FOLDER, hidden = true)
    val viewModel =
        DocumentSearchViewModel(
            scope = DocumentSearchScope.Group(groupId),
            repository =
                FakeWorkspaceRepository(
                    groupFiles = listOf(visibleFolder, hiddenFolder, nestedFolder)
                ),
            authRepository = FakeAuthRepository(AuthUser("player", null, null)),
            groupRepository =
                FakeGroupRepository(
                    CampaignGroup(
                        id = groupId,
                        gameMasterId = "gm",
                        participantIds = listOf("player"),
                    )
                ),
        )

    viewModel.onQueryChanged("map")
    idleMainLooperForSearch()

    assertEquals(
        listOf(nestedFolder, visibleFolder),
        viewModel.uiState.value.results.map { it.file },
    )
    assertEquals(listOf("Map folder"), viewModel.uiState.value.results.first().folderPath)
    assertEquals(listOf(visibleFolder), viewModel.uiState.value.results.first().folders)
    assertEquals(emptyList<JDRFile>(), viewModel.uiState.value.results.last().folders)
  }

  @Test
  fun ranksExactPrefixWordPrefixAndSubstringMatchesBeforeAlphabeticalTies() {
    val matchingFiles =
        listOf(
            JDRFile("substring", "Folklore"),
            JDRFile("word-prefix-a", "Ancient Lore"),
            JDRFile("prefix-b", "Lore Book"),
            JDRFile("exact", "lore"),
            JDRFile("prefix-a", "Lore Atlas"),
            JDRFile("word-prefix-b", "Forgotten Lore"),
        )
    val viewModel =
        DocumentSearchViewModel(
            repository = FakeWorkspaceRepository(personalFiles = matchingFiles),
            authRepository = FakeAuthRepository(),
        )

    viewModel.onQueryChanged("lore")
    idleMainLooperForSearch()

    assertEquals(
        listOf("exact", "prefix-a", "prefix-b", "word-prefix-a", "word-prefix-b", "substring"),
        viewModel.uiState.value.results.map { it.file.id },
    )
  }

  @Test
  fun retryRepeatsTheCurrentSearchAndBlankQueryDoesNotSearch() {
    val repository = FakeWorkspaceRepository(personalFiles = listOf(personalFile))
    val viewModel =
        DocumentSearchViewModel(repository = repository, authRepository = FakeAuthRepository())

    viewModel.onQueryChanged("Dragon")
    idleMainLooperForSearch()
    assertEquals(1, repository.personalReads)

    viewModel.retry()
    idleMainLooperForSearch()
    assertEquals(2, repository.personalReads)
    assertEquals(DocumentSearchStatus.Results, viewModel.uiState.value.status)
  }

  @Test
  fun reportsNotSignedInAndMissingGroupRepositoryErrors() {
    val signedOutViewModel =
        DocumentSearchViewModel(
            repository = FakeWorkspaceRepository(),
            authRepository = FakeAuthRepository(null),
        )
    signedOutViewModel.onQueryChanged("Dragon")
    idleMainLooperForSearch()
    assertEquals(
        DocumentSearchStatus.Error(SearchError.NOT_SIGNED_IN),
        signedOutViewModel.uiState.value.status,
    )

    val missingGroupRepositoryViewModel =
        DocumentSearchViewModel(
            scope = DocumentSearchScope.Group("group"),
            repository = FakeWorkspaceRepository(),
            authRepository = FakeAuthRepository(),
        )
    missingGroupRepositoryViewModel.onQueryChanged("Dragon")
    idleMainLooperForSearch()
    assertEquals(
        DocumentSearchStatus.Error(SearchError.SEARCH_FAILED),
        missingGroupRepositoryViewModel.uiState.value.status,
    )
  }

  @Test
  fun rejectsBlankGroupId() {
    val error =
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
          DocumentSearchViewModel(
              scope = DocumentSearchScope.Group(" "),
              repository = FakeWorkspaceRepository(),
              authRepository = FakeAuthRepository(),
          )
        }

    assertEquals("Group ID cannot be empty.", error.message)
  }

  @Test
  fun clearingQueryCancelsThePendingSearch() {
    val repository = FakeWorkspaceRepository(personalFiles = listOf(personalFile))
    val viewModel =
        DocumentSearchViewModel(repository = repository, authRepository = FakeAuthRepository())

    viewModel.onQueryChanged("Dragon")
    viewModel.clearQuery()
    idleMainLooperForSearch()

    assertEquals(0, repository.personalReads)
    assertEquals(DocumentSearchStatus.Blank, viewModel.uiState.value.status)
  }

  @Test
  fun reportsNoResultsAndSearchFailure() {
    val viewModel =
        DocumentSearchViewModel(
            repository = FakeWorkspaceRepository(personalFiles = listOf(personalFile)),
            authRepository = FakeAuthRepository(),
        )

    viewModel.onQueryChanged("missing")
    idleMainLooperForSearch()
    assertEquals(DocumentSearchStatus.NoResults, viewModel.uiState.value.status)

    val failingViewModel =
        DocumentSearchViewModel(
            repository =
                FakeWorkspaceRepository(personalFailure = IllegalStateException("offline")),
            authRepository = FakeAuthRepository(),
        )
    failingViewModel.onQueryChanged("Dragon")
    idleMainLooperForSearch()

    assertEquals(
        DocumentSearchStatus.Error(SearchError.SEARCH_FAILED),
        failingViewModel.uiState.value.status,
    )
  }

  @Test
  fun groupSearchExcludesHiddenDocumentsButRetainsPlayersOwnDocuments() {
    val groupId = "group"
    val hiddenFolder =
        groupFile("hidden-folder", groupId, "gm", groupId, DocumentType.FOLDER, hidden = true)
    val ownHiddenFile =
        groupFile("own-hidden", groupId, "player", hiddenFolder.id, DocumentType.TEXT)
    val otherHiddenFile =
        groupFile("other-hidden", groupId, "gm", groupId, DocumentType.TEXT, hidden = true)
    val visibleFile = groupFile("visible", groupId, "gm", groupId, DocumentType.TEXT)
    val repository =
        FakeWorkspaceRepository(
            groupFiles = listOf(hiddenFolder, otherHiddenFile, visibleFile, ownHiddenFile)
        )
    val viewModel =
        DocumentSearchViewModel(
            scope = DocumentSearchScope.Group(groupId),
            repository = repository,
            authRepository = FakeAuthRepository(AuthUser("player", null, null)),
            groupRepository =
                FakeGroupRepository(
                    CampaignGroup(
                        id = groupId,
                        gameMasterId = "gm",
                        participantIds = listOf("player"),
                    )
                ),
        )

    viewModel.onQueryChanged("hidden")
    idleMainLooperForSearch()

    // The hidden folder stays visible to the player because it holds their own file.
    assertEquals(
        listOf(hiddenFolder, ownHiddenFile),
        viewModel.uiState.value.results.map { it.file },
    )
    assertEquals(listOf("hidden-folder"), viewModel.uiState.value.results.last().folderPath)
  }

  @Test
  fun groupSearchDeniesNonMembers() {
    val viewModel =
        DocumentSearchViewModel(
            scope = DocumentSearchScope.Group("group"),
            repository = FakeWorkspaceRepository(),
            authRepository = FakeAuthRepository(),
            groupRepository = FakeGroupRepository(CampaignGroup(id = "group")),
        )

    viewModel.onQueryChanged("file")
    idleMainLooperForSearch()

    assertEquals(
        DocumentSearchStatus.Error(SearchError.GROUP_ACCESS_DENIED),
        viewModel.uiState.value.status,
    )
  }

  @Test
  fun gameMasterSearchIncludesHiddenDocumentsAndSkipsInvalidPlacements() {
    val groupId = "group"
    val visible = groupFile("Needle visible", groupId, "player", groupId, DocumentType.TEXT)
    val hidden =
        groupFile("Needle hidden", groupId, "player", groupId, DocumentType.TEXT, hidden = true)
    val unshared =
        groupFile("Needle unshared", groupId, "player", groupId, DocumentType.TEXT)
            .copy(sharedGroupsIds = emptyList())
    val missingPlacement =
        groupFile("Needle no placement", groupId, "player", groupId, DocumentType.TEXT)
            .copy(placements = emptyMap())
    val mismatchedPlacement =
        groupFile("Needle mismatch", groupId, "player", "other-folder", DocumentType.TEXT)
    val viewModel =
        DocumentSearchViewModel(
            scope = DocumentSearchScope.Group(groupId),
            repository =
                FakeWorkspaceRepository(
                    groupFiles =
                        listOf(visible, hidden, unshared, missingPlacement, mismatchedPlacement)
                ),
            authRepository = FakeAuthRepository(AuthUser("gm", null, null)),
            groupRepository = FakeGroupRepository(CampaignGroup(id = groupId, gameMasterId = "gm")),
        )

    viewModel.onQueryChanged("Needle")
    idleMainLooperForSearch()

    assertEquals(listOf(hidden, visible), viewModel.uiState.value.results.map { it.file })
  }

  @Test
  fun gameMasterSearchFindsHiddenFoldersAndTheirContent() {
    val groupId = "group"
    val hiddenFolder =
        groupFile("Needle folder", groupId, "player", groupId, DocumentType.FOLDER, hidden = true)
    val inside = groupFile("Needle inside", groupId, "player", hiddenFolder.id, DocumentType.TEXT)
    val viewModel =
        DocumentSearchViewModel(
            scope = DocumentSearchScope.Group(groupId),
            repository = FakeWorkspaceRepository(groupFiles = listOf(hiddenFolder, inside)),
            authRepository = FakeAuthRepository(AuthUser("gm", null, null)),
            groupRepository = FakeGroupRepository(CampaignGroup(id = groupId, gameMasterId = "gm")),
        )

    viewModel.onQueryChanged("Needle")
    idleMainLooperForSearch()

    val results = viewModel.uiState.value.results
    assertEquals(listOf(hiddenFolder, inside), results.map { it.file })
    assertEquals(listOf(hiddenFolder), results.single { it.file == inside }.folders)
  }

  @Test
  fun playerSearchRecursesThroughVisibleFoldersAndHidesUnownedHiddenSubtrees() {
    val groupId = "group"
    val firstFolder = groupFile("First folder", groupId, "gm", groupId, DocumentType.FOLDER)
    val nestedFolder =
        groupFile("Nested folder", groupId, "gm", firstFolder.id, DocumentType.FOLDER)
    val ownDocument = groupFile("Needle own", groupId, "player", nestedFolder.id, DocumentType.TEXT)
    val visibleDocument =
        groupFile("Needle visible", groupId, "gm", nestedFolder.id, DocumentType.TEXT)
    val hiddenFolder =
        groupFile("Hidden folder", groupId, "gm", groupId, DocumentType.FOLDER, hidden = true)
    val hiddenDocument =
        groupFile("Needle hidden", groupId, "gm", hiddenFolder.id, DocumentType.TEXT)
    val repository =
        FakeWorkspaceRepository(
            groupFiles =
                listOf(
                    firstFolder,
                    hiddenFolder,
                    nestedFolder,
                    ownDocument,
                    visibleDocument,
                    hiddenDocument,
                )
        )
    val viewModel =
        DocumentSearchViewModel(
            scope = DocumentSearchScope.Group(groupId),
            repository = repository,
            authRepository = FakeAuthRepository(AuthUser("player", null, null)),
            groupRepository =
                FakeGroupRepository(
                    CampaignGroup(
                        id = groupId,
                        gameMasterId = "gm",
                        participantIds = listOf("player"),
                    )
                ),
        )

    viewModel.onQueryChanged("Needle")
    idleMainLooperForSearch()

    assertEquals(
        listOf(ownDocument, visibleDocument),
        viewModel.uiState.value.results.map { it.file },
    )
  }

  @Test
  fun groupSearchReadsTheWholeGroupOnce() {
    val groupId = "group"
    val folder = groupFile("Folder", groupId, "gm", groupId, DocumentType.FOLDER)
    val subfolder = groupFile("Subfolder", groupId, "gm", folder.id, DocumentType.FOLDER)
    val deepFile = groupFile("Needle deep", groupId, "gm", subfolder.id, DocumentType.TEXT)
    val repository = FakeWorkspaceRepository(groupFiles = listOf(folder, subfolder, deepFile))
    val viewModel =
        DocumentSearchViewModel(
            scope = DocumentSearchScope.Group(groupId),
            repository = repository,
            authRepository = FakeAuthRepository(AuthUser("gm", null, null)),
            groupRepository = FakeGroupRepository(CampaignGroup(id = groupId, gameMasterId = "gm")),
        )

    viewModel.onQueryChanged("Needle")
    idleMainLooperForSearch()

    assertEquals(listOf(deepFile), viewModel.uiState.value.results.map { it.file })
    assertEquals(1, repository.groupReads)
  }

  private fun groupFile(
      id: String,
      groupId: String,
      ownerId: String,
      parentId: String,
      type: DocumentType,
      hidden: Boolean = false,
  ) =
      JDRFile(
          id = id,
          name = id,
          ownerId = ownerId,
          type = type,
          sharedGroupsIds = listOf(groupId),
          placements = mapOf(groupId to Placement(parentId, hidden)),
      )

  private class FakeWorkspaceRepository(
      private val personalFiles: List<JDRFile> = emptyList(),
      private val groupFiles: List<JDRFile> = emptyList(),
      private val personalFailure: Exception? = null,
  ) : WorkspaceRepository {
    var personalReads = 0
      private set

    var groupReads = 0
      private set

    override fun getNewUid(): String = "new-id"

    override suspend fun createFile(file: JDRFile, waitForServer: Boolean): Result<Unit> =
        Result.success(Unit)

    override suspend fun updateFile(edit: FileEdit, waitForServer: Boolean): Result<Unit> =
        Result.success(Unit)

    override suspend fun deleteFile(fileId: String): Result<List<JDRFile>> =
        Result.success(emptyList())

    override suspend fun getFile(fileId: String): Result<JDRFile?> = Result.success(null)

    override suspend fun removeItemFromGroup(
        itemId: String,
        groupId: String,
    ): Result<Unit> = Result.success(Unit)

    override suspend fun addItemToGroup(
        itemId: String,
        groupId: String,
        folderId: String,
        isHidden: Boolean,
        includeContent: Boolean,
    ): Result<Unit> = Result.success(Unit)

    override suspend fun hasPendingWrites(): Boolean = false

    override suspend fun setItemHidden(
        itemId: String,
        groupId: String,
        isHidden: Boolean,
    ): Result<Unit> = Result.success(Unit)

    override fun getFileFlow(fileId: String): Flow<JDRFile?> = flowOf(null)

    // The search reads a whole workspace at once: reading folder by folder fails.
    override fun getPersonalFolderFiles(folderId: String, ownerId: String): Flow<List<JDRFile>> =
        flow {
          error("The search must read the whole Personal Space at once.")
        }

    override fun getGroupFolderFiles(folderId: String, groupId: String): Flow<List<JDRFile>> =
        flow {
          error("The search must read the whole group at once.")
        }

    override suspend fun fetchAllPersonalFiles(ownerId: String): List<JDRFile> {
      personalReads++
      personalFailure?.let { throw it }
      return personalFiles
    }

    override suspend fun fetchAllGroupFiles(groupId: String): List<JDRFile> {
      groupReads++
      return groupFiles
    }
  }

  private class FakeGroupRepository(private val group: CampaignGroup?) : GroupRepository {
    override fun getNewGroupId(): String = "new-group-id"

    override suspend fun createGroup(group: CampaignGroup): Result<Unit> = Result.success(Unit)

    override suspend fun updateGroup(group: CampaignGroup): Result<Unit> = Result.success(Unit)

    override suspend fun deleteGroup(groupId: String): Result<Unit> = Result.success(Unit)

    override suspend fun getGroup(groupId: String): Result<CampaignGroup> =
        group?.let { Result.success(it) } ?: Result.failure(IllegalStateException())

    override suspend fun addUserToGroup(groupId: String, userId: String): Result<Unit> =
        Result.success(Unit)

    override suspend fun removeUserFromGroup(groupId: String, userId: String): Result<Unit> =
        Result.success(Unit)

    override suspend fun createInvitation(groupId: String, gameMasterId: String): Result<String> =
        Result.success("Not used")

    override suspend fun regenerateInvitation(
        groupId: String,
        gameMasterId: String,
    ): Result<String> = Result.success("Not used")

    override suspend fun joinGroupFromMap(groupId: String, userId: String): Result<Unit> =
        error("Not used")

    override suspend fun joinGroupWithCode(code: String, userId: String): Result<CampaignGroup> =
        Result.failure(IllegalStateException("Not used"))

    override fun getGroupFlow(groupId: String): Flow<CampaignGroup?> = flowOf(group)

    override fun getUserGroups(userId: String): Flow<List<CampaignGroup>> =
        flowOf(listOfNotNull(group))
  }

  private class FakeAuthRepository(user: AuthUser? = AuthUser("player", null, null)) :
      AuthRepository {
    override val authState = MutableStateFlow(user)

    override suspend fun signUpWithEmail(
        email: String,
        password: String,
        username: String,
    ): AuthResult<AuthUser> = error("Not used")

    override suspend fun signInWithEmail(
        email: String,
        password: String,
    ): AuthResult<AuthUser> = error("Not used")

    override suspend fun signInWithGoogle(idToken: String): AuthResult<AuthUser> = error("Not used")

    override suspend fun signOut(): AuthResult<Unit> = error("Not used")
  }
}
