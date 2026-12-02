// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.personalSpace

import com.github.se.jdrnexus.utils.GroupFilesWorkspaceRepository
import com.github.se.jdrnexus.utils.groupFile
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

  private val visible = groupFile("visible", GROUP_ID)
  private val hidden = groupFile("hidden", GROUP_ID, isHidden = true)
  private val inFolder = groupFile("in-folder", GROUP_ID, folderId = "folder")
  private val inHiddenFolder = groupFile("in-hidden-folder", GROUP_ID, folderId = "hidden-folder")
  private val inNestedFolder = groupFile("in-nested", GROUP_ID, folderId = "nested")

  private val folder = groupFile("folder", GROUP_ID, type = DocumentType.FOLDER)
  private val hiddenFolder =
      groupFile("hidden-folder", GROUP_ID, type = DocumentType.FOLDER, isHidden = true)
  // Not hidden itself, but inside a hidden folder.
  private val nestedFolder =
      groupFile("nested", GROUP_ID, type = DocumentType.FOLDER, folderId = "hidden-folder")

  private val repository =
      GroupFilesWorkspaceRepository(
          listOf(
              visible,
              hidden,
              folder,
              hiddenFolder,
              inFolder,
              inHiddenFolder,
              nestedFolder,
              inNestedFolder,
          )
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
    val added = groupFile("added", GROUP_ID, folderId = "folder")
    val emissions = mutableListOf<List<GroupFile>>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      repository.observeGroupFiles(GROUP_ID).toList(emissions)
    }

    repository.files.value = repository.files.value.orEmpty() + added

    // The fake re-emits every folder listing at once, so the walk may emit the new list more than
    // once: the first and the last emissions are what the screen shows.
    assertEquals(
        listOf(GroupFile(visible, false), GroupFile(inFolder, false)),
        emissions.first(),
    )
    assertEquals(
        listOf(GroupFile(visible, false), GroupFile(inFolder, false), GroupFile(added, false)),
        emissions.last(),
    )
  }

  @Test
  fun theGroupRootListedAmongItsOwnChildrenIsSkipped() = runTest {
    val root = groupFile(GROUP_ID, GROUP_ID, type = DocumentType.GROUP_ROOT)
    repository.files.value = listOf(root, visible)

    assertEquals(listOf(GroupFile(visible, false)), repository.observeGroupFiles(GROUP_ID).first())
  }

  private companion object {
    const val GROUP_ID = "group"
  }
}
