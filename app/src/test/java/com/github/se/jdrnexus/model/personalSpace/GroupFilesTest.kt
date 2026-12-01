// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.personalSpace

import com.github.se.jdrnexus.utils.FakeGroupFolderWorkspaceRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** The walk of a group's folders by [observeGroupFiles]. */
@OptIn(ExperimentalCoroutinesApi::class)
class GroupFilesTest {

  private val visible = file("visible")
  private val hidden = file("hidden", isHidden = true)
  private val inFolder = file("in-folder", folderId = "folder")
  private val inHiddenFolder = file("in-hidden-folder", folderId = "hidden-folder")
  private val inNestedFolder = file("in-nested", folderId = "nested")

  private val folder = file("folder", type = DocumentType.FOLDER)
  private val hiddenFolder = file("hidden-folder", type = DocumentType.FOLDER, isHidden = true)
  // Not hidden itself, but inside a hidden folder.
  private val nestedFolder = file("nested", type = DocumentType.FOLDER, folderId = "hidden-folder")

  private val repository =
      FakeGroupFolderWorkspaceRepository(
          GROUP_ID to listOf(visible, hidden, folder, hiddenFolder),
          "folder" to listOf(inFolder),
          "hidden-folder" to listOf(inHiddenFolder, nestedFolder),
          "nested" to listOf(inNestedFolder),
      )

  @Test
  fun playersSeeOnlyFilesOutsideHiddenFilesAndFolders() = runTest {
    val files = repository.observeGroupFiles(GROUP_ID).first()

    assertEquals(
        listOf(GroupFile(visible, false), GroupFile(inFolder, false)),
        files,
    )
  }

  @Test
  fun theGameMasterSeesEveryFileWithHiddenOnesMarked() = runTest {
    val files = repository.observeGroupFiles(GROUP_ID, includeHidden = true).first()

    assertEquals(
        listOf(
            GroupFile(visible, false),
            GroupFile(hidden, true),
            GroupFile(inFolder, false),
            GroupFile(inHiddenFolder, true),
            GroupFile(inNestedFolder, true),
        ),
        files,
    )
  }

  @Test
  fun aChangeInANestedFolderIsEmittedAgain() = runTest {
    val added = file("added", folderId = "folder")
    val emissions = mutableListOf<List<GroupFile>>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      repository.observeGroupFiles(GROUP_ID).toList(emissions)
    }

    repository.folders.getValue("folder").value = listOf(inFolder, added)

    assertEquals(
        listOf(
            listOf(GroupFile(visible, false), GroupFile(inFolder, false)),
            listOf(GroupFile(visible, false), GroupFile(inFolder, false), GroupFile(added, false)),
        ),
        emissions,
    )
  }

  @Test
  fun theGroupRootListedAmongItsOwnChildrenIsSkipped() = runTest {
    val root = file(GROUP_ID, type = DocumentType.GROUP_ROOT)
    repository.folders.getValue(GROUP_ID).value = listOf(root, visible)

    assertEquals(listOf(GroupFile(visible, false)), repository.observeGroupFiles(GROUP_ID).first())
  }

  private fun file(
      id: String,
      type: DocumentType = DocumentType.TEXT,
      folderId: String = GROUP_ID,
      isHidden: Boolean = false,
  ) =
      JDRFile(
          id = id,
          type = type,
          sharedGroupsIds = listOf(GROUP_ID),
          placements = mapOf(GROUP_ID to Placement(folderId, isHidden)),
      )

  private companion object {
    const val GROUP_ID = "group"
  }
}
