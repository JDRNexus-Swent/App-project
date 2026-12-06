// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.game.gm

import com.github.se.jdrnexus.model.filerepresentation.CharacterAction
import com.github.se.jdrnexus.model.filerepresentation.CharacterFile
import com.github.se.jdrnexus.model.filerepresentation.CharacterHealthPoints
import com.github.se.jdrnexus.model.filerepresentation.CharacterStat
import com.github.se.jdrnexus.model.filerepresentation.LoreFile
import com.github.se.jdrnexus.model.filerepresentation.LoreSection
import com.github.se.jdrnexus.model.filerepresentation.codec.JDRFileJsonCodec
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.group.GroupRepository
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.utils.FakeConnectivityRepository
import com.github.se.jdrnexus.utils.FakeGameSessionRepository
import com.github.se.jdrnexus.utils.GroupFilesWorkspaceRepository
import com.github.se.jdrnexus.utils.MainDispatcherRule
import com.github.se.jdrnexus.utils.NavigationGroupRepository
import com.github.se.jdrnexus.utils.groupFile
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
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
  private val hiddenFolder =
      groupFile("secret", GROUP_ID, name = "Secret", type = DocumentType.FOLDER, isHidden = true)
  private val loreInHiddenFolder = loreFile("lore-2", "Gamma", lore, folderId = "secret")
  private val image = groupFile("image", GROUP_ID, name = "Map", type = DocumentType.IMAGE)

  private val sessions = FakeGameSessionRepository()
  private val workspace =
      GroupFilesWorkspaceRepository(
          listOf(loreSheet, characterSheet, hiddenFolder, image, loreInHiddenFolder)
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

    workspace.files.value =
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
    workspace.files.value =
        listOf(
            groupFile("bad-lore", GROUP_ID, name = "Notes", content = "plain text"),
            groupFile(
                "bad-character",
                GROUP_ID,
                name = "Broken",
                type = DocumentType.CHARACTER,
                content = "{",
            ),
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

  @Test
  fun theScreenKeepsLoadingUntilTheSheetsArrive() = runTest {
    workspace.files.value = null
    // The combat sheets finish loading (with an error), so only the group documents are pending.
    val groupWithoutSheets =
        object : GroupRepository by createGroupRepository() {
          override fun getGroupFlow(groupId: String): Flow<CampaignGroup?> = flow {
            throw IllegalStateException("offline")
          }
        }
    val viewModel =
        GameViewModelGMViewModel(
            sessions,
            workspace,
            groupWithoutSheets,
            GROUP_ID,
            FakeConnectivityRepository(),
        )
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isLoading)

    workspace.files.value = listOf(loreSheet)
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
  }

  private fun createGroupRepository() =
      NavigationGroupRepository(CampaignGroup(id = GROUP_ID, gameMasterId = "gm"))

  private fun createViewModel() =
      GameViewModelGMViewModel(
          sessions,
          workspace,
          createGroupRepository(),
          GROUP_ID,
          FakeConnectivityRepository(),
      )

  private fun loreFile(
      id: String,
      name: String,
      lore: LoreFile,
      folderId: String = GROUP_ID,
      isHidden: Boolean = false,
  ) =
      groupFile(
          id,
          GROUP_ID,
          folderId = folderId,
          isHidden = isHidden,
          name = name,
          content = JDRFileJsonCodec.serializeLore(lore),
      )

  private fun characterFile(
      id: String,
      name: String,
      character: CharacterFile,
      isHidden: Boolean = false,
  ) =
      groupFile(
          id,
          GROUP_ID,
          isHidden = isHidden,
          type = DocumentType.CHARACTER,
          name = name,
          content = JDRFileJsonCodec.serializeCharacter(character),
      )

  private companion object {
    const val GROUP_ID = "group"
  }
}
