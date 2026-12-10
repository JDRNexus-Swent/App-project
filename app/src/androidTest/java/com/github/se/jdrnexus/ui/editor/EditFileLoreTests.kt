// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.editor

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.authentication.AuthRepositoryProvider
import com.github.se.jdrnexus.model.group.GroupRepositoryProvider
import com.github.se.jdrnexus.model.sheet.codec.JDRFileJsonCodec.deserializeLore
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.FileEdit
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import com.github.se.jdrnexus.resources.C
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditFileLoreTests {
  @get:Rule val composeTestRule = createComposeRule()
  private val testTimeoutMillis = 2_000L

  @Test
  fun editsAddsRemovesAndSavesLoreSections() {
    val file =
        JDRFile(
            id = "lore-1",
            name = "The Kingdom",
            type = DocumentType.TEXT,
            content =
                """{"version":1,"type":"lore","title":"The Kingdom","sections":[{"sectionID":"history","title":"History","content":"Founded long ago."},{"sectionID":"king","title":"The King","content":"Rules today."}]}""",
        )
    val repository = FakeWorkspaceRepository(file)
    val viewModel =
        EditFileViewModel(
            repository,
            GroupRepositoryProvider.repository,
            AuthRepositoryProvider.repository,
        )
    var backClicked = false
    var savedClicked = false
    viewModel.loadFile(file.id)
    composeTestRule.waitUntil(timeoutMillis = testTimeoutMillis) {
      viewModel.uiState.value.lore != null
    }

    composeTestRule.setContent {
      EditFileLore(
          viewModel = viewModel,
          onBack = { backClicked = true },
          onSaved = { savedClicked = true },
      )
    }
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_sections).assertIsDisplayed()

    composeTestRule.onNodeWithTag(C.Tag.edit_lore_title).performTextClearance()
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_title).performTextInput("The Lost Kingdom")
    composeTestRule.onNodeWithTag(C.Tag.editLoreSectionTitle("history")).performTextClearance()
    composeTestRule
        .onNodeWithTag(C.Tag.editLoreSectionTitle("history"))
        .performTextInput("Ancient history")
    composeTestRule
        .onNodeWithTag(C.Tag.editLoreSectionDescription("history"))
        .performTextClearance()
    composeTestRule
        .onNodeWithTag(C.Tag.editLoreSectionDescription("history"))
        .performTextInput("Founded before the first age.")

    composeTestRule.onNodeWithTag(C.Tag.edit_lore_list).performScrollToKey("add-section")
    composeTestRule
        .onNodeWithTag(C.Tag.edit_lore_new_section_title)
        .performTextInput("The prophecy")
    composeTestRule
        .onNodeWithTag(C.Tag.edit_lore_new_section_description)
        .performTextInput("A warning.")
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_list).performScrollToKey("add-section")
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_confirm_add_section).performClick()
    composeTestRule.onNodeWithText("The prophecy").assertIsDisplayed()

    composeTestRule.onNodeWithTag(C.Tag.edit_lore_list).performScrollToKey("section-king")
    composeTestRule.onNodeWithContentDescription("Remove The King").performClick()
    composeTestRule.onNodeWithText("The King").assertIsNotDisplayed()

    composeTestRule.onNodeWithTag(C.Tag.edit_lore_list).performScrollToKey("save")
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_save).performClick()
    composeTestRule.waitUntil(timeoutMillis = testTimeoutMillis) {
      viewModel.uiState.value.isSaved && savedClicked
    }

    assertEquals("The Lost Kingdom", viewModel.uiState.value.lore!!.title)
    assertEquals(
        listOf("Ancient history", "The prophecy"),
        viewModel.uiState.value.lore!!.sections.map { it.title },
    )
    assertEquals(
        listOf("Founded before the first age.", "A warning."),
        viewModel.uiState.value.lore!!.sections.map { it.description },
    )
    assertEquals(
        "The Lost Kingdom",
        repository.updatedFiles.single().let { deserializeLore(it.content).title },
    )

    composeTestRule.onNodeWithTag(C.Tag.edit_lore_back).performClick()
    assertEquals(true, backClicked)
  }

  @Test
  fun displaysValidationErrorForBlankSectionTitle() {
    val file =
        JDRFile(
            id = "lore-invalid",
            name = "The Kingdom",
            type = DocumentType.TEXT,
            content =
                """{"version":1,"type":"lore","title":"The Kingdom","sections":[{"sectionID":"history","title":"History","content":"Founded long ago."}]}""",
        )
    val viewModel =
        EditFileViewModel(
            FakeWorkspaceRepository(file),
            GroupRepositoryProvider.repository,
            AuthRepositoryProvider.repository,
        )
    viewModel.loadFile(file.id)
    composeTestRule.waitUntil(timeoutMillis = testTimeoutMillis) {
      viewModel.uiState.value.lore != null
    }

    composeTestRule.setContent { EditFileLore(viewModel = viewModel, onBack = {}, onSaved = {}) }
    val sectionTitle = composeTestRule.onNodeWithTag(C.Tag.editLoreSectionTitle("history"))
    sectionTitle.performTextClearance()
    composeTestRule.onNodeWithText("Section title cannot be empty.").assertIsDisplayed()

    composeTestRule.onNodeWithTag(C.Tag.edit_lore_list).performScrollToKey("save")
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_save).performClick()
    composeTestRule.onNodeWithText("Section title cannot be empty.").assertIsDisplayed()
    assertEquals(false, viewModel.uiState.value.isSaved)
  }

  @Test
  fun displaysSaveErrorMessage() {
    val file =
        JDRFile(
            id = "lore-save-error",
            name = "The Kingdom",
            type = DocumentType.TEXT,
            content =
                """{"version":1,"type":"lore","title":"The Kingdom","sections":[{"sectionID":"history","title":"History","content":"Founded long ago."}]}""",
        )
    val errorMessage = "Unable to save lore."
    val viewModel =
        EditFileViewModel(
            FakeWorkspaceRepository(file, updateError = errorMessage),
            GroupRepositoryProvider.repository,
            AuthRepositoryProvider.repository,
        )
    viewModel.loadFile(file.id)
    composeTestRule.waitUntil(timeoutMillis = testTimeoutMillis) {
      viewModel.uiState.value.lore != null
    }

    composeTestRule.setContent { EditFileLore(viewModel = viewModel, onBack = {}, onSaved = {}) }

    composeTestRule.onNodeWithTag(C.Tag.edit_lore_list).performScrollToKey("save")
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_save).performClick()
    composeTestRule.waitUntil(timeoutMillis = testTimeoutMillis) {
      viewModel.uiState.value.error == errorMessage
    }
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_list).performScrollToKey("error")
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_error).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_error).assertTextEquals(errorMessage)
  }

  @Test
  fun keepsSectionDraftWhenTitleIsBlank() {
    val file =
        JDRFile(
            id = "lore-invalid-new-section",
            name = "The Kingdom",
            type = DocumentType.TEXT,
            content = """{"version":1,"type":"lore","title":"The Kingdom","sections":[]}""",
        )
    val viewModel =
        EditFileViewModel(
            FakeWorkspaceRepository(file),
            GroupRepositoryProvider.repository,
            AuthRepositoryProvider.repository,
        )
    viewModel.loadFile(file.id)
    composeTestRule.waitUntil(timeoutMillis = testTimeoutMillis) {
      viewModel.uiState.value.lore != null
    }

    composeTestRule.setContent { EditFileLore(viewModel = viewModel, onBack = {}, onSaved = {}) }
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_list).performScrollToKey("add-section")
    composeTestRule
        .onNodeWithTag(C.Tag.edit_lore_new_section_description)
        .performTextInput("A draft.")
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_confirm_add_section).performClick()
    assertEquals(0, viewModel.uiState.value.lore!!.sections.size)
    composeTestRule
        .onNodeWithTag(C.Tag.edit_lore_new_section_description)
        .assertTextEquals("Content", "A draft.")

    composeTestRule.onNodeWithTag(C.Tag.edit_lore_new_section_title).performTextInput("History")
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_confirm_add_section).performClick()
    assertEquals("History", viewModel.uiState.value.lore!!.sections.single().title)
    assertEquals("A draft.", viewModel.uiState.value.lore!!.sections.single().description)
  }

  @Test
  fun displaysNotFoundErrorWhenLoreFileIsMissing() {
    val file =
        JDRFile(
            id = "lore-1",
            name = "The Kingdom",
            type = DocumentType.TEXT,
            content = "{}",
        )
    val viewModel =
        EditFileViewModel(
            FakeWorkspaceRepository(file),
            GroupRepositoryProvider.repository,
            AuthRepositoryProvider.repository,
        )
    var backClicked = false
    viewModel.loadFile("non-existent-id")
    composeTestRule.waitUntil(timeoutMillis = testTimeoutMillis) {
      !viewModel.uiState.value.isLoading
    }

    composeTestRule.setContent {
      EditFileLore(
          viewModel = viewModel,
          onBack = { backClicked = true },
          onSaved = {},
      )
    }

    composeTestRule.onNodeWithText("File not found.").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_back).performClick()
    assertEquals(true, backClicked)
  }

  private class FakeWorkspaceRepository(
      private val file: JDRFile,
      private val updateError: String? = null,
  ) : WorkspaceRepository {
    val updatedFiles = mutableListOf<JDRFile>()

    override fun getNewUid(): String = "generated-id"

    override suspend fun createFile(file: JDRFile, waitForServer: Boolean): Result<Unit> =
        Result.success(Unit)

    override suspend fun updateFile(edit: FileEdit, waitForServer: Boolean): Result<Unit> {
      updatedFiles += file.copy(name = edit.name, content = edit.content)
      updateError?.let { throw IllegalStateException(it) }
      return Result.success(Unit)
    }

    override suspend fun deleteFile(fileId: String): Result<List<JDRFile>> =
        Result.success(emptyList())

    override suspend fun removeItemFromGroup(
        itemId: String,
        groupId: String,
    ): Result<Unit> = Result.success(Unit)

    override suspend fun getFile(fileId: String): Result<JDRFile?> =
        Result.success(file.takeIf { it.id == fileId })

    override fun getFileFlow(fileId: String): Flow<JDRFile?> = emptyFlow()

    override fun getPersonalFolderFiles(
        folderId: String,
        ownerId: String,
    ): Flow<List<JDRFile>> = emptyFlow()

    override fun getGroupFolderFiles(folderId: String, groupId: String): Flow<List<JDRFile>> =
        emptyFlow()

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
  }
}
