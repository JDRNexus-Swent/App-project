// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.personalSpace

import com.github.se.jdrnexus.utils.FirebaseEmulatorTestUtils
import com.github.se.jdrnexus.utils.FirebaseEmulatorTestUtils.runAndPumpMainLooper
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * One-shot reads of a whole workspace by [WorkspaceRepositoryFirestore]
 * ([WorkspaceRepository.fetchAllPersonalFiles] and [WorkspaceRepository.fetchAllGroupFiles]), used
 * by the document search and the group removal. A listener's first value can come from the local
 * cache alone; these reads must return every document at every depth, even when only some of them
 * are cached.
 *
 * Uses the Firestore emulator with the project security rules; start it with "firebase
 * emulators:exec --only auth,firestore". A failed query, which the emulator cannot produce, is
 * tested with a mocked Firestore.
 */
@RunWith(RobolectricTestRunner::class)
class WorkspaceRepositoryWorkspaceReadsTest {

  private lateinit var repository: WorkspaceRepository
  private lateinit var firestore: FirebaseFirestore

  @Before
  fun setUp() {
    firestore = FirebaseEmulatorTestUtils.signInAs(USER_ID)
    repository = WorkspaceRepositoryFirestore(firestore)
  }

  @After
  fun tearDown() {
    runBlocking { FirebaseEmulatorTestUtils.tearDown(firestore, "documents") }
  }

  private fun personal(id: String, name: String, parent: String, type: DocumentType) =
      JDRFile(id = id, name = name, ownerId = USER_ID, personalParentId = parent, type = type)

  private fun inGroup(id: String, name: String, folderId: String, type: DocumentType) =
      JDRFile(
          id = id,
          name = name,
          ownerId = USER_ID,
          type = type,
          sharedGroupsIds = listOf(GROUP_ID),
          placements = mapOf(GROUP_ID to Placement(folderId = folderId)),
      )

  /** Stores [files] on the server only, bypassing the client and its cache. */
  private suspend fun storeOnServer(vararg files: JDRFile) = files.forEach {
    FirebaseEmulatorTestUtils.writeBypassingRules(firestore, "documents/${it.id}", it)
  }

  /** Reads [file] through the repository, so this device caches it, as opening it would. */
  private suspend fun cache(file: JDRFile) =
      assertEquals(
          file,
          runAndPumpMainLooper("getFile(${file.id})", READ_TIMEOUT_MS) {
            repository.getFile(file.id).getOrThrow()
          },
      )

  @Test
  fun fetchAllPersonalFilesReturnsEveryDocumentOfAPartlyCachedSpaceAtEveryDepth() = runBlocking {
    val folder = personal("quests", "Quests", PERSONAL_ROOT_ID, DocumentType.FOLDER)
    val subfolder = personal("lair", "Lair", folder.id, DocumentType.FOLDER)
    val cachedFile = personal("a-cached", "Dragon lair", folder.id, DocumentType.TEXT)
    val serverOnlyFile = personal("b-server", "Dragon hunt", subfolder.id, DocumentType.CHARACTER)
    storeOnServer(folder, subfolder, cachedFile, serverOnlyFile)
    cache(cachedFile)

    val files =
        runAndPumpMainLooper("fetchAllPersonalFiles", READ_TIMEOUT_MS) {
          repository.fetchAllPersonalFiles(USER_ID)
        }

    assertEquals(listOf(cachedFile, serverOnlyFile, subfolder, folder), files)
  }

  @Test
  fun fetchAllPersonalFilesSkipsGroupRootsAndOtherOwnersFiles() = runBlocking {
    val file = personal("file", "Notes", PERSONAL_ROOT_ID, DocumentType.TEXT)
    val groupRoot = personal("root", "Campaign", PERSONAL_ROOT_ID, DocumentType.GROUP_ROOT)
    val otherOwnersFile =
        personal("other", "Their notes", PERSONAL_ROOT_ID, DocumentType.TEXT)
            .copy(ownerId = OTHER_USER_ID)
    storeOnServer(file, groupRoot, otherOwnersFile)

    val files =
        runAndPumpMainLooper("fetchAllPersonalFiles", READ_TIMEOUT_MS) {
          repository.fetchAllPersonalFiles(USER_ID)
        }

    assertEquals(listOf(file), files)
  }

  @Test
  fun fetchAllPersonalFilesServesTheCachedDocumentsOffline() = runBlocking {
    val folder = personal("quests", "Quests", PERSONAL_ROOT_ID, DocumentType.FOLDER)
    val first = personal("a-first", "Dragon lair", folder.id, DocumentType.TEXT)
    val second = personal("b-second", "Dragon hunt", folder.id, DocumentType.TEXT)
    storeOnServer(folder, first, second)
    runAndPumpMainLooper("fetch online", READ_TIMEOUT_MS) {
      repository.fetchAllPersonalFiles(USER_ID)
    }
    runAndPumpMainLooper("disableNetwork", READ_TIMEOUT_MS) { firestore.disableNetwork().await() }

    val files =
        runAndPumpMainLooper("fetch offline", READ_TIMEOUT_MS) {
          repository.fetchAllPersonalFiles(USER_ID)
        }

    assertEquals(listOf(first, second, folder), files)
  }

  @Test
  fun fetchAllGroupFilesReturnsEveryDocumentOfAPartlyCachedGroupSortedByName() = runBlocking {
    FirebaseEmulatorTestUtils.writeUserGroupIdsBypassingRules(firestore, USER_ID, GROUP_ID)
    val folder = inGroup("maps", "Maps", GROUP_ID, DocumentType.FOLDER)
    val subfolder = inGroup("archives", "Archives", folder.id, DocumentType.FOLDER)
    val cachedFile = inGroup("a-cached", "Zebra pass", folder.id, DocumentType.TEXT)
    val hiddenServerOnlyFile =
        inGroup("b-server", "Dragon hunt", subfolder.id, DocumentType.TEXT)
            .copy(placements = mapOf(GROUP_ID to Placement(subfolder.id, isHidden = true)))
    val personalOnlyFile =
        personal("c-personal", "Dragon notes", PERSONAL_ROOT_ID, DocumentType.TEXT)
    storeOnServer(folder, subfolder, cachedFile, hiddenServerOnlyFile, personalOnlyFile)
    cache(cachedFile)

    val files =
        runAndPumpMainLooper("fetchAllGroupFiles", READ_TIMEOUT_MS) {
          repository.fetchAllGroupFiles(GROUP_ID)
        }

    assertEquals(listOf(subfolder, hiddenServerOnlyFile, folder, cachedFile), files)
  }

  @Test
  fun fetchAllPersonalFilesPassesOnAFailedQuery() {
    val collection = mockk<CollectionReference>()
    every { collection.whereEqualTo("ownerId", USER_ID) } returns failingQuery()
    val failingRepository = WorkspaceRepositoryFirestore(firestoreWith(collection))

    val error =
        assertThrows(IllegalStateException::class.java) {
          runBlocking { failingRepository.fetchAllPersonalFiles(USER_ID) }
        }

    assertEquals(QUERY_FAILURE, error.message)
  }

  @Test
  fun fetchAllGroupFilesPassesOnAFailedQuery() {
    val collection = mockk<CollectionReference>()
    every { collection.whereArrayContains("sharedGroupsIds", GROUP_ID) } returns failingQuery()
    val failingRepository = WorkspaceRepositoryFirestore(firestoreWith(collection))

    val error =
        assertThrows(IllegalStateException::class.java) {
          runBlocking { failingRepository.fetchAllGroupFiles(GROUP_ID) }
        }

    assertEquals(QUERY_FAILURE, error.message)
  }

  /** A query whose read fails, as when the server refuses it. */
  private fun failingQuery(): Query {
    val query = mockk<Query>()
    every { query.get() } returns
        Tasks.forException<QuerySnapshot>(IllegalStateException(QUERY_FAILURE))
    return query
  }

  /** A Firestore whose documents collection is [collection]. */
  private fun firestoreWith(collection: CollectionReference): FirebaseFirestore {
    val mockFirestore = mockk<FirebaseFirestore>()
    every { mockFirestore.collection("documents") } returns collection
    return mockFirestore
  }

  private companion object {
    const val USER_ID = "A"
    const val OTHER_USER_ID = "B"
    const val GROUP_ID = "group"
    const val QUERY_FAILURE = "query failed"

    // The first query of a run can take a few seconds while the emulator connection warms up.
    const val READ_TIMEOUT_MS = 30_000L
  }
}
