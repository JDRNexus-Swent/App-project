// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.workspace

import android.os.Looper
import com.github.se.jdrnexus.utils.FirebaseEmulatorTestUtils
import com.github.se.jdrnexus.utils.FirebaseEmulatorTestUtils.DEFAULT_TIMEOUT_MS
import com.github.se.jdrnexus.utils.waitFor
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.EventListener
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.WriteBatch
import io.mockk.coEvery
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import io.mockk.verify
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * Those tests use the Firestore emulator with the project security rules; start it with "firebase
 * emulators:exec --only auth,firestore"
 */
@RunWith(RobolectricTestRunner::class)
class WorkspaceRepositoryFirestoreTest {

  private lateinit var repository: WorkspaceRepository
  private lateinit var firestore: FirebaseFirestore

  @Before
  fun setUp() {
    // The repository acts as USER_ID, the owner of the files the tests act on.
    firestore = FirebaseEmulatorTestUtils.signInAs(USER_ID)
    repository = WorkspaceRepositoryFirestore(firestore)
    // USER_ID is a member of the groups the tests use.
    runBlocking {
      FirebaseEmulatorTestUtils.writeUserGroupIdsBypassingRules(
          firestore,
          USER_ID,
          "group",
          "other-group",
          "other",
      )
    }
  }

  @After
  fun tearDown() {
    runBlocking { FirebaseEmulatorTestUtils.tearDown(firestore, "documents", "users") }
  }

  // Test setup: the files are written as stored, bypassing the rules (they are not under test).
  private suspend fun persistFiles(vararg files: JDRFile) {
    files.forEach { file ->
      FirebaseEmulatorTestUtils.writeBypassingRules(firestore, "documents/${file.id}", file)
    }
  }

  /**
   * Reads [fileId] straight from the emulator, bypassing the repository and the rules, so tests
   * check what is really stored. Returns null if the document does not exist.
   */
  private suspend fun getPersistedFile(fileId: String): JDRFile? =
      FirebaseEmulatorTestUtils.readBypassingRules(
          firestore,
          "documents/$fileId",
          JDRFile::class.java,
      )

  /** A mocked database and its mocked `documents/<itemId>` document. */
  private class MockedDatabase(val firestore: FirebaseFirestore, val document: DocumentReference)

  /**
   * Mocks a database whose `documents/<itemId>` read returns [read], for the failures the emulator
   * cannot produce on demand.
   */
  private fun mockedDatabaseReading(itemId: String, read: Task<DocumentSnapshot>): MockedDatabase {
    val firestore = mockk<FirebaseFirestore>()
    val collection = mockk<CollectionReference>()
    val document = mockk<DocumentReference>()
    every { firestore.collection("documents") } returns collection
    every { collection.document(itemId) } returns document
    every { document.get() } returns read
    return MockedDatabase(firestore, document)
  }

  private suspend fun removeItemFromGroupAndPumpMainLooper(
      itemId: String,
      groupId: String,
      targetRepository: WorkspaceRepository = repository,
  ): Result<Unit> {
    val operation =
        CoroutineScope(Dispatchers.Default).async {
          targetRepository.removeItemFromGroup(itemId, groupId)
        }
    try {
      FirebaseEmulatorTestUtils.pumpMainLooperUntil(
          timeoutMessage = { "removeItemFromGroup did not complete within $DEFAULT_TIMEOUT_MS ms" }
      ) {
        operation.isCompleted
      }
    } catch (e: AssertionError) {
      operation.cancel()
      throw e
    }
    shadowOf(Looper.getMainLooper()).idle()
    return operation.await()
  }

  /** Same idea as removeItemFromGroupAndPumpMainLooper, for any repository call. */
  private suspend fun <T> runAndPumpMainLooper(operationName: String, block: suspend () -> T): T {
    val operation = CoroutineScope(Dispatchers.Default).async { block() }
    try {
      FirebaseEmulatorTestUtils.pumpMainLooperUntil(
          timeoutMessage = { "$operationName did not complete within $DEFAULT_TIMEOUT_MS ms" }
      ) {
        operation.isCompleted
      }
    } catch (e: AssertionError) {
      operation.cancel()
      throw e
    }
    shadowOf(Looper.getMainLooper()).idle()
    return operation.await()
  }

  private fun groupRootOf(groupId: String) =
      JDRFile(id = groupId, sharedGroupsIds = listOf(groupId), type = DocumentType.GROUP_ROOT)

  /** A file placed in [folderId] inside [groupId] (the group id means the group root). */
  private fun inGroup(
      id: String,
      groupId: String,
      folderId: String,
      type: DocumentType = DocumentType.TEXT,
      isHidden: Boolean = false,
      ownerId: String = "A",
  ) =
      JDRFile(
          id = id,
          ownerId = ownerId,
          sharedGroupsIds = listOf(groupId),
          placements = mapOf(groupId to Placement(folderId, isHidden)),
          type = type,
      )

  private fun hiddenIn(file: JDRFile, groupId: String) =
      file.copy(
          placements =
              file.placements + (groupId to file.placements.getValue(groupId).copy(isHidden = true))
      )

  private fun assertFailureWith(result: Result<*>, type: Class<out Throwable>, message: String) {
    assertTrue(result.isFailure)
    assertEquals(type, result.exceptionOrNull()?.javaClass)
    assertEquals(message, result.exceptionOrNull()?.message)
  }

  /** The placement of [id] in [groupId], or null if it has none (or does not exist). */
  private suspend fun placementOf(id: String, groupId: String = "group"): Placement? =
      getPersistedFile(id)?.placements?.get(groupId)

  /** Whether [id] is in [groupId], and checks that `placements` and `sharedGroupsIds` agree. */
  private suspend fun isInGroup(id: String, groupId: String = "group"): Boolean {
    val file = getPersistedFile(id) ?: return false
    // The two fields must always agree.
    assertEquals(groupId in file.placements, groupId in file.sharedGroupsIds)
    return groupId in file.placements
  }

  private suspend fun unshare(itemId: String) =
      removeItemFromGroupAndPumpMainLooper(itemId, "group")

  /** Deletes [itemId] through the repository. */
  private suspend fun delete(itemId: String, targetRepository: WorkspaceRepository = repository) =
      runAndPumpMainLooper("deleteFile") { targetRepository.deleteFile(itemId) }

  /** A file of owner "A" that sits in the personal folder [parent]. */
  private fun personal(id: String, parent: String, type: DocumentType = DocumentType.TEXT) =
      JDRFile(id = id, ownerId = "A", personalParentId = parent, type = type)

  @Test
  fun removeItemFromGroup_rejectsBlankItemId() = runBlocking {
    val result = repository.removeItemFromGroup("", "group-${UUID.randomUUID()}")

    assertTrue(result.isFailure)
    assertEquals(
        WorkspaceError.ITEM_ID_REQUIRED,
        (result.exceptionOrNull() as WorkspaceException).error,
    )
  }

  @Test
  fun removeItemFromGroup_rejectsBlankGroupId() = runBlocking {
    val result = repository.removeItemFromGroup("item-${UUID.randomUUID()}", " ")

    assertTrue(result.isFailure)
    assertEquals(IllegalArgumentException::class.java, result.exceptionOrNull()?.javaClass)
    assertEquals("Group ID cannot be empty.", result.exceptionOrNull()?.message)
  }

  @Test
  fun removeItemFromGroup_failsWhenItemDoesNotExist() = runBlocking {
    val result =
        removeItemFromGroupAndPumpMainLooper(
            itemId = "missing-${UUID.randomUUID()}",
            groupId = "group-${UUID.randomUUID()}",
        )

    assertTrue(result.isFailure)
    assertEquals(
        WorkspaceError.ITEM_MISSING,
        (result.exceptionOrNull() as WorkspaceException).error,
    )
  }

  @Test
  fun removeItemFromGroup_failsWhenItemIsNotSharedWithGroup() = runBlocking {
    val groupId = "group-${UUID.randomUUID()}"
    val file = JDRFile(id = "file-${UUID.randomUUID()}", sharedGroupsIds = listOf("other-group"))
    persistFiles(file)

    val result = removeItemFromGroupAndPumpMainLooper(file.id, groupId)

    assertTrue(result.isFailure)
    assertEquals(
        WorkspaceError.NO_GROUP_PLACEMENT,
        (result.exceptionOrNull() as WorkspaceException).error,
    )
    assertEquals(file, getPersistedFile(file.id))
  }

  @Test
  fun removeItemFromGroup_failsWhenFetchingItemFails() = runBlocking {
    val itemId = "item-${UUID.randomUUID()}"
    val groupId = "group-${UUID.randomUUID()}"
    val database =
        mockedDatabaseReading(itemId, Tasks.forException(IllegalStateException("read failed")))

    val result =
        WorkspaceRepositoryFirestore(database.firestore).removeItemFromGroup(itemId, groupId)

    assertTrue(result.isFailure)
    assertEquals(IllegalStateException::class.java, result.exceptionOrNull()?.javaClass)
    assertEquals("read failed", result.exceptionOrNull()?.message)
  }

  @Test
  fun removeItemFromGroup_propagatesCoroutineCancellation() = runBlocking {
    val itemId = "item-${UUID.randomUUID()}"
    val groupId = "group-${UUID.randomUUID()}"
    val neverAnsweredRead = TaskCompletionSource<DocumentSnapshot>().task
    val database = mockedDatabaseReading(itemId, neverAnsweredRead)
    var returnedResult: Result<Unit>? = null
    val job = launch {
      returnedResult =
          WorkspaceRepositoryFirestore(database.firestore).removeItemFromGroup(itemId, groupId)
    }
    yield()

    job.cancel()
    job.join()

    // The job counts as cancelled whatever the repository does, so only this proves the
    // cancellation was rethrown instead of being returned as a failure.
    assertNull(returnedResult)
  }

  @Test
  fun removeItemFromGroup_failsWhenFetchingDescendantsFails() = runBlocking {
    val groupId = "group-${UUID.randomUUID()}"
    val folder =
        JDRFile(
            id = "folder-${UUID.randomUUID()}",
            sharedGroupsIds = listOf(groupId),
            placements = mapOf(groupId to Placement(folderId = groupId)),
            type = DocumentType.FOLDER,
        )
    persistFiles(folder)
    FirebaseEmulatorTestUtils.writeUserGroupIdsBypassingRules(firestore, USER_ID, groupId)

    val failingRepository = spyk(WorkspaceRepositoryFirestore(firestore))
    coEvery { failingRepository.fetchAllGroupFiles(groupId) } throws
        IllegalStateException("descendant read failed")

    val result =
        removeItemFromGroupAndPumpMainLooper(
            itemId = folder.id,
            groupId = groupId,
            targetRepository = failingRepository,
        )

    assertTrue(result.isFailure)
    assertEquals(IllegalStateException::class.java, result.exceptionOrNull()?.javaClass)
    assertEquals("descendant read failed", result.exceptionOrNull()?.message)
    assertEquals(folder, getPersistedFile(folder.id))
  }

  @Test
  fun removeItemFromGroup_returnsFailureWhenBatchCommitFails() = runBlocking {
    val itemId = "item-${UUID.randomUUID()}"
    val groupId = "group-${UUID.randomUUID()}"
    val file =
        JDRFile(
            id = itemId,
            sharedGroupsIds = listOf(groupId),
            placements = mapOf(groupId to Placement(folderId = groupId)),
        )
    val snapshotMock = mockk<DocumentSnapshot>()
    val batchMock = mockk<WriteBatch>()
    val database = mockedDatabaseReading(itemId, Tasks.forResult(snapshotMock))
    every { snapshotMock.exists() } returns true
    every { snapshotMock.toObject(JDRFile::class.java) } returns file
    every { database.firestore.batch() } returns batchMock
    every { batchMock.update(any(), any()) } returns batchMock
    every { batchMock.commit() } returns
        Tasks.forException(IllegalStateException("batch commit failed"))

    val result =
        WorkspaceRepositoryFirestore(database.firestore).removeItemFromGroup(itemId, groupId)

    assertTrue(result.isFailure)
    assertEquals(IllegalStateException::class.java, result.exceptionOrNull()?.javaClass)
    assertEquals("batch commit failed", result.exceptionOrNull()?.message)
    verify(exactly = 1) { batchMock.update(database.document, any()) }
    verify(exactly = 1) { batchMock.commit() }
    confirmVerified(batchMock)
  }

  @Test
  fun removeItemFromGroup_removesAFolderWithAllContentOfTheSameOwner() = runBlocking {
    persistFiles(
        groupRootOf("group"),
        inGroup("folder", "group", "group", DocumentType.FOLDER),
        inGroup("sub", "group", "folder", DocumentType.FOLDER),
        inGroup("deep", "group", "sub"),
        inGroup("other", "group", "group"),
    )

    val result = unshare("folder")

    assertTrue(result.isSuccess)
    listOf("folder", "sub", "deep").forEach { assertFalse(it, isInGroup(it)) }
    assertTrue(isInGroup("other"))
  }

  @Test
  fun removeItemFromGroup_neverDeletesAndKeepsOtherGroupsAndFields() = runBlocking {
    val file =
        JDRFile(
            id = "file",
            name = "Notes",
            ownerId = "A",
            content = "keep me",
            personalParentId = "personal-folder",
            sharedGroupsIds = listOf("group", "other"),
            placements = mapOf("group" to Placement("group"), "other" to Placement("other")),
        )
    persistFiles(groupRootOf("group"), file)

    val result = unshare("file")

    assertTrue(result.isSuccess)
    assertEquals(
        file.copy(
            sharedGroupsIds = listOf("other"),
            placements = mapOf("other" to Placement("other")),
        ),
        getPersistedFile("file"),
    )
  }

  @Test
  fun removeItemFromGroup_reattachesItemsOfOthersToTheGroupRoot() = runBlocking {
    persistFiles(
        groupRootOf("group"),
        inGroup("folder", "group", "group", DocumentType.FOLDER),
        inGroup("theirs", "group", "folder", ownerId = "B"),
    )

    val result = unshare("folder")

    assertTrue(result.isSuccess)
    assertFalse(isInGroup("folder"))
    assertEquals(Placement("group"), placementOf("theirs"))
    assertTrue(isInGroup("theirs"))
  }

  @Test
  fun removeItemFromGroup_reattachesItemsOfOthersToTheParentOfTheFolder() = runBlocking {
    persistFiles(
        groupRootOf("group"),
        inGroup("parent", "group", "group", DocumentType.FOLDER, ownerId = "B"),
        inGroup("folder", "group", "parent", DocumentType.FOLDER),
        inGroup("theirs", "group", "folder", ownerId = "B"),
    )

    val result = unshare("folder")

    assertTrue(result.isSuccess)
    assertEquals(Placement("parent"), placementOf("theirs"))
    assertTrue(isInGroup("parent"))
  }

  @Test
  fun removeItemFromGroup_keepsTheContentOfAFolderOfAnotherOwnerInPlace() = runBlocking {
    persistFiles(
        groupRootOf("group"),
        inGroup("folder", "group", "group", DocumentType.FOLDER),
        inGroup("theirs", "group", "folder", DocumentType.FOLDER, ownerId = "B"),
        inGroup("mine", "group", "theirs"),
    )

    val result = unshare("folder")

    assertTrue(result.isSuccess)
    assertEquals(Placement("group"), placementOf("theirs"))
    assertEquals(Placement("theirs"), placementOf("mine"))
  }

  @Test
  fun removeItemFromGroup_hidesReattachedItemsWhenTheParentIsHidden() = runBlocking {
    persistFiles(
        groupRootOf("group"),
        inGroup("parent", "group", "group", DocumentType.FOLDER, isHidden = true),
        inGroup("folder", "group", "parent", DocumentType.FOLDER, isHidden = true),
        inGroup("theirs", "group", "folder", ownerId = "B"),
    )

    val result = unshare("folder")

    assertTrue(result.isSuccess)
    assertEquals(Placement("parent", true), placementOf("theirs"))
  }

  @Test
  fun removeItemFromGroup_neverRevealsAReattachedItem() = runBlocking {
    persistFiles(
        groupRootOf("group"),
        inGroup("folder", "group", "group", DocumentType.FOLDER),
        inGroup("theirs", "group", "folder", ownerId = "B", isHidden = true),
    )

    val result = unshare("folder")

    assertTrue(result.isSuccess)
    assertEquals(Placement("group", true), placementOf("theirs"))
  }

  @Test
  fun removeItemFromGroup_refusesWhenTheCascadeIsTooBigForOneBatch() = runBlocking {
    persistFiles(groupRootOf("group"), inGroup("folder", "group", "group", DocumentType.FOLDER))
    val repositorySpy = spyk(WorkspaceRepositoryFirestore(firestore))
    val children = (1..500).map { inGroup("child-$it", "group", "folder", ownerId = "B") }
    coEvery { repositorySpy.fetchAllGroupFiles("group") } returns children

    val result =
        removeItemFromGroupAndPumpMainLooper("folder", "group", targetRepository = repositorySpy)

    assertFailureWith(
        result,
        WorkspaceException::class.java,
        WorkspaceError.UPDATE_TOO_LARGE.name,
    )
    assertTrue(isInGroup("folder"))
  }

  @Test
  fun removeItemFromGroup_refusesToRemoveGroupRoot() = runBlocking {
    val groupId = "group-${UUID.randomUUID()}"
    val groupRoot =
        JDRFile(
            id = groupId,
            sharedGroupsIds = listOf(groupId),
            type = DocumentType.GROUP_ROOT,
        )
    persistFiles(groupRoot)
    FirebaseEmulatorTestUtils.writeUserGroupIdsBypassingRules(firestore, USER_ID, groupId)

    val result = removeItemFromGroupAndPumpMainLooper(groupRoot.id, groupId)

    assertTrue(result.isFailure)
    assertEquals(
        WorkspaceError.CANNOT_REMOVE_GROUP_ROOT,
        (result.exceptionOrNull() as WorkspaceException).error,
    )
    assertEquals(groupRoot, getPersistedFile(groupRoot.id))
  }

  @Test
  fun addItemToGroup_addsTheItemAtTheGroupRoot() = runBlocking {
    val file = JDRFile(id = "file", name = "Goblin", ownerId = "A", content = "hp: 7")
    persistFiles(groupRootOf("group"), file)

    val result =
        runAndPumpMainLooper("addItemToGroup") {
          repository.addItemToGroup("file", "group", "group")
        }

    assertTrue(result.isSuccess)
    assertEquals(
        file.copy(
            sharedGroupsIds = listOf("group"),
            placements = mapOf("group" to Placement("group")),
        ),
        getPersistedFile("file"),
    )
  }

  @Test
  fun addItemToGroup_addsInASubfolderAndKeepsTheItemsOtherGroups() = runBlocking {
    val folder = inGroup("folder", "group", "group", DocumentType.FOLDER)
    val file = inGroup("file", "other-group", "other-group")
    persistFiles(groupRootOf("group"), folder, file)

    val result =
        runAndPumpMainLooper("addItemToGroup") {
          repository.addItemToGroup("file", "group", "folder")
        }

    assertTrue(result.isSuccess)
    assertEquals(
        file.copy(
            sharedGroupsIds = listOf("other-group", "group"),
            placements = file.placements + ("group" to Placement("folder")),
        ),
        getPersistedFile("file"),
    )
  }

  @Test
  fun addItemToGroup_canAddTheItemHidden() = runBlocking {
    val file = JDRFile(id = "file", ownerId = "A")
    persistFiles(groupRootOf("group"), file)

    val result =
        runAndPumpMainLooper("addItemToGroup") {
          repository.addItemToGroup("file", "group", "group", isHidden = true)
        }

    assertTrue(result.isSuccess)
    assertEquals(Placement("group", true), getPersistedFile("file")?.placements?.get("group"))
  }

  @Test
  fun addItemToGroup_hidesTheItemWhenTheFolderIsHidden() = runBlocking {
    val hiddenFolder = inGroup("folder", "group", "group", DocumentType.FOLDER, isHidden = true)
    val file = JDRFile(id = "file", ownerId = "A")
    persistFiles(groupRootOf("group"), hiddenFolder, file)

    val result =
        runAndPumpMainLooper("addItemToGroup") {
          repository.addItemToGroup("file", "group", "folder", isHidden = false)
        }

    assertTrue(result.isSuccess)
    assertEquals(Placement("folder", true), getPersistedFile("file")?.placements?.get("group"))
  }

  @Test
  fun addItemToGroup_addsAFolderWithoutItsContent() = runBlocking {
    val folder = JDRFile(id = "folder", ownerId = "A", type = DocumentType.FOLDER)
    val child = JDRFile(id = "child", ownerId = "A", personalParentId = "folder")
    persistFiles(groupRootOf("group"), folder, child)

    val result =
        runAndPumpMainLooper("addItemToGroup") {
          repository.addItemToGroup("folder", "group", "group")
        }

    assertTrue(result.isSuccess)
    assertEquals(listOf("group"), getPersistedFile("folder")?.sharedGroupsIds)
    assertEquals(child, getPersistedFile("child"))
  }

  @Test
  fun addItemToGroup_refusesAnItemAlreadyInTheGroup() = runBlocking {
    val file = inGroup("file", "group", "group")
    persistFiles(groupRootOf("group"), file)

    val result =
        runAndPumpMainLooper("addItemToGroup") {
          repository.addItemToGroup("file", "group", "group")
        }

    assertFailureWith(
        result,
        WorkspaceException::class.java,
        WorkspaceError.ALREADY_SHARED.name,
    )
    assertEquals(file, getPersistedFile("file"))
  }

  /**
   * Simulates a concurrent request: the read made before the transaction still sees the item as not
   * shared, but the stored item is already in the group. The check inside the transaction must
   * catch it, and nothing must be written.
   */
  @Test
  fun addItemToGroup_refusesAnItemAddedByAConcurrentRequest() = runBlocking {
    val folder1 = inGroup("folder1", "group", "group", DocumentType.FOLDER)
    val folder2 = inGroup("folder2", "group", "group", DocumentType.FOLDER)
    val sharedFile = inGroup("file", "group", "folder1")
    val staleFile = JDRFile(id = "file", ownerId = "A")
    persistFiles(groupRootOf("group"), folder1, folder2, sharedFile)
    val repositorySpy = spyk(WorkspaceRepositoryFirestore(firestore))
    coEvery { repositorySpy.getFile("file") } returns Result.success(staleFile)

    val result =
        runAndPumpMainLooper("addItemToGroup") {
          repositorySpy.addItemToGroup("file", "group", "folder2")
        }

    assertFailureWith(
        result,
        WorkspaceException::class.java,
        WorkspaceError.ALREADY_SHARED.name,
    )
    assertEquals(sharedFile, getPersistedFile("file"))
  }

  @Test
  fun addItemToGroup_refusesADestinationThatIsNotAFolder() = runBlocking {
    val notAFolder = inGroup("text", "group", "group")
    val file = JDRFile(id = "file", ownerId = "A")
    persistFiles(groupRootOf("group"), notAFolder, file)

    val result =
        runAndPumpMainLooper("addItemToGroup") {
          repository.addItemToGroup("file", "group", "text")
        }

    assertFailureWith(
        result,
        WorkspaceException::class.java,
        WorkspaceError.DESTINATION_NOT_FOLDER.name,
    )
    assertEquals(file, getPersistedFile("file"))
  }

  @Test
  fun addItemToGroup_refusesADestinationOutsideTheGroup() = runBlocking {
    val foreignFolder = inGroup("folder", "other-group", "other-group", DocumentType.FOLDER)
    val file = JDRFile(id = "file", ownerId = "A")
    persistFiles(groupRootOf("group"), foreignFolder, file)

    val result =
        runAndPumpMainLooper("addItemToGroup") {
          repository.addItemToGroup("file", "group", "folder")
        }

    assertFailureWith(
        result,
        WorkspaceException::class.java,
        WorkspaceError.DESTINATION_WRONG_GROUP.name,
    )
    assertEquals(file, getPersistedFile("file"))
  }

  @Test
  fun addItemToGroup_refusesAGroupRoot() = runBlocking {
    persistFiles(groupRootOf("group"), groupRootOf("other-group"))

    val result =
        runAndPumpMainLooper("addItemToGroup") {
          repository.addItemToGroup("group", "other-group", "other-group")
        }

    assertFailureWith(
        result,
        WorkspaceException::class.java,
        WorkspaceError.CANNOT_ADD_GROUP_ROOT.name,
    )
  }

  @Test
  fun addItemToGroup_failsWhenTheItemDoesNotExist() = runBlocking {
    persistFiles(groupRootOf("group"))

    val result =
        runAndPumpMainLooper("addItemToGroup") {
          repository.addItemToGroup("missing", "group", "group")
        }

    assertFailureWith(result, WorkspaceException::class.java, WorkspaceError.ITEM_MISSING.name)
    assertEquals(listOf("group"), storedIds())
  }

  @Test
  fun addItemToGroup_failsWhenTheDestinationDoesNotExist() = runBlocking {
    val file = JDRFile(id = "file", ownerId = "A")
    persistFiles(groupRootOf("group"), file)

    val result =
        runAndPumpMainLooper("addItemToGroup") {
          repository.addItemToGroup("file", "group", "missing")
        }

    assertFailureWith(
        result,
        WorkspaceException::class.java,
        WorkspaceError.DESTINATION_MISSING.name,
    )
    assertEquals(file, getPersistedFile("file"))
  }

  @Test
  fun addItemToGroup_rejectsBlankIds() = runBlocking {
    assertFailureWith(
        repository.addItemToGroup(" ", "group", "group"),
        WorkspaceException::class.java,
        WorkspaceError.ITEM_ID_REQUIRED.name,
    )
    assertFailureWith(
        repository.addItemToGroup("file", " ", "group"),
        IllegalArgumentException::class.java,
        "Group ID cannot be empty.",
    )
    assertFailureWith(
        repository.addItemToGroup("file", "group", " "),
        IllegalArgumentException::class.java,
        "Folder ID cannot be empty.",
    )
  }

  @Test
  fun addItemToGroup_withContent_addsTheWholePersonalTreeKeepingItsStructure() = runBlocking {
    val folder = JDRFile(id = "folder", ownerId = "A", type = DocumentType.FOLDER)
    val file =
        JDRFile(
            id = "file",
            ownerId = "A",
            personalParentId = "folder",
            sharedGroupsIds = listOf("other-group"),
            placements = mapOf("other-group" to Placement("other-group")),
        )
    val subfolder =
        JDRFile(
            id = "subfolder",
            ownerId = "A",
            personalParentId = "folder",
            type = DocumentType.FOLDER,
        )
    val deepFile = JDRFile(id = "deep", ownerId = "A", personalParentId = "subfolder")
    val unrelated = JDRFile(id = "unrelated", ownerId = "A")
    persistFiles(groupRootOf("group"), folder, file, subfolder, deepFile, unrelated)

    val result =
        runAndPumpMainLooper("addItemToGroup") {
          repository.addItemToGroup("folder", "group", "group", includeContent = true)
        }

    assertTrue(result.isSuccess)
    assertEquals(folder.withPlacement("group", Placement("group")), getPersistedFile("folder"))
    assertEquals(file.withPlacement("group", Placement("folder")), getPersistedFile("file"))
    assertEquals(
        subfolder.withPlacement("group", Placement("folder")),
        getPersistedFile("subfolder"),
    )
    assertEquals(deepFile.withPlacement("group", Placement("subfolder")), getPersistedFile("deep"))
    assertEquals(unrelated, getPersistedFile("unrelated"))
  }

  @Test
  fun addItemToGroup_withContent_keepsItemsAlreadyInTheGroupAndPlacesTheirContentUnderThem() =
      runBlocking {
        val folder = JDRFile(id = "folder", ownerId = "A", type = DocumentType.FOLDER)
        val placed =
            JDRFile(
                    id = "placed",
                    ownerId = "A",
                    personalParentId = "folder",
                    type = DocumentType.FOLDER,
                )
                .withPlacement("group", Placement("group"))
        val inside = JDRFile(id = "inside", ownerId = "A", personalParentId = "placed")
        persistFiles(groupRootOf("group"), folder, placed, inside)

        val result =
            runAndPumpMainLooper("addItemToGroup") {
              repository.addItemToGroup("folder", "group", "group", includeContent = true)
            }

        assertTrue(result.isSuccess)
        assertEquals(placed, getPersistedFile("placed"))
        assertEquals(inside.withPlacement("group", Placement("placed")), getPersistedFile("inside"))
      }

  @Test
  fun addItemToGroup_withContent_hidesEverythingWhenAskedTo() = runBlocking {
    val folder = JDRFile(id = "folder", ownerId = "A", type = DocumentType.FOLDER)
    val file = JDRFile(id = "file", ownerId = "A", personalParentId = "folder")
    persistFiles(groupRootOf("group"), folder, file)

    val result =
        runAndPumpMainLooper("addItemToGroup") {
          repository.addItemToGroup(
              "folder",
              "group",
              "group",
              isHidden = true,
              includeContent = true,
          )
        }

    assertTrue(result.isSuccess)
    assertEquals(Placement("group", true), getPersistedFile("folder")?.placements?.get("group"))
    assertEquals(Placement("folder", true), getPersistedFile("file")?.placements?.get("group"))
  }

  @Test
  fun addItemToGroup_withContent_hidesEverythingWhenTheDestinationIsHidden() = runBlocking {
    val destination = inGroup("destination", "group", "group", DocumentType.FOLDER, isHidden = true)
    val folder = JDRFile(id = "folder", ownerId = "A", type = DocumentType.FOLDER)
    val file = JDRFile(id = "file", ownerId = "A", personalParentId = "folder")
    persistFiles(groupRootOf("group"), destination, folder, file)

    val result =
        runAndPumpMainLooper("addItemToGroup") {
          repository.addItemToGroup("folder", "group", "destination", includeContent = true)
        }

    assertTrue(result.isSuccess)
    assertEquals(
        Placement("destination", true),
        getPersistedFile("folder")?.placements?.get("group"),
    )
    assertEquals(Placement("folder", true), getPersistedFile("file")?.placements?.get("group"))
  }

  @Test
  fun addItemToGroup_withContent_ignoresTheOptionForAFileThatIsNotAFolder() = runBlocking {
    val file = JDRFile(id = "file", ownerId = "A")
    persistFiles(groupRootOf("group"), file)

    val result =
        runAndPumpMainLooper("addItemToGroup") {
          repository.addItemToGroup("file", "group", "group", includeContent = true)
        }

    assertTrue(result.isSuccess)
    assertEquals(file.withPlacement("group", Placement("group")), getPersistedFile("file"))
  }

  @Test
  fun addItemToGroup_withContent_addsAnEmptyFolderAlone() = runBlocking {
    val folder = JDRFile(id = "folder", ownerId = "A", type = DocumentType.FOLDER)
    val sibling = JDRFile(id = "sibling", ownerId = "A")
    persistFiles(groupRootOf("group"), folder, sibling)

    val result =
        runAndPumpMainLooper("addItemToGroup") {
          repository.addItemToGroup("folder", "group", "group", includeContent = true)
        }

    assertTrue(result.isSuccess)
    assertEquals(folder.withPlacement("group", Placement("group")), getPersistedFile("folder"))
    assertEquals(sibling, getPersistedFile("sibling"))
  }

  @Test
  fun addItemToGroup_withContent_refusesToAddMoreItemsThanOneBatchCanWrite() = runBlocking {
    val folder = JDRFile(id = "folder", ownerId = "A", type = DocumentType.FOLDER)
    persistFiles(groupRootOf("group"), folder)
    val repositorySpy = spyk(WorkspaceRepositoryFirestore(firestore))
    val children =
        (1..500).map { JDRFile(id = "child-$it", ownerId = "A", personalParentId = "folder") }
    every { repositorySpy.getPersonalFolderFiles("folder", "A") } returns flowOf(children)

    val result =
        runAndPumpMainLooper("addItemToGroup") {
          repositorySpy.addItemToGroup("folder", "group", "group", includeContent = true)
        }

    assertFailureWith(
        result,
        WorkspaceException::class.java,
        WorkspaceError.ADD_TOO_LARGE.name,
    )
    assertEquals(folder, getPersistedFile("folder"))
  }

  @Test
  fun deleteFile_deletesAFileAndNothingElse() = runBlocking {
    val other = JDRFile(id = "other", ownerId = "A")
    val shared =
        JDRFile(
            id = "file",
            ownerId = "A",
            sharedGroupsIds = listOf("group", "second"),
            placements = mapOf("group" to Placement("group"), "second" to Placement("second")),
        )
    persistFiles(groupRootOf("group"), groupRootOf("second"), shared, other)

    val result = delete("file")

    assertEquals(listOf("file"), result.getOrThrow().map { it.id })
    assertEquals(listOf("group", "other", "second"), storedIds())
    assertEquals(other, getPersistedFile("other"))
  }

  @Test
  fun deleteFile_deletesAFolderAndItsPersonalContentOnly() = runBlocking {
    val unrelated = JDRFile(id = "unrelated", ownerId = "A")
    persistFiles(
        personal("folder", "").copy(type = DocumentType.FOLDER),
        personal("sub", "folder", DocumentType.FOLDER),
        personal("deep", "sub"),
        unrelated,
    )

    val result = delete("folder")

    assertEquals(setOf("folder", "sub", "deep"), result.getOrThrow().map { it.id }.toSet())
    listOf("folder", "sub", "deep").forEach { assertNull(it, getPersistedFile(it)) }
    assertEquals(unrelated, getPersistedFile("unrelated"))
  }

  @Test
  fun deleteFile_reattachesItemsOfOthersToTheGroupRoot() = runBlocking {
    persistFiles(
        groupRootOf("group"),
        inGroup("folder", "group", "group", DocumentType.FOLDER),
        inGroup("theirs", "group", "folder", ownerId = "B"),
    )

    val result = delete("folder")

    assertTrue(result.isSuccess)
    assertNull(getPersistedFile("folder"))
    assertEquals(Placement("group"), placementOf("theirs"))
    assertTrue(isInGroup("theirs"))
  }

  @Test
  fun deleteFile_reattachesAnItemOfTheOwnerThatIsOnlyUnderTheFolderInTheGroup() = runBlocking {
    persistFiles(
        groupRootOf("group"),
        inGroup("folder", "group", "group", DocumentType.FOLDER),
        inGroup("groupOnly", "group", "folder"),
    )

    val result = delete("folder")

    assertTrue(result.isSuccess)
    assertNull(getPersistedFile("folder"))
    assertEquals("A", getPersistedFile("groupOnly")?.ownerId)
    assertEquals(Placement("group"), placementOf("groupOnly"))
    assertTrue(isInGroup("groupOnly"))
  }

  @Test
  fun deleteFile_leavesEveryGroupTheFolderIsIn() = runBlocking {
    val folder =
        inGroup("folder", "group", "group", DocumentType.FOLDER)
            .copy(
                sharedGroupsIds = listOf("group", "other"),
                placements = mapOf("group" to Placement("group"), "other" to Placement("other")),
            )
    persistFiles(
        groupRootOf("group"),
        groupRootOf("other"),
        folder,
        inGroup("theirs", "group", "folder", ownerId = "B"),
        inGroup("theirsOther", "other", "folder", ownerId = "B"),
    )

    val result = delete("folder")

    assertTrue(result.isSuccess)
    assertNull(getPersistedFile("folder"))
    assertEquals(Placement("group"), placementOf("theirs", "group"))
    assertEquals(Placement("other"), placementOf("theirsOther", "other"))
  }

  @Test
  fun deleteFile_hidesReattachedItemsWhenTheParentIsHidden() = runBlocking {
    persistFiles(
        groupRootOf("group"),
        inGroup("parent", "group", "group", DocumentType.FOLDER, isHidden = true, ownerId = "B"),
        inGroup("folder", "group", "parent", DocumentType.FOLDER, isHidden = true),
        inGroup("theirs", "group", "folder", ownerId = "B"),
    )

    val result = delete("folder")

    assertTrue(result.isSuccess)
    assertEquals(Placement("parent", true), placementOf("theirs"))
  }

  @Test
  fun deleteFile_refusesToDeleteAGroupRoot() = runBlocking {
    persistFiles(groupRootOf("group"))

    val result = delete("group")

    assertFailureWith(
        result,
        WorkspaceException::class.java,
        WorkspaceError.CANNOT_DELETE_GROUP_ROOT.name,
    )
    assertEquals(groupRootOf("group"), getPersistedFile("group"))
  }

  @Test
  fun deleteFile_failsWhenTheFileDoesNotExist() = runBlocking {
    persistFiles(groupRootOf("group"))

    val result = delete("missing")

    assertFailureWith(result, WorkspaceException::class.java, WorkspaceError.ITEM_MISSING.name)
    assertEquals(listOf("group"), storedIds())
  }

  @Test
  fun deleteFile_refusesWhenTheCascadeIsTooBigForOneBatch() = runBlocking {
    persistFiles(groupRootOf("group"), inGroup("folder", "group", "group", DocumentType.FOLDER))
    val repositorySpy = spyk(WorkspaceRepositoryFirestore(firestore))
    val children = (1..500).map { inGroup("child-$it", "group", "folder", ownerId = "B") }
    coEvery { repositorySpy.fetchAllGroupFiles("group") } returns children

    val result = delete("folder", repositorySpy)

    assertFailureWith(
        result,
        WorkspaceException::class.java,
        WorkspaceError.DELETE_TOO_LARGE.name,
    )
    assertTrue(isInGroup("folder"))
  }

  // ---- deleteFile, the Personal Space delete of issue #215: A deletes, B is another member.

  /** Ids of every stored document, so a test sees exactly what the delete left. */
  private suspend fun storedIds() =
      FirebaseEmulatorTestUtils.documentIdsBypassingRules(firestore, "documents")

  /** [file], placed in the personal folder [parent] of its owner too. */
  private fun underPersonal(file: JDRFile, parent: String) = file.copy(personalParentId = parent)

  /**
   * Stores the tree the "moves … up" tests delete from, with [content]: in "group", A's folder
   * "campaign" holds A's folder "folder", the one deleted, which is also in A's "campaign" in A's
   * Personal Space.
   */
  private suspend fun persistCampaignWithFolder(vararg content: JDRFile) =
      persistFiles(
          groupRootOf("group"),
          inGroup("campaign", "group", "group", DocumentType.FOLDER),
          underPersonal(inGroup("folder", "group", "campaign", DocumentType.FOLDER), "campaign"),
          *content,
      )

  @Test
  fun deleteFile_deletesAnEmptyFolder() = runBlocking {
    persistFiles(personal("folder", "", DocumentType.FOLDER))

    val result = delete("folder")

    assertTrue(result.isSuccess)
    assertEquals(emptyList<String>(), storedIds())
  }

  @Test
  fun deleteFile_deletesASharedNestedFolderOwnedOnlyByTheOwnerWithAllItsContent() = runBlocking {
    persistFiles(
        groupRootOf("group"),
        inGroup("folder", "group", "group", DocumentType.FOLDER),
        underPersonal(inGroup("sub", "group", "folder", DocumentType.FOLDER), "folder"),
        underPersonal(inGroup("deep", "group", "sub"), "sub"),
        underPersonal(inGroup("note", "group", "folder"), "folder"),
    )

    val result = delete("folder")

    assertTrue(result.isSuccess)
    assertEquals(listOf("group"), storedIds())
  }

  /**
   * Regression test: `mine` is read with the personal tree, so it is cached when the group's
   * content is read. A listener's first, cache-only value then lacked `theirs`.
   */
  @Test
  fun deleteFile_movesTheFilesOfAnotherMemberUpToTheParentOfTheDeletedFolder() = runBlocking {
    val theirs = inGroup("theirs", "group", "folder", ownerId = "B")
    persistCampaignWithFolder(underPersonal(inGroup("mine", "group", "folder"), "folder"), theirs)

    val result = delete("folder")

    // Only A's items are reported deleted: B's file is moved, not deleted.
    assertEquals(setOf("folder", "mine"), result.getOrThrow().map { it.id }.toSet())
    assertEquals(listOf("campaign", "group", "theirs"), storedIds())
    assertEquals(
        theirs.copy(placements = mapOf("group" to Placement("campaign"))),
        getPersistedFile("theirs"),
    )
  }

  @Test
  fun deleteFile_movesAFileOfAnotherMemberInADeletedSubfolderToTheNearestSurvivingAncestor() =
      runBlocking {
        persistCampaignWithFolder(
            underPersonal(inGroup("sub", "group", "folder", DocumentType.FOLDER), "folder"),
            inGroup("theirs", "group", "sub", ownerId = "B"),
        )

        val result = delete("folder")

        assertTrue(result.isSuccess)
        assertEquals(listOf("campaign", "group", "theirs"), storedIds())
        assertEquals(Placement("campaign"), placementOf("theirs"))
        assertTrue(isInGroup("theirs"))
      }

  @Test
  fun deleteFile_movesAFolderOfAnotherMemberUpWithItsContentIntact() = runBlocking {
    val coin = inGroup("coin", "group", "loot", ownerId = "B")
    persistCampaignWithFolder(
        inGroup("loot", "group", "folder", DocumentType.FOLDER, ownerId = "B"),
        coin,
    )

    val result = delete("folder")

    assertTrue(result.isSuccess)
    assertEquals(listOf("campaign", "coin", "group", "loot"), storedIds())
    assertEquals(Placement("campaign"), placementOf("loot"))
    assertEquals(coin, getPersistedFile("coin"))
  }

  @Test
  fun setItemHidden_hidesAFile() = runBlocking {
    val file = inGroup("file", "group", "group")
    persistFiles(groupRootOf("group"), file)

    val result =
        runAndPumpMainLooper("setItemHidden") { repository.setItemHidden("file", "group", true) }

    assertTrue(result.isSuccess)
    assertEquals(hiddenIn(file, "group"), getPersistedFile("file"))
  }

  @Test
  fun setItemHidden_hidesEverythingInsideAFolder() = runBlocking {
    val folder = inGroup("folder", "group", "group", DocumentType.FOLDER)
    val nested = inGroup("nested", "group", "folder", DocumentType.FOLDER)
    val deep = inGroup("deep", "group", "nested")
    val child = inGroup("child", "group", "folder")
    val sibling = inGroup("sibling", "group", "group")
    persistFiles(groupRootOf("group"), folder, nested, deep, child, sibling)

    val result =
        runAndPumpMainLooper("setItemHidden") { repository.setItemHidden("folder", "group", true) }

    assertTrue(result.isSuccess)
    listOf(folder, nested, deep, child).forEach {
      assertEquals(hiddenIn(it, "group"), getPersistedFile(it.id))
    }
    assertEquals(sibling, getPersistedFile("sibling"))
  }

  @Test
  fun setItemHidden_doesNotChangeTheItemsOtherGroups() = runBlocking {
    val file =
        inGroup("file", "group", "group")
            .copy(
                sharedGroupsIds = listOf("group", "other-group"),
                placements =
                    mapOf(
                        "group" to Placement("group"),
                        "other-group" to Placement("other-group"),
                    ),
            )
    persistFiles(groupRootOf("group"), file)

    val result =
        runAndPumpMainLooper("setItemHidden") { repository.setItemHidden("file", "group", true) }

    assertTrue(result.isSuccess)
    assertEquals(
        file.withPlacement("group", Placement("group", true)),
        getPersistedFile(fileId = "file"),
    )
  }

  @Test
  fun setItemHidden_revealsOnlyTheItemAndNotItsContent() = runBlocking {
    val folder = inGroup("folder", "group", "group", DocumentType.FOLDER, isHidden = true)
    val child = inGroup("child", "group", "folder", isHidden = true)
    persistFiles(groupRootOf("group"), folder, child)

    val result =
        runAndPumpMainLooper("setItemHidden") { repository.setItemHidden("folder", "group", false) }

    assertTrue(result.isSuccess)
    assertEquals(Placement("group", false), getPersistedFile("folder")?.placements?.get("group"))
    assertEquals(child, getPersistedFile("child"))
  }

  @Test
  fun setItemHidden_refusesToRevealAnItemInAHiddenFolder() = runBlocking {
    val folder = inGroup("folder", "group", "group", DocumentType.FOLDER, isHidden = true)
    val child = inGroup("child", "group", "folder", isHidden = true)
    persistFiles(groupRootOf("group"), folder, child)

    val result =
        runAndPumpMainLooper("setItemHidden") { repository.setItemHidden("child", "group", false) }

    assertFailureWith(result, WorkspaceException::class.java, WorkspaceError.PARENT_HIDDEN.name)
    assertEquals(child, getPersistedFile("child"))
  }

  @Test
  fun setItemHidden_doesNothingWhenAlreadyInTheRequestedState() = runBlocking {
    val file = inGroup("file", "group", "group")
    persistFiles(groupRootOf("group"), file)

    val result =
        runAndPumpMainLooper("setItemHidden") { repository.setItemHidden("file", "group", false) }

    assertTrue(result.isSuccess)
    assertEquals(file, getPersistedFile("file"))
  }

  @Test
  fun setItemHidden_refusesAnItemThatIsNotInTheGroup() = runBlocking {
    val file = JDRFile(id = "file", ownerId = "A")
    persistFiles(groupRootOf("group"), file)

    val result =
        runAndPumpMainLooper("setItemHidden") { repository.setItemHidden("file", "group", true) }

    assertFailureWith(
        result,
        WorkspaceException::class.java,
        WorkspaceError.NO_GROUP_PLACEMENT.name,
    )
  }

  @Test
  fun setItemHidden_refusesAGroupRoot() = runBlocking {
    persistFiles(groupRootOf("group"))

    val result =
        runAndPumpMainLooper("setItemHidden") { repository.setItemHidden("group", "group", true) }

    assertFailureWith(
        result,
        WorkspaceException::class.java,
        WorkspaceError.CANNOT_HIDE_GROUP_ROOT.name,
    )
  }

  @Test
  fun setItemHidden_failsWhenTheItemDoesNotExist() = runBlocking {
    persistFiles(groupRootOf("group"))

    val result =
        runAndPumpMainLooper("setItemHidden") {
          repository.setItemHidden("missing", "group", true)
        }

    assertFailureWith(result, WorkspaceException::class.java, WorkspaceError.ITEM_MISSING.name)
    assertEquals(listOf("group"), storedIds())
  }

  @Test
  fun setItemHidden_refusesToRevealAnItemWhoseFolderDoesNotExist() = runBlocking {
    val orphan = inGroup("orphan", "group", "missing", isHidden = true)
    persistFiles(groupRootOf("group"), orphan)

    val result =
        runAndPumpMainLooper("setItemHidden") {
          repository.setItemHidden("orphan", "group", false)
        }

    assertFailureWith(
        result,
        WorkspaceException::class.java,
        WorkspaceError.PLACEMENT_MISSING.name,
    )
    assertEquals(orphan, getPersistedFile("orphan"))
  }

  @Test
  fun setItemHidden_revealsAnItemInAVisibleFolder() = runBlocking {
    val folder = inGroup("folder", "group", "group", DocumentType.FOLDER)
    val child = inGroup("child", "group", "folder", isHidden = true)
    persistFiles(groupRootOf("group"), folder, child)

    val result =
        runAndPumpMainLooper("setItemHidden") { repository.setItemHidden("child", "group", false) }

    assertTrue(result.isSuccess)
    assertEquals(Placement("folder", false), placementOf("child"))
    assertEquals(folder, getPersistedFile("folder"))
  }

  @Test
  fun setItemHidden_refusesToHideMoreItemsThanOneBatchCanWrite() = runBlocking {
    val folder = inGroup("folder", "group", "group", DocumentType.FOLDER)
    persistFiles(groupRootOf("group"), folder)
    val children = (1..500).map { inGroup("child-$it", "group", "folder") }
    // Write the children to the emulator so the direct query in setItemHidden finds them.
    persistFiles(*children.toTypedArray())

    val result =
        runAndPumpMainLooper("setItemHidden") { repository.setItemHidden("folder", "group", true) }

    assertFailureWith(
        result,
        WorkspaceException::class.java,
        WorkspaceError.UPDATE_TOO_LARGE.name,
    )
    assertEquals(folder, getPersistedFile("folder"))
  }

  /**
   * Simulates a file added to a folder while it was being hidden: the folder is hidden but the file
   * is still visible. The second pass must hide it, and only what is below the folder.
   */
  @Test
  fun hideLateAdditions_hidesAFileLeftVisibleInAHiddenFolder() = runBlocking {
    val folder = inGroup("folder", "group", "group", DocumentType.FOLDER, isHidden = true)
    val late = inGroup("late", "group", "folder")
    val alreadyHidden = inGroup("hidden", "group", "folder", isHidden = true)
    val sibling = inGroup("sibling", "group", "group")
    persistFiles(groupRootOf("group"), folder, late, alreadyHidden, sibling)
    val firestoreRepository = WorkspaceRepositoryFirestore(firestore)

    runAndPumpMainLooper("hideLateAdditions") {
      firestoreRepository.hideLateAdditions(folder, "group")
    }

    assertEquals(hiddenIn(late, "group"), getPersistedFile("late"))
    assertEquals(alreadyHidden, getPersistedFile("hidden"))
    assertEquals(sibling, getPersistedFile("sibling"))
  }

  /** If the second pass fails, the folder is already hidden: the error must say so. */
  @Test
  fun setItemHidden_explainsWhenTheSecondPassFailsAfterTheFolderIsHidden() = runBlocking {
    val folder = inGroup("folder", "group", "group", DocumentType.FOLDER)
    persistFiles(groupRootOf("group"), folder)
    val repositorySpy = spyk(WorkspaceRepositoryFirestore(firestore))
    coEvery { repositorySpy.hideLateAdditions(any(), any()) } throws
        IllegalStateException("late pass failed")

    val result =
        runAndPumpMainLooper("setItemHidden") {
          repositorySpy.setItemHidden("folder", "group", true)
        }

    assertFailureWith(
        result,
        WorkspaceException::class.java,
        WorkspaceError.HIDE_INCOMPLETE.name,
    )
    assertEquals(hiddenIn(folder, "group"), getPersistedFile("folder"))
  }

  @Test
  fun setItemHidden_rejectsBlankIds() = runBlocking {
    assertFailureWith(
        repository.setItemHidden(" ", "group", true),
        WorkspaceException::class.java,
        WorkspaceError.ITEM_ID_REQUIRED.name,
    )
    assertFailureWith(
        repository.setItemHidden("file", " ", true),
        IllegalArgumentException::class.java,
        "Group ID cannot be empty.",
    )
  }

  /** Tests the creation of a new uid and verifies that it not empty and unique */
  @Test
  fun testGetNewUid() {
    val uid1 = repository.getNewUid()
    val uid2 = repository.getNewUid()

    assertTrue("Generated UID should not be empty", uid1.isNotEmpty())
    assertNotEquals("Generated UIDs should be unique", uid1, uid2)
  }

  /**
   * Tests the creation of a new document and verifies that it can be retrieved successfully with
   * all its data intact.
   */
  @Test
  fun testCreateAndGetFile() {
    runBlocking {
      val fileId = UUID.randomUUID().toString()
      val file =
          JDRFile(
              id = fileId,
              name = "Test File",
              ownerId = "A",
              type = DocumentType.TEXT,
              content = "Hello World",
          )

      val createResult = repository.createFile(file)
      assertTrue("createFile should succeed", createResult.isSuccess)

      val getResult = repository.getFile(fileId)
      assertTrue("getFile should succeed", getResult.isSuccess)
      assertEquals("Fetched file should match created file", file, getResult.getOrNull())
    }
  }

  /**
   * Verifies that creating a file with invalid arguments (e.g. empty ID) is correctly caught and
   * returned as a failure, avoiding a hard crash.
   */
  @Test
  fun testCreateFile_Exception() {
    runBlocking {
      // Empty ID throws IllegalArgumentException in Firebase
      val invalidFile = JDRFile(id = "", name = "Invalid")
      val result = repository.createFile(invalidFile)
      assertEquals(IllegalArgumentException::class.java, result.exceptionOrNull()?.javaClass)
    }
  }

  /** Tests updating an existing document and verifies the changes are persisted in the database. */
  @Test
  fun testUpdateFile() {
    runBlocking {
      val fileId = UUID.randomUUID().toString()
      val file = JDRFile(id = fileId, name = "Original", ownerId = "A")
      repository.createFile(file)

      val updatedFile = file.copy(name = "Updated", content = "New Content")
      val updateResult = repository.updateFile(updatedFile.toEdit())
      assertTrue("updateFile should succeed", updateResult.isSuccess)

      val getResult = repository.getFile(fileId)
      assertEquals("File name should be updated", "Updated", getResult.getOrNull()?.name)
      assertEquals("File content should be updated", "New Content", getResult.getOrNull()?.content)
    }
  }

  /** An edit made from an older snapshot must not undo a share made in the meantime. */
  @Test
  fun updateFile_doesNotOverwriteGroupPlacements() {
    runBlocking {
      val groupId = "group-${UUID.randomUUID()}"
      val file = JDRFile(id = UUID.randomUUID().toString(), name = "Original", ownerId = "A")
      persistFiles(file)
      // The file is shared after the editor loaded its snapshot (which has no placement).
      val shared = file.withPlacement(groupId, Placement(folderId = groupId))
      persistFiles(shared)

      val result =
          repository.updateFile(file.copy(name = "Edited", content = "New content").toEdit())

      assertTrue(result.isSuccess)
      assertEquals(
          shared.copy(name = "Edited", content = "New content"),
          getPersistedFile(file.id),
      )
    }
  }

  /** An edit from a stale snapshot changes name and content, and nothing else in the document. */
  @Test
  fun updateFile_changesOnlyNameAndContent() {
    runBlocking {
      val stored =
          JDRFile(
              id = "file",
              name = "Original",
              ownerId = "A",
              content = "old",
              personalParentId = "folder",
              sharedGroupsIds = listOf("group"),
              placements = mapOf("group" to Placement("group", isHidden = true)),
          )
      persistFiles(stored)
      val stale =
          stored.copy(
              name = "Edited",
              content = "new",
              ownerId = "someone-else",
              personalParentId = "old-folder",
              sharedGroupsIds = emptyList(),
              placements = emptyMap(),
          )

      val result = repository.updateFile(stale.toEdit())

      assertTrue(result.isSuccess)
      assertEquals(stored.copy(name = "Edited", content = "new"), getPersistedFile("file"))
    }
  }

  /**
   * Verifies that updating a file that doesn't exist explicitly returns a failure rather than
   * upserting an accidental phantom file.
   */
  @Test
  fun testUpdateFile_NotFound() {
    runBlocking {
      val fileId = "non_existent_id_for_update"
      val file = JDRFile(id = fileId, name = "Ghost", ownerId = "A")

      val result = repository.updateFile(file.toEdit())
      assertEquals(
          FirebaseFirestoreException.Code.NOT_FOUND,
          (result.exceptionOrNull() as? FirebaseFirestoreException)?.code,
      )
    }
  }

  /** Verifies that updating a file with an invalid ID returns a failure correctly. */
  @Test
  fun testUpdateFile_Exception() {
    runBlocking {
      val invalidFile = JDRFile(id = "", name = "Invalid")
      val result = repository.updateFile(invalidFile.toEdit())
      assertEquals(IllegalArgumentException::class.java, result.exceptionOrNull()?.javaClass)
    }
  }

  /** Ensures that fetching a non-existent document succeeds with null, as the KDoc promises. */
  @Test
  fun testGetFile_NotFound() {
    runBlocking {
      val result = repository.getFile("non_existent_id")
      assertEquals(Result.success(null), result)
    }
  }

  /** Verifies that attempting to fetch a document with an invalid ID is caught properly. */
  @Test
  fun testGetFile_Exception() {
    runBlocking {
      val result = repository.getFile("")
      assertEquals(IllegalArgumentException::class.java, result.exceptionOrNull()?.javaClass)
    }
  }

  /**
   * Tests real-time updates for a single file. Verifies the Flow initially emits the current state
   * of the document.
   */
  @Test
  fun testGetFileFlow() {
    runBlocking {
      val fileId = UUID.randomUUID().toString()
      val file = JDRFile(id = fileId, name = "Flow Test", ownerId = USER_ID)
      repository.createFile(file)

      val emittedFile = repository.getFileFlow(fileId).waitFor { it != null }
      assertEquals("Flow should emit the created file", file, emittedFile)
    }
  }

  /** Ensures that subscribing to a non-existent document emits a null value. */
  @Test
  fun testGetFileFlow_NotFound() {
    runBlocking {
      val fileId = "non_existent_flow_id"
      // Flow should emit null for a non-existent file
      val emittedFile =
          repository.getFileFlow(fileId).waitFor(timeoutMs = DEFAULT_TIMEOUT_MS) { it == null }
      assertNull("Flow should emit null for non-existent file", emittedFile)
    }
  }

  /**
   * Tests real-time synchronization of a document. Ensures that changes made in the database are
   * immediately emitted to subscribers without requiring a manual refresh.
   */
  @Test
  fun testGetFileFlow_Updates() {
    runBlocking {
      val fileId = UUID.randomUUID().toString()
      val file = JDRFile(id = fileId, name = "Initial", ownerId = USER_ID)
      repository.createFile(file)

      val latestName = AtomicReference("")
      val job =
          launch(Dispatchers.Default) {
            repository.getFileFlow(fileId).collect { if (it != null) latestName.set(it.name) }
          }

      FirebaseEmulatorTestUtils.pumpMainLooperUntil { latestName.get() == "Initial" }
      assertEquals("Initial name should be collected", "Initial", latestName.get())

      // Update the file
      repository.updateFile(file.copy(name = "Updated").toEdit())

      FirebaseEmulatorTestUtils.pumpMainLooperUntil { latestName.get() == "Updated" }
      assertEquals("Updated name should be collected", "Updated", latestName.get())

      job.cancel()
    }
  }

  /** Tests retrieving all documents at the root of a user's personal space (no parent folders). */
  @Test
  fun testGetPersonalFolderFiles_Root() {
    runBlocking {
      // Only the owner may list their personal files: the query is made by the signed-in user.
      val ownerId = USER_ID
      val file1 =
          JDRFile(
              id = UUID.randomUUID().toString(),
              ownerId = ownerId,
              name = "File 1",
          )
      val file2 =
          JDRFile(
              id = UUID.randomUUID().toString(),
              ownerId = ownerId,
              name = "File 2",
          )
      val fileOtherOwner =
          JDRFile(
              id = UUID.randomUUID().toString(),
              ownerId = "other",
              name = "Other File",
          )
      val fileWithParent =
          JDRFile(
              id = UUID.randomUUID().toString(),
              ownerId = ownerId,
              name = "Child File",
              personalParentId = "parent1",
          )

      // The query is under test, not the creation: written as stored, bypassing the rules.
      persistFiles(file1, file2, fileOtherOwner, fileWithParent)

      val files =
          repository.getPersonalFolderFiles(PERSONAL_ROOT_ID, ownerId).waitFor { it.size == 2 }

      assertEquals("Should retrieve exactly 2 files for the owner at root", 2, files.size)
      assertTrue(files.contains(file1))
      assertTrue(files.contains(file2))
    }
  }

  /** Ensures that an empty list is emitted if a user has no documents in their personal root. */
  @Test
  fun testGetPersonalFolderFiles_Root_Empty() {
    runBlocking {
      val emptyOwnerId = "A"
      val files =
          repository.getPersonalFolderFiles(PERSONAL_ROOT_ID, emptyOwnerId).waitFor { it.isEmpty() }
      assertTrue("Should retrieve empty list when no root files exist", files.isEmpty())
    }
  }

  /** Tests retrieving all documents at the root of a shared campaign group. */
  @Test
  fun testGetGroupRootFiles() {
    runBlocking {
      val groupId = UUID.randomUUID().toString()
      val file1 =
          JDRFile(
              id = UUID.randomUUID().toString(),
              sharedGroupsIds = listOf(groupId),
              name = "Group File 1",
              placements = mapOf(groupId to Placement(folderId = groupId)),
          )
      val file2 =
          JDRFile(
              id = UUID.randomUUID().toString(),
              sharedGroupsIds = listOf(groupId),
              name = "Group File 2",
              placements = mapOf(groupId to Placement(folderId = groupId)),
          )
      val fileOtherGroup =
          JDRFile(
              id = UUID.randomUUID().toString(),
              sharedGroupsIds = listOf("otherGroup"),
              name = "Other Group File",
              placements = mapOf("otherGroup" to Placement(folderId = "otherGroup")),
          )
      val fileWithParent =
          JDRFile(
              id = UUID.randomUUID().toString(),
              sharedGroupsIds = listOf(groupId),
              name = "Group Child File",
              placements = mapOf(groupId to Placement(folderId = "parent1")),
          )
      val parentFolder =
          JDRFile(
              id = "parent1",
              sharedGroupsIds = listOf(groupId),
              type = DocumentType.FOLDER,
              placements = mapOf(groupId to Placement(folderId = groupId)),
          )

      // The query is under test, not the creation: written as stored, bypassing the rules.
      persistFiles(file1, file2, fileOtherGroup, fileWithParent, parentFolder)
      FirebaseEmulatorTestUtils.writeUserGroupIdsBypassingRules(firestore, USER_ID, groupId)

      val files = repository.getGroupFolderFiles(groupId, groupId).waitFor { it.size == 3 }

      assertEquals("Should retrieve exactly 3 items for the group at root", 3, files.size)
      assertTrue(files.contains(file1))
      assertTrue(files.contains(file2))
      assertTrue(files.contains(parentFolder))
      assertTrue(files.none { it.id == fileWithParent.id })
    }
  }

  /** Ensures that an empty list is emitted if a campaign group has no root documents. */
  @Test
  fun testGetGroupRootFiles_Empty() {
    runBlocking {
      val emptyGroupId = "empty_group_id"
      FirebaseEmulatorTestUtils.writeUserGroupIdsBypassingRules(firestore, USER_ID, emptyGroupId)
      val files =
          repository.getGroupFolderFiles(emptyGroupId, emptyGroupId).waitFor { it.isEmpty() }
      assertTrue("Should retrieve empty list when no group root files exist", files.isEmpty())
    }
  }

  /** Tests retrieving all documents located within a specific folder. */
  @Test
  fun testGetGroupFolderFiles() {
    runBlocking {
      val folderId = UUID.randomUUID().toString()
      val groupId = UUID.randomUUID().toString()
      val file1 =
          JDRFile(
              id = UUID.randomUUID().toString(),
              sharedGroupsIds = listOf(groupId),
              placements = mapOf(groupId to Placement(folderId = folderId)),
              name = "Child File 1",
          )
      val file2 =
          JDRFile(
              id = UUID.randomUUID().toString(),
              sharedGroupsIds = listOf(groupId),
              placements =
                  mapOf(
                      groupId to Placement(folderId = folderId),
                      "otherGroup" to Placement(folderId = "otherFolder"),
                  ),
              name = "Child File 2",
          )
      val fileOtherFolder =
          JDRFile(
              id = UUID.randomUUID().toString(),
              sharedGroupsIds = listOf(groupId),
              placements = mapOf(groupId to Placement(folderId = "otherFolder")),
              name = "Other Folder File",
          )
      val fileRoot =
          JDRFile(
              id = UUID.randomUUID().toString(),
              sharedGroupsIds = listOf(groupId),
              placements = mapOf(groupId to Placement(folderId = groupId)),
              name = "Root File",
          )

      // The query is under test, not the creation: written as stored, bypassing the rules.
      persistFiles(file1, file2, fileOtherFolder, fileRoot)
      FirebaseEmulatorTestUtils.writeUserGroupIdsBypassingRules(firestore, USER_ID, groupId)

      val files = repository.getGroupFolderFiles(folderId, groupId).waitFor { it.size == 2 }

      assertEquals("Should retrieve exactly 2 files for the folder", 2, files.size)
      assertTrue(files.contains(file1))
      assertTrue(files.contains(file2))
    }
  }

  /** Ensures that an empty list is emitted if a folder contains no documents. */
  @Test
  fun testGetGroupFolderFiles_Empty() {
    runBlocking {
      val emptyFolderId = "empty_folder_id"
      val emptyGroupId = "empty_group_id"
      FirebaseEmulatorTestUtils.writeUserGroupIdsBypassingRules(firestore, USER_ID, emptyGroupId)
      val files =
          repository.getGroupFolderFiles(emptyFolderId, emptyGroupId).waitFor { it.isEmpty() }
      assertTrue("Should retrieve empty list when no documents in folder", files.isEmpty())
    }
  }

  /**
   * Tests the reactivity of dynamic lists (shared workspace folders). If a Game Master adds or
   * removes a document from a folder, the interface should instantly update for all players.
   */
  @Test
  fun testGetGroupFolderFiles_Updates() {
    runBlocking {
      val folderId = UUID.randomUUID().toString()
      val groupId = UUID.randomUUID().toString()
      val file1 =
          JDRFile(
              id = UUID.randomUUID().toString(),
              sharedGroupsIds = listOf(groupId),
              placements = mapOf(groupId to Placement(folderId = folderId)),
              name = "File 1",
          )
      // The listener is under test: the files are written as stored, bypassing the rules.
      persistFiles(file1)
      FirebaseEmulatorTestUtils.writeUserGroupIdsBypassingRules(firestore, USER_ID, groupId)

      val latestList = AtomicReference(emptyList<JDRFile>())
      val hasEmitted = AtomicBoolean(false)
      val job =
          launch(Dispatchers.Default) {
            repository.getGroupFolderFiles(folderId, groupId).collect {
              latestList.set(it)
              hasEmitted.set(true)
            }
          }
      FirebaseEmulatorTestUtils.pumpMainLooperUntil {
        hasEmitted.get() && latestList.get().size == 1
      }
      assertEquals("List should have 1 item initially", 1, latestList.get().size)

      // Add another file dynamically
      val file2 =
          JDRFile(
              id = UUID.randomUUID().toString(),
              sharedGroupsIds = listOf(groupId),
              placements = mapOf(groupId to Placement(folderId = folderId)),
              name = "File 2",
          )
      persistFiles(file2)

      FirebaseEmulatorTestUtils.pumpMainLooperUntil { latestList.get().size == 2 }
      assertEquals("List should be updated to 2 items", 2, latestList.get().size)

      // Remove the first file from the folder (written directly: updateFile no longer touches
      // placements)
      persistFiles(file1.copy(sharedGroupsIds = emptyList(), placements = emptyMap()))

      FirebaseEmulatorTestUtils.pumpMainLooperUntil {
        latestList.get().size == 1 && latestList.get().first().id == file2.id
      }
      assertEquals("List should be updated to 1 item after removal", 1, latestList.get().size)
      assertEquals("Remaining file should be File 2", file2.id, latestList.get().first().id)

      job.cancel()
    }
  }

  /**
   * Simulates offline behavior using Cloud Firestore's native cache. Ensures the app can read data
   * gracefully without a network connection.
   */
  @Test
  fun testOfflineBehavior() {
    runBlocking {
      val fileId = UUID.randomUUID().toString()
      val file = JDRFile(id = fileId, name = "Offline Test", ownerId = "A")

      // Ensure network is enabled and file is created online
      firestore.enableNetwork().await()
      repository.createFile(file)

      // Force Robolectric to process any pending cache-write callbacks
      shadowOf(Looper.getMainLooper()).idle()

      // Simulate losing connection
      firestore.disableNetwork().await()

      // Reading while offline should hit the local Firestore cache!
      val getResult = repository.getFile(fileId)
      assertTrue("getFile should succeed from cache while offline", getResult.isSuccess)
      assertEquals("File name should match", "Offline Test", getResult.getOrNull()?.name)

      // When offline, querying a document that was never cached throws an exception
      // (Firebase cannot confirm its non-existence without reaching the server).
      val getNotFoundResult = repository.getFile("non_existent_offline")
      assertEquals(
          FirebaseFirestoreException.Code.UNAVAILABLE,
          (getNotFoundResult.exceptionOrNull() as? FirebaseFirestoreException)?.code,
      )

      // Restore network to leave the instance clean
      firestore.enableNetwork().await()
    }
  }

  /**
   * Tests that if a document is corrupted in Firestore (e.g., incorrect types causing a
   * RuntimeException during deserialization), the application does not crash. Instead, the corrupt
   * document is simply ignored in the emitted list.
   */
  @Test
  fun testDeserializationError_IsCaught() {
    runBlocking {
      val corruptedData =
          hashMapOf(
              "ownerId" to "A",
              "personalParentId" to "",
              "placements" to 12345,
          )
      // The rules refuse a corrupted document: written bypassing them.
      FirebaseEmulatorTestUtils.writeBypassingRules(
          firestore,
          "documents/corrupted_doc",
          corruptedData,
      )

      // Listen to the corrupted folder. The catch block will log the error and ignore the file
      // instead of crashing the entire Flow.
      val files = repository.getPersonalFolderFiles(PERSONAL_ROOT_ID, "A").waitFor { true }

      // Assert the list is empty because the only document was corrupted and thus ignored.
      assertTrue("List should be empty due to parsing failure", files.isEmpty())
    }
  }

  /**
   * Verifies that Kotlin Coroutines' CancellationException is properly rethrown when an active
   * coroutine is canceled. If it were incorrectly swallowed by a generic catch(e: Exception),
   * coroutines would continue executing in the background, causing memory leaks.
   */
  @Test
  fun testCoroutinesCancellation_IsPropagated() {
    runBlocking {
      val file = JDRFile(id = "cancel_test")
      // A write that never completes, so the cancellation always happens during the request.
      val firestoreMock = mockk<FirebaseFirestore>()
      val collectionMock = mockk<CollectionReference>()
      val documentMock = mockk<DocumentReference>()
      every { firestoreMock.collection("documents") } returns collectionMock
      every { collectionMock.document(file.id) } returns documentMock
      every { documentMock.set(file) } returns TaskCompletionSource<Void>().task
      val mockRepository = WorkspaceRepositoryFirestore(firestoreMock)

      // Set if createFile returns after the cancellation instead of rethrowing it.
      val continuedAfterCancel = AtomicBoolean(false)

      // Launch the creation in a separate Job so we can cancel it mid-flight
      val job = launch {
        try {
          mockRepository.createFile(file)
          continuedAfterCancel.set(true)
        } catch (e: CancellationException) {
          // This confirms our 'catch (e: CancellationException) { throw e }' works perfectly
          throw e
        }
      }
      // yield() lets the job start: it calls createFile and suspends on the pending write.
      yield()

      // Cancel the job immediately before Firestore finishes the network call
      job.cancel()
      job.join()

      assertTrue("Job should be successfully cancelled", job.isCancelled)
      // isCancelled is true as soon as cancel() is called: only this proves createFile rethrew.
      assertFalse("createFile must rethrow the cancellation", continuedAfterCancel.get())
    }
  }

  /**
   * Tests that when a user lacks the necessary permissions to read a Firestore document or
   * collection, the Flow correctly closes and surfaces a Permission Denied error to the collector.
   *
   * We use the custom 'waitFor' method to pump Robolectric's main looper and avoid deadlocks. The
   * condition '{ false }' ensures the Flow runs until the permission error is forcefully thrown.
   */
  @Test
  fun testSnapshotListeners_PermissionDenied() = runBlocking {
    val firestoreMock = mockk<FirebaseFirestore>()
    val collectionMock = mockk<CollectionReference>()
    val documentMock = mockk<DocumentReference>()
    val registrationMock = mockk<ListenerRegistration>(relaxed = true)

    every { firestoreMock.collection("documents") } returns collectionMock
    every { collectionMock.document("access_denied_test") } returns documentMock

    every { documentMock.addSnapshotListener(any<EventListener<DocumentSnapshot>>()) } answers
        {
          val listener = firstArg<EventListener<DocumentSnapshot>>()
          listener.onEvent(
              null,
              FirebaseFirestoreException(
                  "Simulated Permission Denied",
                  FirebaseFirestoreException.Code.PERMISSION_DENIED,
              ),
          )
          registrationMock
        }

    val mockRepository = WorkspaceRepositoryFirestore(firestoreMock)

    try {
      mockRepository.getFileFlow("access_denied_test").collect {}
      fail("getFileFlow should have thrown a permission-denied exception")
    } catch (e: FirebaseFirestoreException) {
      assertEquals(
          FirebaseFirestoreException.Code.PERMISSION_DENIED,
          e.code,
      )
    }
  }

  /**
   * Tests that list-based snapshot listeners correctly close the Flow and propagate Permission
   * Denied errors. We use MockK here because Firestore security rules cannot securely target
   * specific list queries without breaking normal behavior.
   */
  @Test
  fun testListListeners_PermissionDenied_WithMockK() = runBlocking {
    // 1. Create the mocks for Firestore components
    val firestoreMock = mockk<FirebaseFirestore>()
    val collectionMock = mockk<CollectionReference>()
    val queryMock = mockk<Query>()
    val registrationMock = mockk<ListenerRegistration>(relaxed = true)

    // 2. Set up the default routing for the documents collection
    every { firestoreMock.collection("documents") } returns collectionMock

    // Mocking the 'getPersonalFolderFiles' query chain for root
    every { collectionMock.whereEqualTo("ownerId", "error_owner_test") } returns queryMock
    every { queryMock.whereEqualTo("personalParentId", "") } returns queryMock

    // Mocking the 'getGroupFolderFiles' query chain
    every { collectionMock.whereArrayContains("sharedGroupsIds", "error_group_test") } returns
        queryMock
    every {
      queryMock.whereEqualTo("placements.error_group_test.folderId", "error_group_test")
    } returns queryMock

    // Mocking the 'getPersonalFolderFiles' query chain
    every { queryMock.whereEqualTo("personalParentId", "error_folder_test") } returns queryMock

    // 3. Intercept 'addSnapshotListener' and instantly trigger a PERMISSION_DENIED error
    every { queryMock.addSnapshotListener(any()) } answers
        {
          val listener = firstArg<EventListener<QuerySnapshot>>()
          listener.onEvent(
              null, // No snapshot
              FirebaseFirestoreException(
                  "Simulated Permission Denied",
                  FirebaseFirestoreException.Code.PERMISSION_DENIED,
              ),
          )
          registrationMock
        }

    // Initialize a separate repository instance injected with our mock
    val mockRepository = WorkspaceRepositoryFirestore(firestoreMock)

    // 4. Assert that getPersonalFolderFiles correctly catches and propagates the error
    try {
      mockRepository.getPersonalFolderFiles(PERSONAL_ROOT_ID, "error_owner_test").collect {}
      fail("getPersonalFolderFiles should have thrown an exception")
    } catch (e: Exception) {
      assertTrue(e.message?.contains("Simulated Permission Denied") == true)
    }

    // 5. Assert that getGroupFolderFiles correctly catches and propagates the error
    try {
      mockRepository.getGroupFolderFiles("error_group_test", "error_group_test").collect {}
      fail("getGroupFolderFiles should have thrown an exception")
    } catch (e: Exception) {
      assertTrue(e.message?.contains("Simulated Permission Denied") == true)
    }

    // 6. Assert that getPersonalFolderFiles correctly catches and propagates the error
    try {
      mockRepository.getPersonalFolderFiles("error_folder_test", "error_owner_test").collect {}
      fail("getPersonalFolderFiles should have thrown an exception")
    } catch (e: Exception) {
      assertTrue(e.message?.contains("Simulated Permission Denied") == true)
    }
  }

  private companion object {
    // The signed-in user: the owner ("A") of the files the tests act on.
    const val USER_ID = "A"
  }
}
