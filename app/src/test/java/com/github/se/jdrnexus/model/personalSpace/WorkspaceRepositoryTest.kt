// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.personalSpace

import com.github.se.jdrnexus.utils.NavigationWorkspaceRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The default implementations of [WorkspaceRepository]: what a repository without a cache, such as
 * a test fake, returns when it only implements the folder reads.
 */
class WorkspaceRepositoryTest {

  @Test
  fun fetchAllPersonalFilesWalksEveryFolderOfTheOwnerFromTheRoot() = runTest {
    val folder = personal("folder", PERSONAL_ROOT_ID, DocumentType.FOLDER)
    val subfolder = personal("subfolder", folder.id, DocumentType.FOLDER)
    val rootFile = personal("root-file", PERSONAL_ROOT_ID, DocumentType.TEXT)
    val deepFile = personal("deep-file", subfolder.id, DocumentType.CHARACTER)
    val otherOwnersFile =
        personal("other", PERSONAL_ROOT_ID, DocumentType.TEXT).copy(ownerId = OTHER_USER_ID)
    val orphan = personal("orphan", "deleted-folder", DocumentType.TEXT)
    val repository =
        NavigationWorkspaceRepository(
            listOf(deepFile, subfolder, rootFile, folder, otherOwnersFile, orphan)
        )

    val files = repository.fetchAllPersonalFiles(USER_ID)

    assertSameFiles(listOf(rootFile, folder, subfolder, deepFile), files)
  }

  @Test
  fun fetchAllGroupFilesWalksEveryFolderOfTheGroupIncludingHiddenOnes() = runTest {
    val hiddenFolder = inGroup("hidden-folder", GROUP_ID, DocumentType.FOLDER, hidden = true)
    val insideHidden = inGroup("inside-hidden", hiddenFolder.id, DocumentType.TEXT)
    val rootFile = inGroup("root-file", GROUP_ID, DocumentType.TEXT)
    val personalOnly = personal("personal-only", PERSONAL_ROOT_ID, DocumentType.TEXT)
    val repository =
        NavigationWorkspaceRepository(listOf(insideHidden, rootFile, hiddenFolder, personalOnly))

    val files = repository.fetchAllGroupFiles(GROUP_ID)

    assertSameFiles(listOf(rootFile, hiddenFolder, insideHidden), files)
  }

  /** The walk order is not part of the contract: compares by id, keeping duplicates. */
  private fun assertSameFiles(expected: List<JDRFile>, actual: List<JDRFile>) =
      assertEquals(expected.sortedBy { it.id }, actual.sortedBy { it.id })

  private fun personal(id: String, parentId: String, type: DocumentType) =
      JDRFile(id = id, name = id, ownerId = USER_ID, personalParentId = parentId, type = type)

  private fun inGroup(id: String, folderId: String, type: DocumentType, hidden: Boolean = false) =
      JDRFile(
          id = id,
          name = id,
          ownerId = USER_ID,
          type = type,
          sharedGroupsIds = listOf(GROUP_ID),
          placements = mapOf(GROUP_ID to Placement(folderId, hidden)),
      )

  private companion object {
    const val USER_ID = "user"
    const val OTHER_USER_ID = "other-user"
    const val GROUP_ID = "group"
  }
}
