// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.personalSpace

import android.net.Uri
import android.os.Looper
import androidx.lifecycle.ViewModelStore
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthResult
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.image.ImageError
import com.github.se.jdrnexus.model.image.ImageRepository
import com.github.se.jdrnexus.model.sheet.codec.JDRFileJsonCodec
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.FileEdit
import com.github.se.jdrnexus.model.workspace.FileSortOrder
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.PERSONAL_ROOT_ID
import com.github.se.jdrnexus.model.workspace.WorkspaceError
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import com.github.se.jdrnexus.ui.components.LoadState
import com.github.se.jdrnexus.ui.image.ImageUploadState
import com.github.se.jdrnexus.utils.FakeConnectivityRepository
import com.github.se.jdrnexus.utils.FakeImageRepository
import com.github.se.jdrnexus.utils.FakeUserGroupsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class PersonalSpaceViewModelTest {
  // ============ Shared test data ============
  private val ownerId = "authenticated-user-42"
  // Default sheet names the screen would read from strings.xml, unlike the English ones, so a test
  // fails if the ViewModel names the sheet itself.
  private val characterName = "Nouveau personnage"
  private val loreName = "Nouveau lore"
  private val rootFolder = JDRFile("folder-1", "Folder", type = DocumentType.FOLDER)
  private val rootFile = JDRFile("file-1", "File")
  private val characterFile = JDRFile("character-1", "Character", type = DocumentType.CHARACTER)
  private val nestedFolder = JDRFile("folder-2", "Nested folder", type = DocumentType.FOLDER)
  private val nestedFile = JDRFile("file-2", "Nested file")

  // ============ Test coroutine utility ============

  /** A view model on [repository], [auth] and [images], always online, without groups. */
  private fun personalSpaceViewModel(
      repository: WorkspaceRepository,
      auth: AuthRepository,
      images: ImageRepository = FakeImageRepository(),
  ) =
      PersonalSpaceViewModel(
          repository,
          auth,
          FakeConnectivityRepository(),
          FakeUserGroupsRepository(),
          images,
      )

  /** Runs queued main-looper work so ViewModel coroutine updates are observable in assertions. */
  private fun idleMainLooper() {
    shadowOf(Looper.getMainLooper()).idle()
  }

  // ============ Rename test data ============
  private val ownedFolder =
      JDRFile("maps", "Maps", ownerId = "authenticated-user-42", type = DocumentType.FOLDER)
  private val ownedChild =
      JDRFile("atlas", "Atlas", ownerId = "authenticated-user-42", personalParentId = "maps")
  private val ownedSubfolder =
      JDRFile(
          "regions",
          "Regions",
          ownerId = "authenticated-user-42",
          personalParentId = "maps",
          type = DocumentType.FOLDER,
      )

  private val ownedImage =
      JDRFile(
          "dungeon",
          "Dungeon map",
          ownerId = "authenticated-user-42",
          sharedGroupsIds = listOf("crown"),
          type = DocumentType.IMAGE,
          content = "images/authenticated-user-42/dungeon",
      )

  /** A view model at the root of [repository], after the user chose to rename [item]. */
  private fun renamingViewModel(
      repository: FakePersonalSpaceRepository,
      item: JDRFile = ownedFolder,
  ): PersonalSpaceViewModel {
    val viewModel = personalSpaceViewModel(repository, FakeAuthRepository())
    idleMainLooper()
    viewModel.onRenameSelected(item)
    return viewModel
  }

  // ============ Workspace repository fake ============

  private class FakePersonalSpaceRepository(
      private val rootItems: List<JDRFile> = emptyList(),
      private val itemsByFolder: Map<String, List<JDRFile>> = emptyMap(),
      private val failure: Exception? = null,
      private val createFailure: Exception? = null,
      private val fetchGate: CompletableDeferred<Unit>? = null,
      private val folderFetchGate: CompletableDeferred<Unit>? = null,
      private val createGate: CompletableDeferred<Unit>? = null,
      private val updateFailure: Exception? = null,
      private val updateGate: CompletableDeferred<Unit>? = null,
  ) : WorkspaceRepository {
    val requestedRootOwners = mutableListOf<String>()
    val updates = mutableListOf<FileEdit>()
    val folderFetchRequests = mutableListOf<String>()
    val createdFiles = mutableListOf<JDRFile>()
    val rootItemsFlow = MutableStateFlow(rootItems)
    var createCancelled = false
      private set

    /** Delays collection when configured; then keeps emitting repository updates. */
    private fun <T> gatedFlow(
        flow: Flow<T>,
        gate: CompletableDeferred<Unit>? = fetchGate,
    ): Flow<T> = flow.onStart {
      gate?.await()
      failure?.let { throw it }
    }

    // ============ WorkspaceRepository overrides ============
    /** Records the requested folder ID and emits only that folder's configured contents. */
    override fun getPersonalFolderFiles(folderId: String, ownerId: String): Flow<List<JDRFile>> {
      if (folderId == PERSONAL_ROOT_ID) {
        requestedRootOwners.add(ownerId)
        return gatedFlow(rootItemsFlow)
      }
      folderFetchRequests.add(folderId)
      return gatedFlow(MutableStateFlow(itemsByFolder[folderId].orEmpty()), folderFetchGate)
    }

    override fun getNewUid(): String = "created-folder-id"

    /** Group-root data is outside these tests, so the fake emits an empty list. */
    override fun getGroupFolderFiles(folderId: String, groupId: String): Flow<List<JDRFile>> =
        flowOf(emptyList())

    /** File-detail lookups are not exercised by Personal Space list behavior. */
    override fun getFileFlow(fileId: String): Flow<JDRFile?> = flowOf(null)

    /** Captures the exact file submitted and can simulate a create failure. */
    override suspend fun createFile(file: JDRFile, waitForServer: Boolean): Result<Unit> {
      createdFiles.add(file)
      try {
        createGate?.await()
      } catch (e: CancellationException) {
        createCancelled = true
        throw e
      }
      return createFailure?.let { Result.failure(it) } ?: Result.success(Unit)
    }

    // ============ Unused repository overrides ============

    override suspend fun addItemToGroup(
        itemId: String,
        groupId: String,
        folderId: String,
        isHidden: Boolean,
        includeContent: Boolean,
    ): Result<Unit> = error("Not used")

    override suspend fun hasPendingWrites(): Boolean = false

    override suspend fun setItemHidden(
        itemId: String,
        groupId: String,
        isHidden: Boolean,
    ): Result<Unit> = error("Not used")

    /** Records the edit and applies it to the root items, so the root flow shows it. */
    override suspend fun updateFile(edit: FileEdit, waitForServer: Boolean): Result<Unit> {
      updates.add(edit)
      updateGate?.await()
      updateFailure?.let {
        return Result.failure(it)
      }
      rootItemsFlow.value =
          rootItemsFlow.value.map {
            if (it.id == edit.id) it.copy(name = edit.name, content = edit.content) else it
          }
      return Result.success(Unit)
    }

    /** Finds the file among the root items, then the configured folder contents. */
    override suspend fun getFile(fileId: String): Result<JDRFile?> =
        Result.success(
            (rootItemsFlow.value + itemsByFolder.values.flatten()).firstOrNull { it.id == fileId }
        )

    /** This operation is unrelated to the tested list, creation and rename interactions. */
    override suspend fun deleteFile(fileId: String): Result<List<JDRFile>> =
        Result.success(emptyList())

    override suspend fun removeItemFromGroup(
        itemId: String,
        groupId: String,
    ): Result<Unit> {
      TODO("Not yet implemented")
    }
  }

  private class FakeAuthRepository(
      private val authStateFlow: Flow<AuthUser?>? = null,
      initialUser: AuthUser? = AuthUser("authenticated-user-42", "player@example.com", "Player"),
  ) : AuthRepository {
    private val user = AuthUser("authenticated-user-42", "player@example.com", "Player")
    val currentUser = MutableStateFlow(initialUser)
    override val authState: Flow<AuthUser?> = authStateFlow ?: currentUser

    override suspend fun signUpWithEmail(
        email: String,
        password: String,
        username: String,
    ): AuthResult<AuthUser> = AuthResult.Success(user)

    override suspend fun signInWithEmail(email: String, password: String): AuthResult<AuthUser> =
        AuthResult.Success(user)

    override suspend fun signInWithGoogle(idToken: String): AuthResult<AuthUser> =
        AuthResult.Success(user)

    override suspend fun signOut(): AuthResult<Unit> = AuthResult.Success(Unit)
  }

  // ============ ViewModel behavior tests ============

  /** Verifies the initial Loading state and the exact root results after collection completes. */
  @Test
  fun initializesWithRootItems() {
    val fetchGate = CompletableDeferred<Unit>()
    val repository =
        FakePersonalSpaceRepository(
            rootItems = listOf(rootFolder, rootFile),
            fetchGate = fetchGate,
        )

    val viewModel = personalSpaceViewModel(repository, FakeAuthRepository())
    assertEquals(LoadState.Loading, viewModel.uiState.value.loadState)
    assertEquals("", viewModel.uiState.value.currentFolderId)
    assertEquals(emptyList<JDRFile>(), viewModel.uiState.value.items)
    assertFalse(viewModel.uiState.value.canNavigateUp)

    idleMainLooper()
    assertEquals(listOf(ownerId), repository.requestedRootOwners)
    assertTrue(repository.folderFetchRequests.isEmpty())

    fetchGate.complete(Unit)
    idleMainLooper()

    assertEquals(
        PersonalSpaceUiState(
            items = listOf(rootFolder, rootFile),
            currentFolderId = "",
            loadState = LoadState.Success,
        ),
        viewModel.uiState.value,
    )

    repository.rootItemsFlow.value = listOf(rootFile)
    idleMainLooper()
    assertEquals(listOf(rootFile), viewModel.uiState.value.items)
  }

  @Test
  fun signingOutClearsLoadedFilesAndFolderNavigation() {
    val repository =
        FakePersonalSpaceRepository(
            rootItems = listOf(rootFolder, rootFile),
            itemsByFolder = mapOf(rootFolder.id to listOf(nestedFile)),
        )
    val auth = FakeAuthRepository()
    val viewModel = personalSpaceViewModel(repository, auth)
    idleMainLooper()

    viewModel.onItemClicked(rootFolder) {}
    idleMainLooper()
    assertEquals(listOf(nestedFile), viewModel.uiState.value.items)
    assertTrue(viewModel.uiState.value.canNavigateUp)

    auth.currentUser.value = null
    idleMainLooper()

    assertEquals(LoadState.SignedOut, viewModel.uiState.value.loadState)
    assertEquals(emptyList<JDRFile>(), viewModel.uiState.value.items)
    assertEquals("", viewModel.uiState.value.currentFolderId)
    assertFalse(viewModel.uiState.value.canNavigateUp)
  }

  @Test
  fun openFolderAtShowsTheFolderAndBackGoesUpThroughItsAncestors() {
    val repository =
        FakePersonalSpaceRepository(
            rootItems = listOf(rootFolder),
            itemsByFolder =
                mapOf(rootFolder.id to listOf(nestedFolder), nestedFolder.id to listOf(nestedFile)),
        )
    val viewModel = personalSpaceViewModel(repository, FakeAuthRepository())
    idleMainLooper()

    viewModel.openFolderAt(nestedFolder, listOf(rootFolder))
    idleMainLooper()

    assertEquals(nestedFolder.id, viewModel.uiState.value.currentFolderId)
    assertEquals(listOf(nestedFile), viewModel.uiState.value.items)
    assertEquals(listOf("Folder", "Nested folder"), viewModel.uiState.value.folderPath)
    assertTrue(viewModel.uiState.value.canNavigateUp)

    viewModel.onNavigateUp()
    idleMainLooper()

    assertEquals(rootFolder.id, viewModel.uiState.value.currentFolderId)
    assertEquals(listOf(nestedFolder), viewModel.uiState.value.items)
    assertEquals(listOf("Folder"), viewModel.uiState.value.folderPath)

    viewModel.onNavigateUp()
    idleMainLooper()

    assertEquals("", viewModel.uiState.value.currentFolderId)
    assertEquals(listOf(rootFolder), viewModel.uiState.value.items)
    assertFalse(viewModel.uiState.value.canNavigateUp)
  }

  @Test
  fun openFolderAtReplacesThePreviousNavigation() {
    val repository =
        FakePersonalSpaceRepository(
            rootItems = listOf(rootFolder, ownedFolder),
            itemsByFolder = mapOf(rootFolder.id to listOf(nestedFolder)),
        )
    val viewModel = personalSpaceViewModel(repository, FakeAuthRepository())
    idleMainLooper()
    viewModel.onItemClicked(ownedFolder) {}
    idleMainLooper()

    viewModel.openFolderAt(rootFolder, emptyList())
    idleMainLooper()
    viewModel.onNavigateUp()
    idleMainLooper()

    assertEquals("", viewModel.uiState.value.currentFolderId)
    assertEquals(emptyList<String>(), viewModel.uiState.value.folderPath)
    assertFalse(viewModel.uiState.value.canNavigateUp)
  }

  @Test
  fun openFolderAtRejectsAFileAndStaysWhereItWas() {
    val viewModel =
        personalSpaceViewModel(
            FakePersonalSpaceRepository(rootItems = listOf(rootFolder)),
            FakeAuthRepository(),
        )
    idleMainLooper()

    val error =
        assertThrows(IllegalArgumentException::class.java) {
          viewModel.openFolderAt(rootFile, emptyList())
        }
    idleMainLooper()

    assertEquals("Only a folder can be opened.", error.message)
    assertEquals("", viewModel.uiState.value.currentFolderId)
    assertEquals(listOf(rootFolder), viewModel.uiState.value.items)
    assertFalse(viewModel.uiState.value.canNavigateUp)
  }

  @Test
  fun authStateFailureClearsNavigationAndNavigateUpDoesNotFetch() {
    val authFailureGate = CompletableDeferred<Unit>()
    val folderFetchGate = CompletableDeferred<Unit>()
    val repository =
        FakePersonalSpaceRepository(
            rootItems = listOf(rootFolder),
            folderFetchGate = folderFetchGate,
        )
    val failingAuthState = flow {
      emit(AuthUser(ownerId, "player@example.com", "Player"))
      authFailureGate.await()
      throw IllegalStateException("")
    }
    val viewModel =
        personalSpaceViewModel(repository, FakeAuthRepository(authStateFlow = failingAuthState))
    idleMainLooper()

    viewModel.onItemClicked(rootFolder) {}
    idleMainLooper()
    assertEquals(rootFolder.id, viewModel.uiState.value.currentFolderId)
    assertTrue(viewModel.uiState.value.canNavigateUp)

    authFailureGate.complete(Unit)
    idleMainLooper()

    assertEquals(
        LoadState.Error(WorkspaceError.ITEMS_LOAD_FAILED),
        viewModel.uiState.value.loadState,
    )
    assertEquals(emptyList<JDRFile>(), viewModel.uiState.value.items)
    assertEquals("", viewModel.uiState.value.currentFolderId)
    assertFalse(viewModel.uiState.value.canNavigateUp)

    folderFetchGate.complete(Unit)
    idleMainLooper()
    viewModel.onNavigateUp() // to call OnNavigateUp() and assert that  it do not fetch
    idleMainLooper()

    assertEquals(
        LoadState.Error(WorkspaceError.ITEMS_LOAD_FAILED),
        viewModel.uiState.value.loadState,
    )
    assertEquals(listOf(ownerId), repository.requestedRootOwners)
    assertEquals(listOf(rootFolder.id), repository.folderFetchRequests)
  }

  @Test
  fun signingOutCancelsPendingWritesWithoutNavigatingOrReplacingSignedOutState() {
    val writeGate = CompletableDeferred<Unit>()
    val repository = FakePersonalSpaceRepository(createGate = writeGate)
    val auth = FakeAuthRepository()
    val viewModel = personalSpaceViewModel(repository, auth)
    idleMainLooper()

    viewModel.onNewFolderSelected()
    viewModel.onNewFolderNameChanged("Pending folder")
    viewModel.createFolder()
    var navigatedToFile = false
    viewModel.onNewFileSelected(DocumentType.CHARACTER, characterName) { navigatedToFile = true }
    idleMainLooper()
    assertEquals(2, repository.createdFiles.size)

    auth.currentUser.value = null
    idleMainLooper()
    writeGate.complete(Unit)
    idleMainLooper()

    assertEquals(LoadState.SignedOut, viewModel.uiState.value.loadState)
    assertEquals(emptyList<JDRFile>(), viewModel.uiState.value.items)
    assertFalse(navigatedToFile)
  }

  /** Verifies folder entry, nested back navigation, and the exact repository fetch sequence. */
  @Test
  fun folderClickLoadsItsItemsAndNavigateUpReturnsToParent() {
    val folderFetchGate = CompletableDeferred<Unit>()
    val repository =
        FakePersonalSpaceRepository(
            rootItems = listOf(rootFolder, rootFile),
            itemsByFolder =
                mapOf(
                    rootFolder.id to listOf(nestedFolder),
                    nestedFolder.id to listOf(nestedFile),
                ),
            folderFetchGate = folderFetchGate,
        )
    val viewModel = personalSpaceViewModel(repository, FakeAuthRepository())
    idleMainLooper()

    viewModel.onItemClicked(rootFolder) {}
    assertEquals(rootFolder.id, viewModel.uiState.value.currentFolderId)
    assertTrue(viewModel.uiState.value.canNavigateUp)
    assertEquals(LoadState.Loading, viewModel.uiState.value.loadState)
    idleMainLooper()
    assertEquals(LoadState.Loading, viewModel.uiState.value.loadState)
    folderFetchGate.complete(Unit)
    idleMainLooper()

    assertEquals(rootFolder.id, viewModel.uiState.value.currentFolderId)
    assertEquals(listOf(nestedFolder), viewModel.uiState.value.items)
    assertEquals(LoadState.Success, viewModel.uiState.value.loadState)
    assertEquals(listOf(rootFolder.id), repository.folderFetchRequests)

    viewModel.onItemClicked(nestedFolder) {}
    idleMainLooper()

    assertEquals(nestedFolder.id, viewModel.uiState.value.currentFolderId)
    assertEquals(listOf(nestedFile), viewModel.uiState.value.items)
    assertEquals(listOf(rootFolder.id, nestedFolder.id), repository.folderFetchRequests)

    viewModel.onNavigateUp()
    idleMainLooper()

    assertEquals(rootFolder.id, viewModel.uiState.value.currentFolderId)
    assertEquals(listOf(nestedFolder), viewModel.uiState.value.items)
    assertTrue(viewModel.uiState.value.canNavigateUp)
    assertEquals(LoadState.Success, viewModel.uiState.value.loadState)

    viewModel.onNavigateUp()
    idleMainLooper()

    assertEquals("", viewModel.uiState.value.currentFolderId)
    assertEquals(listOf(rootFolder, rootFile), viewModel.uiState.value.items)
    assertFalse(viewModel.uiState.value.canNavigateUp)
    assertEquals(LoadState.Success, viewModel.uiState.value.loadState)
    viewModel.onNavigateUp()
    assertEquals("", viewModel.uiState.value.currentFolderId)
    assertEquals(listOf(rootFolder, rootFile), viewModel.uiState.value.items)
    assertEquals(listOf(ownerId, ownerId), repository.requestedRootOwners)
    assertEquals(
        listOf(rootFolder.id, nestedFolder.id, rootFolder.id),
        repository.folderFetchRequests,
    )
  }

  /** Verifies a second folder tap is ignored while the first folder is still opening. */
  @Test
  fun secondFolderTapWhileOneIsOpeningIsIgnored() {
    val otherFolder = JDRFile("folder-3", "Other folder", type = DocumentType.FOLDER)
    val folderFetchGate = CompletableDeferred<Unit>()
    val repository =
        FakePersonalSpaceRepository(
            rootItems = listOf(rootFolder, otherFolder),
            itemsByFolder = mapOf(rootFolder.id to listOf(nestedFile)),
            folderFetchGate = folderFetchGate,
        )
    val viewModel = personalSpaceViewModel(repository, FakeAuthRepository())
    idleMainLooper()

    viewModel.onItemClicked(rootFolder) {}
    viewModel.onItemClicked(otherFolder) {} // the screen still shows the old list: ignored
    idleMainLooper()
    folderFetchGate.complete(Unit)
    idleMainLooper()

    assertEquals(rootFolder.id, viewModel.uiState.value.currentFolderId)
    assertEquals(listOf(rootFolder.name), viewModel.uiState.value.folderPath)
    assertEquals(listOf(nestedFile), viewModel.uiState.value.items)
    assertEquals(listOf(rootFolder.id), repository.folderFetchRequests)

    viewModel.onNavigateUp()
    idleMainLooper()

    assertEquals("", viewModel.uiState.value.currentFolderId)
    assertEquals(listOf(rootFolder, otherFolder), viewModel.uiState.value.items)
    assertFalse(viewModel.uiState.value.canNavigateUp)
  }

  /** Verifies that all non-folder file types are sent to document navigation, not folder fetch. */
  @Test
  fun clickingAnyNonFolderNavigatesToItsDocument() {
    val repository = FakePersonalSpaceRepository(rootItems = listOf(rootFile, characterFile))
    val viewModel = personalSpaceViewModel(repository, FakeAuthRepository())
    idleMainLooper()

    val openedDocuments = mutableListOf<JDRFile>()
    viewModel.onItemClicked(rootFile) { openedDocuments.add(it) }
    viewModel.onItemClicked(characterFile) { openedDocuments.add(it) }

    assertEquals("", viewModel.uiState.value.currentFolderId)
    assertEquals(listOf(rootFile, characterFile), openedDocuments)
    assertEquals(listOf(ownerId), repository.requestedRootOwners)
  }

  /** Verifies new files use the current folder and navigation receives the new file ID. */
  @Test
  fun newFileIsCreatedInCurrentFolderAndCallbackReceivesFileId() {
    val repository =
        FakePersonalSpaceRepository(
            rootItems = listOf(rootFolder),
            itemsByFolder = mapOf(rootFolder.id to listOf(nestedFile)),
        )
    val viewModel = personalSpaceViewModel(repository, FakeAuthRepository())
    idleMainLooper()
    viewModel.onItemClicked(rootFolder) {}
    idleMainLooper()

    var navigatedFileId = ""
    viewModel.onAddClicked()
    viewModel.onNewFileSelected(DocumentType.CHARACTER, characterName) { navigatedFileId = it.id }
    idleMainLooper()

    assertEquals(1, repository.createdFiles.size)
    assertEquals(characterName, repository.createdFiles.single().name)
    assertEquals(rootFolder.id, repository.createdFiles.single().personalParentId)
    assertEquals(repository.createdFiles.single().id, navigatedFileId)
    assertFalse(viewModel.uiState.value.isAddMenuExpanded)
  }

  /** A new lore sheet starts from the empty lore template, in the open folder, and opens. */
  @Test
  fun newLoreSheetIsCreatedInCurrentFolderAndOpens() {
    val repository =
        FakePersonalSpaceRepository(
            rootItems = listOf(rootFolder),
            itemsByFolder = mapOf(rootFolder.id to emptyList()),
        )
    val viewModel = personalSpaceViewModel(repository, FakeAuthRepository())
    idleMainLooper()
    viewModel.onItemClicked(rootFolder) {}
    idleMainLooper()

    val opened = mutableListOf<JDRFile>()
    viewModel.onAddClicked()
    viewModel.onNewFileSelected(DocumentType.TEXT, loreName) { opened += it }
    idleMainLooper()

    val expected =
        JDRFile(
            id = "created-folder-id",
            name = loreName,
            ownerId = ownerId,
            personalParentId = rootFolder.id,
            type = DocumentType.TEXT,
            content = JDRFileJsonCodec.serializeLore(null),
        )
    assertEquals(listOf(expected), repository.createdFiles)
    assertEquals(listOf(expected), opened)
    assertFalse(viewModel.uiState.value.isAddMenuExpanded)
    assertFalse(viewModel.uiState.value.isCreatingFile)
  }

  /** A second tap while a sheet is being created is ignored, so only one sheet exists. */
  @Test
  fun doubleTapOnNewSheetCreatesOnlyOne() {
    val createGate = CompletableDeferred<Unit>()
    val repository = FakePersonalSpaceRepository(createGate = createGate)
    val viewModel = personalSpaceViewModel(repository, FakeAuthRepository())
    idleMainLooper()
    val opened = mutableListOf<JDRFile>()

    viewModel.onNewFileSelected(DocumentType.TEXT, loreName) { opened += it }
    viewModel.onNewFileSelected(DocumentType.CHARACTER, characterName) { opened += it }
    idleMainLooper()

    assertTrue(viewModel.uiState.value.isCreatingFile)
    assertEquals(listOf(DocumentType.TEXT), repository.createdFiles.map { it.type })

    createGate.complete(Unit)
    idleMainLooper()

    assertEquals(listOf(DocumentType.TEXT), opened.map { it.type })
    assertFalse(viewModel.uiState.value.isCreatingFile)
  }

  /** A refused creation shows its error and opens nothing; the user can try again. */
  @Test
  fun failedLoreCreationShowsTheErrorWithoutOpening() {
    val repository =
        FakePersonalSpaceRepository(createFailure = IllegalStateException("Permission denied"))
    val viewModel = personalSpaceViewModel(repository, FakeAuthRepository())
    idleMainLooper()
    val opened = mutableListOf<JDRFile>()

    viewModel.onNewFileSelected(DocumentType.TEXT, loreName) { opened += it }
    idleMainLooper()

    assertEquals(
        LoadState.Error(WorkspaceError.CREATE_FILE_ERROR),
        viewModel.uiState.value.loadState,
    )
    assertEquals(emptyList<JDRFile>(), opened)
    assertFalse(viewModel.uiState.value.isCreatingFile)
  }

  /** Only sheets can be created from "New …": a folder has its own dialog. */
  @Test
  fun newFileRejectsTypesThatAreNotSheets() {
    val repository = FakePersonalSpaceRepository()
    val viewModel = personalSpaceViewModel(repository, FakeAuthRepository())
    idleMainLooper()

    assertThrows(IllegalArgumentException::class.java) {
      viewModel.onNewFileSelected(DocumentType.FOLDER, characterName) {}
    }
    idleMainLooper()

    assertEquals(emptyList<JDRFile>(), repository.createdFiles)
    assertFalse(viewModel.uiState.value.isCreatingFile)
  }

  /** Verifies add-menu, new-folder dialog, draft-name, and dismissal state transitions. */
  @Test
  fun addMenuAndFolderDialogUpdateUiState() {
    val viewModel = personalSpaceViewModel(FakePersonalSpaceRepository(), FakeAuthRepository())
    idleMainLooper()

    viewModel.onAddClicked()
    assertTrue(viewModel.uiState.value.isAddMenuExpanded)
    viewModel.onAddMenuDismissed()
    assertFalse(viewModel.uiState.value.isAddMenuExpanded)
    viewModel.onAddClicked()

    viewModel.onNewFolderSelected()
    assertFalse(viewModel.uiState.value.isAddMenuExpanded)
    assertTrue(viewModel.uiState.value.isNewFolderDialogOpen)

    viewModel.onNewFolderNameChanged("New folder")
    assertEquals("New folder", viewModel.uiState.value.newFolderName)
    viewModel.onNewFolderDialogDismissed()
    assertFalse(viewModel.uiState.value.isNewFolderDialogOpen)
    assertEquals("", viewModel.uiState.value.newFolderName)
    assertEquals(null, viewModel.uiState.value.newFolderError)
  }

  @Test
  fun aTypedFolderNameIsCutToTheMaximumLength() {
    val viewModel = personalSpaceViewModel(FakePersonalSpaceRepository(), FakeAuthRepository())
    idleMainLooper()

    viewModel.onNewFolderNameChanged("a".repeat(JDRFile.MAX_NAME_LENGTH + 10))

    assertEquals("a".repeat(JDRFile.MAX_NAME_LENGTH), viewModel.uiState.value.newFolderName)
  }

  @Test
  fun anEmojiAtTheLimitIsNotSplitInAFolderName() {
    val viewModel = personalSpaceViewModel(FakePersonalSpaceRepository(), FakeAuthRepository())
    idleMainLooper()
    val start = "a".repeat(JDRFile.MAX_NAME_LENGTH - 1)

    viewModel.onNewFolderNameChanged(start + "😀")

    assertEquals(start, viewModel.uiState.value.newFolderName)
  }

  /** Verifies the saved folder's full data, including its trimmed name and current parent. */
  @Test
  fun createFolderUsesCurrentFolderAndTrimsName() {
    val repository = FakePersonalSpaceRepository(rootItems = listOf(rootFolder))
    val viewModel = personalSpaceViewModel(repository, FakeAuthRepository())
    idleMainLooper()
    viewModel.onItemClicked(rootFolder) {}
    idleMainLooper()
    viewModel.onNewFolderSelected()
    viewModel.onNewFolderNameChanged("  New folder  ")

    viewModel.createFolder()
    idleMainLooper()

    assertEquals(1, repository.createdFiles.size)
    assertNotNull(repository.createdFiles.single().id)
    assertNotEquals("", repository.createdFiles.single().id)
    assertEquals("created-folder-id", repository.createdFiles.single().id)
    assertEquals("New folder", repository.createdFiles.single().name)
    assertEquals(ownerId, repository.createdFiles.single().ownerId)
    assertEquals(rootFolder.id, repository.createdFiles.single().personalParentId)
    assertEquals(DocumentType.FOLDER, repository.createdFiles.single().type)
    assertFalse(viewModel.uiState.value.isNewFolderDialogOpen)
    assertEquals(null, viewModel.uiState.value.newFolderError)
  }

  @Test
  fun createFolderAtRootHasNoParentFolders() {
    val repository = FakePersonalSpaceRepository()
    val viewModel = personalSpaceViewModel(repository, FakeAuthRepository())
    idleMainLooper()
    viewModel.onNewFolderSelected()
    viewModel.onNewFolderNameChanged("Root folder")

    viewModel.createFolder()
    idleMainLooper()

    assertEquals(1, repository.createdFiles.size)
    assertNotNull(repository.createdFiles.single().id)
    assertNotEquals("", repository.createdFiles.single().id)
    assertEquals("created-folder-id", repository.createdFiles.single().id)
    assertEquals("Root folder", repository.createdFiles.single().name)
    assertEquals(ownerId, repository.createdFiles.single().ownerId)
    assertEquals("", repository.createdFiles.single().personalParentId)
    assertEquals(DocumentType.FOLDER, repository.createdFiles.single().type)
    assertFalse(viewModel.uiState.value.isNewFolderDialogOpen)
    assertEquals(null, viewModel.uiState.value.newFolderError)
  }

  /** Verifies blank-name validation and that repository failures remain visible in the dialog. */
  @Test
  fun createFolderShowsValidationAndRepositoryErrors() {
    val repository =
        FakePersonalSpaceRepository(createFailure = IllegalStateException("Create denied"))
    val viewModel = personalSpaceViewModel(repository, FakeAuthRepository())
    idleMainLooper()
    viewModel.onNewFolderSelected()

    viewModel.createFolder()
    assertEquals(WorkspaceError.FOLDER_NAME_REQUIRED, viewModel.uiState.value.newFolderError)

    viewModel.onNewFolderNameChanged("Folder")
    assertEquals(null, viewModel.uiState.value.newFolderError)
    viewModel.createFolder()
    idleMainLooper()

    assertEquals(WorkspaceError.CREATE_FOLDER_FAILED, viewModel.uiState.value.newFolderError)
    assertTrue(viewModel.uiState.value.isNewFolderDialogOpen)
    assertFalse(viewModel.uiState.value.isCreatingFolder)
  }

  /** Verifies a double tap on "Create" saves one folder and the flag is cleared afterwards. */
  @Test
  fun doubleTapOnCreateCreatesOnlyOneFolder() {
    val createGate = CompletableDeferred<Unit>()
    val repository = FakePersonalSpaceRepository(createGate = createGate)
    val viewModel = personalSpaceViewModel(repository, FakeAuthRepository())
    idleMainLooper()
    viewModel.onNewFolderSelected()
    viewModel.onNewFolderNameChanged("Folder")

    viewModel.createFolder()
    viewModel.createFolder() // second tap while the first creation is running
    idleMainLooper()

    assertTrue(viewModel.uiState.value.isCreatingFolder)
    assertEquals(1, repository.createdFiles.size)

    createGate.complete(Unit)
    idleMainLooper()

    assertEquals(1, repository.createdFiles.size)
    assertFalse(viewModel.uiState.value.isCreatingFolder)
    assertFalse(viewModel.uiState.value.isNewFolderDialogOpen)
  }

  /** Verifies fetch failures expose their message and leave the failed directory's items empty. */
  @Test
  fun fetchFailureSetsErrorState() {
    val fetchGate = CompletableDeferred<Unit>()
    val repository =
        FakePersonalSpaceRepository(
            failure = IllegalStateException("Permission denied"),
            fetchGate = fetchGate,
        )
    val viewModel = personalSpaceViewModel(repository, FakeAuthRepository())

    assertEquals(LoadState.Loading, viewModel.uiState.value.loadState)
    idleMainLooper()
    assertEquals(listOf(ownerId), repository.requestedRootOwners)
    assertTrue(repository.folderFetchRequests.isEmpty())

    fetchGate.complete(Unit)
    idleMainLooper()

    assertEquals(
        LoadState.Error(WorkspaceError.ITEMS_LOAD_FAILED),
        viewModel.uiState.value.loadState,
    )
    assertEquals(emptyList<JDRFile>(), viewModel.uiState.value.items)
    assertEquals("", viewModel.uiState.value.currentFolderId)
    assertFalse(viewModel.uiState.value.canNavigateUp)
  }

  @Test
  fun newFileCreationIsCancelledOnSignOutWithoutNavigating() {
    val createGate = CompletableDeferred<Unit>()
    val repository = FakePersonalSpaceRepository(createGate = createGate)
    val auth = FakeAuthRepository()
    val viewModel = personalSpaceViewModel(repository, auth)
    idleMainLooper()
    var navigatedFileId: String? = null

    viewModel.onNewFileSelected(DocumentType.CHARACTER, characterName) { navigatedFileId = it.id }

    auth.currentUser.value = null
    idleMainLooper()
    createGate.complete(Unit)
    idleMainLooper()

    assertTrue(repository.createCancelled)
    assertEquals(LoadState.SignedOut, viewModel.uiState.value.loadState)
    assertEquals(null, navigatedFileId)
  }

  // ============ Rename tests ============

  @Test
  fun renameSelectedOpensTheDialogWithTheFolderName() {
    val viewModel = renamingViewModel(FakePersonalSpaceRepository(rootItems = listOf(ownedFolder)))

    assertEquals("maps", viewModel.uiState.value.renamingItemId)
    assertEquals("Maps", viewModel.uiState.value.renameName)
    assertEquals(null, viewModel.uiState.value.renameError)
  }

  @Test
  fun renameSelectedOpensTheDialogWithTheImageName() {
    val viewModel =
        renamingViewModel(FakePersonalSpaceRepository(rootItems = listOf(ownedImage)), ownedImage)

    assertEquals("dungeon", viewModel.uiState.value.renamingItemId)
    assertEquals("Dungeon map", viewModel.uiState.value.renameName)
  }

  // A sheet is renamed in its editor, which keeps the name inside the sheet the same.
  @Test
  fun renameSelectedIgnoresSheetsAndGroupRoots() {
    listOf(DocumentType.CHARACTER, DocumentType.TEXT, DocumentType.GROUP_ROOT).forEach { type ->
      val item = JDRFile("item", "Item", ownerId = ownerId, type = type)
      val viewModel = renamingViewModel(FakePersonalSpaceRepository(rootItems = listOf(item)), item)

      assertEquals("$type", null, viewModel.uiState.value.renamingItemId)
    }
  }

  // The content of an image is the path of its picture: losing it would break the image.
  @Test
  fun renamingAnImageSavesTheTrimmedNameAndKeepsEverythingElse() {
    val repository = FakePersonalSpaceRepository(rootItems = listOf(ownedImage))
    val viewModel = renamingViewModel(repository, ownedImage)

    viewModel.onRenameNameChanged("  Sunken crypt  ")
    viewModel.renameItem()
    idleMainLooper()

    assertEquals(
        listOf(FileEdit("dungeon", "Sunken crypt", "images/authenticated-user-42/dungeon")),
        repository.updates,
    )
    assertEquals(listOf(ownedImage.copy(name = "Sunken crypt")), viewModel.uiState.value.items)
    assertEquals(null, viewModel.uiState.value.renamingItemId)
  }

  @Test
  fun renamingFolderSavesTrimmedNameAndShowsItInTheList() {
    val repository = FakePersonalSpaceRepository(rootItems = listOf(ownedFolder, rootFile))
    val viewModel = renamingViewModel(repository)

    viewModel.onRenameNameChanged("  World maps  ")
    viewModel.renameItem()
    idleMainLooper()

    assertEquals(listOf(FileEdit("maps", "World maps", "")), repository.updates)
    assertEquals(listOf("World maps", "File"), viewModel.uiState.value.items.map { it.name })
    assertEquals(null, viewModel.uiState.value.renamingItemId)
    assertFalse(viewModel.uiState.value.isRenaming)
  }

  @Test
  fun renamedFolderKeepsItsNameAfterReopeningPersonalSpace() {
    val repository = FakePersonalSpaceRepository(rootItems = listOf(ownedFolder))
    val viewModel = renamingViewModel(repository)
    viewModel.onRenameNameChanged("World maps")
    viewModel.renameItem()
    idleMainLooper()

    val reopened = personalSpaceViewModel(repository, FakeAuthRepository())
    idleMainLooper()

    assertEquals(listOf(ownedFolder.copy(name = "World maps")), reopened.uiState.value.items)
  }

  @Test
  fun renamedFolderKeepsItsContentsAndOpensUnderItsNewName() {
    val repository =
        FakePersonalSpaceRepository(
            rootItems = listOf(ownedFolder),
            itemsByFolder = mapOf("maps" to listOf(ownedChild, ownedSubfolder)),
        )
    val viewModel = renamingViewModel(repository)
    viewModel.onRenameNameChanged("World maps")
    viewModel.renameItem()
    idleMainLooper()

    viewModel.onItemClicked(viewModel.uiState.value.items.single()) {}
    idleMainLooper()

    assertEquals(listOf(FileEdit("maps", "World maps", "")), repository.updates)
    assertEquals("maps", viewModel.uiState.value.currentFolderId)
    assertEquals(listOf("World maps"), viewModel.uiState.value.folderPath)
    // Default order by type: the subfolder before the file.
    assertEquals(listOf(ownedSubfolder, ownedChild), viewModel.uiState.value.items)
  }

  @Test
  fun blankRenameShowsAnErrorWithoutSaving() {
    val repository = FakePersonalSpaceRepository(rootItems = listOf(ownedFolder))
    val viewModel = renamingViewModel(repository)

    viewModel.onRenameNameChanged("   ")
    viewModel.renameItem()
    idleMainLooper()

    assertEquals(WorkspaceError.ITEM_NAME_REQUIRED, viewModel.uiState.value.renameError)
    assertEquals("maps", viewModel.uiState.value.renamingItemId)
    assertEquals(emptyList<FileEdit>(), repository.updates)
  }

  @Test
  fun folderOwnedBySomeoneElseCannotBeRenamed() {
    val foreign = ownedFolder.copy(ownerId = "someone-else")
    val repository = FakePersonalSpaceRepository(rootItems = listOf(foreign))
    val viewModel = renamingViewModel(repository, foreign)

    viewModel.onRenameNameChanged("Taken")
    viewModel.renameItem()
    idleMainLooper()

    assertEquals(
        WorkspaceError.NOT_OWNER,
        viewModel.uiState.value.renameError,
    )
    assertEquals(emptyList<FileEdit>(), repository.updates)
    assertEquals(listOf(foreign), viewModel.uiState.value.items)
  }

  @Test
  fun folderThatNoLongerExistsCannotBeRenamed() {
    val repository = FakePersonalSpaceRepository()
    val viewModel = renamingViewModel(repository)

    viewModel.onRenameNameChanged("World maps")
    viewModel.renameItem()
    idleMainLooper()

    assertEquals(WorkspaceError.ITEM_MISSING, viewModel.uiState.value.renameError)
    assertEquals(emptyList<FileEdit>(), repository.updates)
  }

  @Test
  fun itemThatIsNoLongerAFolderCannotBeRenamed() {
    val nowAFile = ownedFolder.copy(type = DocumentType.TEXT)
    val repository = FakePersonalSpaceRepository(rootItems = listOf(nowAFile))
    val viewModel = renamingViewModel(repository)

    viewModel.onRenameNameChanged("World maps")
    viewModel.renameItem()
    idleMainLooper()

    assertEquals(WorkspaceError.NOT_RENAMABLE, viewModel.uiState.value.renameError)
    assertEquals(emptyList<FileEdit>(), repository.updates)
  }

  @Test
  fun renamingWhileSignedOutShowsTheSignedOutError() {
    val repository = FakePersonalSpaceRepository(rootItems = listOf(ownedFolder))
    val viewModel = personalSpaceViewModel(repository, FakeAuthRepository(initialUser = null))
    idleMainLooper()
    viewModel.onRenameSelected(ownedFolder)

    viewModel.onRenameNameChanged("World maps")
    viewModel.renameItem()
    idleMainLooper()

    assertEquals(WorkspaceError.SIGNED_OUT, viewModel.uiState.value.renameError)
    assertEquals(emptyList<FileEdit>(), repository.updates)
  }

  @Test
  fun repositoryFailureKeepsTheDialogOpenWithTheError() {
    val repository =
        FakePersonalSpaceRepository(
            rootItems = listOf(ownedFolder),
            updateFailure = IllegalStateException("Permission denied"),
        )
    val viewModel = renamingViewModel(repository)

    viewModel.onRenameNameChanged("World maps")
    viewModel.renameItem()
    idleMainLooper()

    assertEquals(WorkspaceError.RENAME_ERROR, viewModel.uiState.value.renameError)
    assertEquals("maps", viewModel.uiState.value.renamingItemId)
    assertFalse(viewModel.uiState.value.isRenaming)
    assertEquals(listOf(ownedFolder), viewModel.uiState.value.items)
  }

  @Test
  fun renameInProgressIgnoresSecondTapAndDismissal() {
    val updateGate = CompletableDeferred<Unit>()
    val repository =
        FakePersonalSpaceRepository(rootItems = listOf(ownedFolder), updateGate = updateGate)
    val viewModel = renamingViewModel(repository)
    viewModel.onRenameNameChanged("World maps")

    viewModel.renameItem()
    viewModel.renameItem()
    viewModel.onRenameDialogDismissed()
    idleMainLooper()

    assertTrue(viewModel.uiState.value.isRenaming)
    assertEquals("maps", viewModel.uiState.value.renamingItemId)
    assertEquals(1, repository.updates.size)

    updateGate.complete(Unit)
    idleMainLooper()

    assertFalse(viewModel.uiState.value.isRenaming)
    assertEquals(null, viewModel.uiState.value.renamingItemId)
  }

  @Test
  fun dismissingRenameClosesTheDialogWithoutSaving() {
    val repository = FakePersonalSpaceRepository(rootItems = listOf(ownedFolder))
    val viewModel = renamingViewModel(repository)
    viewModel.onRenameNameChanged("World maps")

    viewModel.onRenameDialogDismissed()
    idleMainLooper()

    assertEquals(null, viewModel.uiState.value.renamingItemId)
    assertEquals("", viewModel.uiState.value.renameName)
    assertEquals(emptyList<FileEdit>(), repository.updates)
    assertEquals(listOf(ownedFolder), viewModel.uiState.value.items)
  }

  // ============ Sort order ============

  @Test
  fun itemsFollowTheTypeOrderByDefault() {
    val repository =
        FakePersonalSpaceRepository(rootItems = listOf(characterFile, rootFile, rootFolder))

    val viewModel = personalSpaceViewModel(repository, FakeAuthRepository())
    idleMainLooper()

    assertEquals(FileSortOrder.TYPE, viewModel.uiState.value.sortOrder)
    assertEquals(listOf(rootFolder, rootFile, characterFile), viewModel.uiState.value.items)
  }

  @Test
  fun selectingAnOrderSortsTheShownItems() {
    val repository =
        FakePersonalSpaceRepository(rootItems = listOf(rootFolder, rootFile, characterFile))
    val viewModel = personalSpaceViewModel(repository, FakeAuthRepository())
    idleMainLooper()

    viewModel.onSortOrderSelected(FileSortOrder.NAME)

    assertEquals(FileSortOrder.NAME, viewModel.uiState.value.sortOrder)
    assertEquals(listOf(characterFile, rootFile, rootFolder), viewModel.uiState.value.items)
  }

  @Test
  fun selectedOrderAppliesToNewItemsAndOtherFolders() {
    val zebra = JDRFile("file-z", "Zebra", type = DocumentType.FOLDER)
    val repository =
        FakePersonalSpaceRepository(
            rootItems = listOf(rootFolder),
            itemsByFolder = mapOf(rootFolder.id to listOf(zebra, nestedFile)),
        )
    val viewModel = personalSpaceViewModel(repository, FakeAuthRepository())
    idleMainLooper()
    viewModel.onSortOrderSelected(FileSortOrder.NAME)

    repository.rootItemsFlow.value = listOf(rootFolder, characterFile)
    idleMainLooper()
    assertEquals(listOf(characterFile, rootFolder), viewModel.uiState.value.items)

    viewModel.onItemClicked(rootFolder) {}
    idleMainLooper()
    assertEquals(listOf(nestedFile, zebra), viewModel.uiState.value.items)
  }

  // ============ Image upload tests ============

  private val picture = Uri.parse("content://media/picker/0/42")

  @Test
  fun uploadImageAddsAnOwnedImageToTheRootAndClosesTheMenu() {
    val repository = FakePersonalSpaceRepository()
    val images = FakeImageRepository(workspaceRepository = repository)
    val viewModel = personalSpaceViewModel(repository, FakeAuthRepository(), images)
    idleMainLooper()
    viewModel.onAddClicked()

    viewModel.uploadImage(picture, "Harbour map")
    idleMainLooper()

    val expected =
        JDRFile(
            id = "created-folder-id",
            name = "Harbour map",
            ownerId = ownerId,
            personalParentId = "",
            type = DocumentType.IMAGE,
        )
    assertEquals(listOf(expected to picture), images.uploads)
    assertEquals(
        listOf(expected.copy(content = "images/$ownerId/created-folder-id")),
        repository.createdFiles,
    )
    assertEquals(ImageUploadState(), viewModel.uiState.value.imageUpload)
    assertFalse(viewModel.uiState.value.isAddMenuExpanded)
  }

  @Test
  fun uploadImageAddsTheImageToTheOpenFolder() {
    val repository = FakePersonalSpaceRepository(rootItems = listOf(rootFolder))
    val images = FakeImageRepository()
    val viewModel = personalSpaceViewModel(repository, FakeAuthRepository(), images)
    idleMainLooper()
    viewModel.onItemClicked(rootFolder) {}
    idleMainLooper()

    viewModel.uploadImage(picture, "Portrait")
    idleMainLooper()

    assertEquals(rootFolder.id, images.uploads.single().first.personalParentId)
  }

  @Test
  fun uploadImageShowsProgressAndIgnoresASecondPickWhileUploading() {
    val gate = CompletableDeferred<Unit>()
    val images = FakeImageRepository(progressSteps = listOf(0.25f, 0.5f), gate = gate)
    val viewModel =
        personalSpaceViewModel(FakePersonalSpaceRepository(), FakeAuthRepository(), images)
    idleMainLooper()

    viewModel.uploadImage(picture, "First")
    viewModel.uploadImage(picture, "Second")
    idleMainLooper()

    assertEquals(0.5f, viewModel.uiState.value.imageUpload.progress)
    assertTrue(viewModel.uiState.value.imageUpload.isUploading)
    assertEquals(listOf("First"), images.uploads.map { it.first.name })

    gate.complete(Unit)
    idleMainLooper()
    assertFalse(viewModel.uiState.value.imageUpload.isUploading)

    viewModel.uploadImage(picture, "Third")
    idleMainLooper()
    assertEquals(listOf("First", "Third"), images.uploads.map { it.first.name })
  }

  @Test
  fun eachUploadFailureIsExposedUntilShown() {
    val images = FakeImageRepository()
    val viewModel =
        personalSpaceViewModel(FakePersonalSpaceRepository(), FakeAuthRepository(), images)
    idleMainLooper()

    for (error in listOf(ImageError.TOO_LARGE, ImageError.UNSUPPORTED_FORMAT, ImageError.NETWORK)) {
      images.failure = error
      viewModel.uploadImage(picture, "Map")
      idleMainLooper()

      assertEquals(ImageUploadState(error = error), viewModel.uiState.value.imageUpload)
      viewModel.onImageUploadErrorShown()
      assertEquals(ImageUploadState(), viewModel.uiState.value.imageUpload)
    }
  }

  @Test
  fun uploadImageWhileSignedOutFailsWithNotSignedIn() {
    val images = FakeImageRepository()
    val viewModel =
        personalSpaceViewModel(
            FakePersonalSpaceRepository(),
            FakeAuthRepository(initialUser = null),
            images,
        )
    idleMainLooper()

    viewModel.uploadImage(picture, "Map")
    idleMainLooper()

    assertEquals(
        ImageUploadState(error = ImageError.NOT_SIGNED_IN),
        viewModel.uiState.value.imageUpload,
    )
  }

  @Test
  fun signingOutCancelsTheRunningUpload() {
    val images = FakeImageRepository(progressSteps = listOf(0.3f), gate = CompletableDeferred())
    val auth = FakeAuthRepository()
    val viewModel = personalSpaceViewModel(FakePersonalSpaceRepository(), auth, images)
    idleMainLooper()
    viewModel.uploadImage(picture, "Map")
    idleMainLooper()
    assertTrue(viewModel.uiState.value.imageUpload.isUploading)

    auth.currentUser.value = null
    idleMainLooper()

    assertTrue(images.uploadCancelled)
    assertEquals(ImageUploadState(), viewModel.uiState.value.imageUpload)
  }

  // Leaving the Personal Space for an earlier screen pops its navigation entry, which clears the
  // ViewModel stored there.
  @Test
  fun clearingTheViewModelCancelsTheRunningUpload() {
    val images = FakeImageRepository(progressSteps = listOf(0.3f), gate = CompletableDeferred())
    val store = ViewModelStore()
    val viewModel =
        personalSpaceViewModel(FakePersonalSpaceRepository(), FakeAuthRepository(), images)
    store.put("personalSpace", viewModel)
    idleMainLooper()
    viewModel.uploadImage(picture, "Map")
    idleMainLooper()
    assertTrue(viewModel.uiState.value.imageUpload.isUploading)

    store.clear()
    idleMainLooper()

    assertTrue(images.uploadCancelled)
  }

  @Test
  fun unexpectedFailureBeforeTheUploadIsReportedAsUnknown() {
    val images = FakeImageRepository()
    val auth = FakeAuthRepository(authStateFlow = flow { throw IllegalStateException("boom") })
    val viewModel = personalSpaceViewModel(FakePersonalSpaceRepository(), auth, images)
    idleMainLooper()

    viewModel.uploadImage(picture, "Map")
    idleMainLooper()

    assertEquals(ImageUploadState(error = ImageError.UNKNOWN), viewModel.uiState.value.imageUpload)
    assertEquals(emptyList<Pair<JDRFile, Uri>>(), images.uploads)
  }
}
