// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.search

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.github.se.jdrnexus.model.sheet.CharacterFile
import com.github.se.jdrnexus.model.sheet.CharacterHealthPoints
import com.github.se.jdrnexus.model.sheet.codec.JDRFileJsonCodec
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DocumentSearchScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun typingUpdatesTheSearchViewModel() {
    val viewModel = FakeDocumentSearchViewModel()
    setScreen(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.search_query).performTextInput("Dragon")

    assertEquals("Dragon", viewModel.uiState.value.query)
    composeTestRule.onNodeWithTag(C.Tag.search_query).assertTextContains("Dragon")
  }

  @Test
  fun clearButtonClearsTheQueryAndResults() {
    val viewModel =
        FakeDocumentSearchViewModel(
            DocumentSearchUiState(
                query = "Dragon",
                results = listOf(result),
                status = DocumentSearchStatus.Results,
            )
        )
    setScreen(viewModel)

    resultCard(result).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.search_clear).performClick()

    assertEquals("", viewModel.uiState.value.query)
    assertEquals(DocumentSearchStatus.Blank, viewModel.uiState.value.status)
    composeTestRule.onAllNodesWithTag(C.Tag.searchResult(result.file.id)).assertCountEquals(0)
    composeTestRule.onNodeWithText("Enter a document name to search.").assertIsDisplayed()
  }

  @Test
  fun tappingResultOpensItsDocumentAndShowsItsFolderPath() {
    val viewModel =
        FakeDocumentSearchViewModel(
            DocumentSearchUiState(
                query = "Dragon",
                results = listOf(result),
                status = DocumentSearchStatus.Results,
            )
        )
    var openedFile: JDRFile? = null
    setScreen(viewModel, onDocumentClicked = { openedFile = it })

    composeTestRule.onNodeWithText("Campaign").assertIsDisplayed()
    resultCard(result).performClick()

    assertEquals(result.file, openedFile)
  }

  @Test
  fun rootResultShowsTheWorkspaceLabelAndNestedResultShowsItsFolders() {
    val viewModel =
        FakeDocumentSearchViewModel(
            DocumentSearchUiState(
                query = "Dragon",
                results = listOf(rootResult, result),
                status = DocumentSearchStatus.Results,
            )
        )
    setScreen(viewModel, rootPathLabel = "The Sunken Crown")

    resultCard(rootResult).assertTextContains("The Sunken Crown")
    resultCard(result).assertTextContains("Campaign")
    composeTestRule.onAllNodesWithText("The Sunken Crown").assertCountEquals(1)
    composeTestRule.onAllNodesWithText("Personal Space").assertCountEquals(0)
  }

  @Test
  fun tappingFolderResultOpensTheFolderInsteadOfTheEditor() {
    val viewModel =
        FakeDocumentSearchViewModel(
            DocumentSearchUiState(
                query = "Maps",
                results = listOf(folderResult),
                status = DocumentSearchStatus.Results,
            )
        )
    var openedFolder: DocumentSearchResult? = null
    var openedFile: JDRFile? = null
    setScreen(
        viewModel,
        onDocumentClicked = { openedFile = it },
        onFolderClicked = { openedFolder = it },
    )

    resultCard(folderResult).performClick()

    assertEquals(folderResult, openedFolder)
    assertEquals(null, openedFile)
  }

  @Test
  fun tappingDocumentResultOpensTheDocumentInsteadOfAFolder() {
    val viewModel =
        FakeDocumentSearchViewModel(
            DocumentSearchUiState(
                query = "Dragon",
                results = listOf(result),
                status = DocumentSearchStatus.Results,
            )
        )
    var openedFolder: DocumentSearchResult? = null
    var openedFile: JDRFile? = null
    setScreen(
        viewModel,
        onDocumentClicked = { openedFile = it },
        onFolderClicked = { openedFolder = it },
    )

    resultCard(result).performClick()

    assertEquals(result.file, openedFile)
    assertEquals(null, openedFolder)
  }

  @Test
  fun everyResultShowsTheWorkspaceCardTypeLabelAndItsPathAsDescription() {
    val results = listOf(folderResult, result, rootResult, characterResult, imageResult)
    setScreen(
        FakeDocumentSearchViewModel(
            DocumentSearchUiState(
                query = "Dragon",
                results = results,
                status = DocumentSearchStatus.Results,
            )
        )
    )

    val expected =
        listOf(
            "FOLDER" to "Campaign",
            "TEXT" to "Campaign",
            "TEXT" to "Personal Space",
            "CHARACTER" to "Campaign / Heroes",
            "IMAGE" to "Campaign",
        )
    results.zip(expected).forEach { (shown, labelAndPath) ->
      val (typeLabel, path) = labelAndPath
      resultCard(shown).assertTextContains(typeLabel)
      composeTestRule
          .onNodeWithTag(C.Tag.workspaceItemDescription(shown.file.id), useUnmergedTree = true)
          .assertTextEquals(path)
    }
    // A character's title is the name in its sheet, as in the workspaces.
    resultCard(characterResult).assertTextContains("Dragon slayer")
  }

  @Test
  fun folderResultShowsTheOpenArrowAndNoResultOffersAnAction() {
    val results = listOf(folderResult, result)
    setScreen(
        FakeDocumentSearchViewModel(
            DocumentSearchUiState(
                query = "Dragon",
                results = results,
                status = DocumentSearchStatus.Results,
            )
        )
    )

    composeTestRule
        .onNodeWithContentDescription("Open Maps", useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onAllNodesWithContentDescription("Open Dragon", useUnmergedTree = true)
        .assertCountEquals(0)
    results.forEach {
      listOf(
              C.Tag.workspaceEdit(it.file.id),
              C.Tag.workspaceRemove(it.file.id),
              C.Tag.workspaceVisibility(it.file.id),
          )
          .forEach { tag ->
            composeTestRule.onAllNodesWithTag(tag, useUnmergedTree = true).assertCountEquals(0)
          }
    }
  }

  @Test
  fun blankLoadingAndNoResultsStatesAreRendered() {
    val viewModel = FakeDocumentSearchViewModel()
    setScreen(viewModel)
    composeTestRule.onNodeWithText("Enter a document name to search.").assertIsDisplayed()

    viewModel.setState(
        DocumentSearchUiState(query = "Dragon", status = DocumentSearchStatus.Loading)
    )
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(C.Tag.search_loading).assertIsDisplayed()

    viewModel.setState(
        DocumentSearchUiState(query = "Dragon", status = DocumentSearchStatus.NoResults)
    )
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("No matching documents found.").assertIsDisplayed()
  }

  @Test
  fun errorStateShowsLocalizedMessageAndRetries() {
    val viewModel =
        FakeDocumentSearchViewModel(
            DocumentSearchUiState(
                query = "Dragon",
                status = DocumentSearchStatus.Error(SearchError.GROUP_ACCESS_DENIED),
            )
        )
    setScreen(viewModel)

    composeTestRule
        .onNodeWithText("You do not have access to search this workspace.")
        .assertIsDisplayed()
    composeTestRule.onNodeWithText("Retry").performClick()

    assertEquals(1, viewModel.retryCount)

    viewModel.setState(
        DocumentSearchUiState(
            query = "Dragon",
            status = DocumentSearchStatus.Error(SearchError.NOT_SIGNED_IN),
        )
    )
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Sign in to search documents.").assertIsDisplayed()

    viewModel.setState(
        DocumentSearchUiState(
            query = "Dragon",
            status = DocumentSearchStatus.Error(SearchError.SEARCH_FAILED),
        )
    )
    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithText("Search could not be completed. Please try again.")
        .assertIsDisplayed()
  }

  private fun resultCard(shown: DocumentSearchResult) =
      composeTestRule.onNodeWithTag(C.Tag.searchResult(shown.file.id))

  private fun setScreen(
      viewModel: FakeDocumentSearchViewModel,
      onDocumentClicked: (JDRFile) -> Unit = {},
      onFolderClicked: (DocumentSearchResult) -> Unit = {},
      rootPathLabel: String = "Personal Space",
  ) {
    composeTestRule.setContent {
      SampleAppTheme {
        DocumentSearchScreen(
            onBack = {},
            onDocumentClicked = onDocumentClicked,
            onFolderClicked = onFolderClicked,
            rootPathLabel = rootPathLabel,
            searchViewModel = viewModel,
        )
      }
    }
  }

  private class FakeDocumentSearchViewModel(
      initialState: DocumentSearchUiState = DocumentSearchUiState()
  ) : DocumentSearchInterfaceVM {
    private val mutableUiState = MutableStateFlow(initialState)
    override val uiState: StateFlow<DocumentSearchUiState> = mutableUiState
    var retryCount = 0
      private set

    override fun onQueryChanged(query: String) {
      mutableUiState.value =
          DocumentSearchUiState(query = query, status = DocumentSearchStatus.Loading)
    }

    override fun clearQuery() {
      mutableUiState.value = DocumentSearchUiState()
    }

    override fun retry() {
      retryCount++
    }

    fun setState(state: DocumentSearchUiState) {
      mutableUiState.value = state
    }
  }

  private companion object {
    val campaignFolder = JDRFile(id = "campaign", name = "Campaign", type = DocumentType.FOLDER)
    val result =
        DocumentSearchResult(
            file =
                JDRFile(
                    id = "dragon-lore",
                    name = "Dragon",
                    type = DocumentType.TEXT,
                ),
            folders = listOf(campaignFolder),
        )
    val rootResult =
        DocumentSearchResult(
            file = JDRFile(id = "dragon-map", name = "Dragon map", type = DocumentType.TEXT),
            folders = emptyList(),
        )
    val folderResult =
        DocumentSearchResult(
            file = JDRFile(id = "maps", name = "Maps", type = DocumentType.FOLDER),
            folders = listOf(campaignFolder),
        )
    val characterResult =
        DocumentSearchResult(
            file =
                JDRFile(
                    id = "dragon-slayer",
                    name = "Slayer",
                    type = DocumentType.CHARACTER,
                    content =
                        JDRFileJsonCodec.serializeCharacter(
                            CharacterFile(
                                name = "Dragon slayer",
                                stats = emptyList(),
                                actions = emptyList(),
                                hp = CharacterHealthPoints(current = 7, max = 12),
                            )
                        ),
                ),
            folders =
                listOf(
                    campaignFolder,
                    JDRFile(id = "heroes", name = "Heroes", type = DocumentType.FOLDER),
                ),
        )
    val imageResult =
        DocumentSearchResult(
            file =
                JDRFile(id = "dragon-picture", name = "Dragon picture", type = DocumentType.IMAGE),
            folders = listOf(campaignFolder),
        )
  }
}
