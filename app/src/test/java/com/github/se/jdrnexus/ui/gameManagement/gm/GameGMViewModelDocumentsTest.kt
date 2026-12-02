// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.gm

import com.github.se.jdrnexus.codec.JDRFileJsonCodec
import com.github.se.jdrnexus.model.filerepresentation.CharacterAction
import com.github.se.jdrnexus.model.filerepresentation.CharacterFile
import com.github.se.jdrnexus.model.filerepresentation.CharacterHealthPoints
import com.github.se.jdrnexus.model.filerepresentation.CharacterStat
import com.github.se.jdrnexus.model.filerepresentation.LoreFile
import com.github.se.jdrnexus.model.filerepresentation.LoreSection
import com.github.se.jdrnexus.model.personalSpace.CampaignGroup
import com.github.se.jdrnexus.model.personalSpace.DocumentType
import com.github.se.jdrnexus.model.personalSpace.JDRFile
import com.github.se.jdrnexus.model.personalSpace.Placement
import com.github.se.jdrnexus.utils.FakeGameSessionRepository
import com.github.se.jdrnexus.utils.FakeGroupFolderWorkspaceRepository
import com.github.se.jdrnexus.utils.MainDispatcherRule
import com.github.se.jdrnexus.utils.NavigationGroupRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The group's lore and character sheets in the GM ViewModel. */
// Robolectric provides the real org.json implementation used by JDRFileJsonCodec.
@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
class GameGMViewModelDocumentsTest {
  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  private val lore = LoreFile("Beta", listOf(LoreSection("s1", "Origins", "Long ago")))
  private val character =
      CharacterFile(
          name = "alpha",
          stats = listOf(CharacterStat("str", "Strength", 12.0)),
          actions = listOf(CharacterAction("slash", "Slash", "Hit")),
          hp = CharacterHealthPoints(current = 8, max = 10),
      )

  private val loreSheet = loreFile("lore", "Beta", lore)
  private val characterSheet = characterFile("character", "alpha", character, isHidden = true)
  private val hiddenFolder = file("secret", "Secret", DocumentType.FOLDER, isHidden = true)
  private val loreInHiddenFolder = loreFile("lore-2", "Gamma", lore, folderId = "secret")
  private val image = file("image", "Map", DocumentType.IMAGE)

  private val sessions = FakeGameSessionRepository()
  private val workspace =
      FakeGroupFolderWorkspaceRepository(
          GROUP_ID to listOf(loreSheet, characterSheet, hiddenFolder, image),
          "secret" to listOf(loreInHiddenFolder),
      )

  @Test
  fun listsTheGroupsLoreAndCharacterSheetsByNameWithHiddenOnesMarked() = runTest {
    val viewModel = createViewModel()
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(
        listOf(
            GroupDocument(
                "character",
                "alpha",
                DocumentType.CHARACTER,
                true,
                character = character,
            ),
            GroupDocument("lore", "Beta", DocumentType.TEXT, false, lore = lore),
            GroupDocument("lore-2", "Gamma", DocumentType.TEXT, true, lore = lore),
        ),
        state.groupDocuments,
    )
    assertFalse(state.groupDocumentsLoadFailed)
    assertFalse(state.isLoading)
  }

  @Test
  fun aSheetChangedInTheGroupIsUpdatedInTheList() = runTest {
    val viewModel = createViewModel()
    advanceUntilIdle()
    val edited = lore.copy(title = "Delta", sections = emptyList())

    workspace.folders.getValue(GROUP_ID).value =
        listOf(
            loreFile("lore", "Delta", edited, isHidden = true),
            loreFile("added", "Epsilon", lore),
        )
    advanceUntilIdle()

    assertEquals(
        listOf(
            GroupDocument("lore", "Delta", DocumentType.TEXT, true, lore = edited),
            GroupDocument("added", "Epsilon", DocumentType.TEXT, false, lore = lore),
        ),
        viewModel.uiState.value.groupDocuments,
    )
  }

  @Test
  fun anUnreadableSheetIsListedWithoutContent() = runTest {
    workspace.folders.getValue(GROUP_ID).value =
        listOf(
            file("bad-lore", "Notes", DocumentType.TEXT, content = "plain text"),
            file("bad-character", "Broken", DocumentType.CHARACTER, content = "{"),
        )
    val viewModel = createViewModel()
    advanceUntilIdle()

    assertEquals(
        listOf(
            GroupDocument("bad-character", "Broken", DocumentType.CHARACTER, false),
            GroupDocument("bad-lore", "Notes", DocumentType.TEXT, false),
        ),
        viewModel.uiState.value.groupDocuments,
    )
  }

  @Test
  fun retryingTheSheetsDoesNotPutTheWholeScreenBackInLoading() = runTest {
    workspace.failure = IllegalStateException("offline")
    val viewModel = createViewModel()
    advanceUntilIdle()
    workspace.failure = null

    viewModel.loadGroupDocuments()

    // Checked before the retry runs: Start game and the other sections stay usable meanwhile.
    assertFalse(viewModel.uiState.value.isLoading)
  }

  @Test
  fun aLoadFailureIsReportedAndRetryLoadsTheSheets() = runTest {
    workspace.failure = IllegalStateException("offline")
    val viewModel = createViewModel()
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.groupDocumentsLoadFailed)
    assertFalse(viewModel.uiState.value.isLoading)

    workspace.failure = null
    viewModel.loadGroupDocuments()
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertFalse(state.groupDocumentsLoadFailed)
    assertEquals(listOf("character", "lore", "lore-2"), state.groupDocuments.map { it.id })
  }

  @Test
  fun retryWhileTheSheetsAreObservedChangesNothing() = runTest {
    val viewModel = createViewModel()
    advanceUntilIdle()
    workspace.failure = IllegalStateException("offline")

    viewModel.loadGroupDocuments()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.groupDocumentsLoadFailed)
    assertEquals(3, viewModel.uiState.value.groupDocuments.size)
  }

  private fun createViewModel() =
      GameViewModelGMViewModel(
          sessions,
          workspace,
          NavigationGroupRepository(CampaignGroup(id = GROUP_ID, gameMasterId = "gm")),
          GROUP_ID,
      )

  private fun loreFile(
      id: String,
      name: String,
      lore: LoreFile,
      folderId: String = GROUP_ID,
      isHidden: Boolean = false,
  ) =
      file(
          id,
          name,
          DocumentType.TEXT,
          JDRFileJsonCodec.serializeLore(lore),
          folderId,
          isHidden,
      )

  private fun characterFile(
      id: String,
      name: String,
      character: CharacterFile,
      isHidden: Boolean = false,
  ) =
      file(
          id,
          name,
          DocumentType.CHARACTER,
          JDRFileJsonCodec.serializeCharacter(character),
          isHidden = isHidden,
      )

  private fun file(
      id: String,
      name: String,
      type: DocumentType,
      content: String = "",
      folderId: String = GROUP_ID,
      isHidden: Boolean = false,
  ) =
      JDRFile(
          id = id,
          name = name,
          type = type,
          content = content,
          sharedGroupsIds = listOf(GROUP_ID),
          placements = mapOf(GROUP_ID to Placement(folderId, isHidden)),
      )

  private companion object {
    const val GROUP_ID = "group"
  }
}
