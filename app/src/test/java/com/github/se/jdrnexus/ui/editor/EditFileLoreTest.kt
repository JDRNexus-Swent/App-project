// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.github.se.jdrnexus.ui.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.sheet.LoreFile
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.LocalIsOnline
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.NavigationWorkspaceRepository
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditFileLoreTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** A lore note long enough that its save button is far below the header. */
  private val longLore =
      JDRFile(
          id = LORE_ID,
          name = "The Kingdom",
          type = DocumentType.TEXT,
          content =
              """{"version":1,"type":"lore","title":"The Kingdom","sections":[""" +
                  (1..SECTION_COUNT).joinToString(",") {
                    """{"sectionID":"s$it","title":"Chapter $it","content":"Text of chapter $it."}"""
                  } +
                  "]}",
      )

  @Test
  fun offlineBannerShowsWhileScrolledToTheBottomAndHidesOnReconnect() {
    val viewModel = loadLore(longLore)
    var isOnline by mutableStateOf(true)
    composeTestRule.setContent {
      SampleAppTheme {
        CompositionLocalProvider(LocalIsOnline provides isOnline) {
          EditFileLore(viewModel = viewModel, onBack = {}, onSaved = {})
        }
      }
    }
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_list).performScrollToKey("save")

    composeTestRule.runOnIdle { isOnline = false }

    composeTestRule.onNodeWithTag(C.Tag.offline_banner, useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_back).assertIsDisplayed()

    composeTestRule.runOnIdle { isOnline = true }

    composeTestRule.onNodeWithTag(C.Tag.offline_banner, useUnmergedTree = true).assertDoesNotExist()
  }

  @Test
  fun newSectionShowsDraftErrorOnTheTitleAndForwardsInputAndConfirmation() {
    val viewModel = RecordingLoreEditor()
    composeTestRule.setContent {
      SampleAppTheme { EditFileLore(viewModel = viewModel, onBack = {}, onSaved = {}) }
    }
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_list).performScrollToKey("add-section")

    composeTestRule.onNodeWithTag(C.Tag.edit_lore_new_section_title).performTextReplacement("  ")
    composeTestRule
        .onNodeWithTag(C.Tag.edit_lore_new_section_description)
        .performTextReplacement("A draft")
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_confirm_add_section).performClick()

    composeTestRule
        .onNode(
            hasText("Section title cannot be empty.") and
                hasAnyAncestor(hasTestTag(C.Tag.edit_lore_new_section_title)),
            useUnmergedTree = true,
        )
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.edit_lore_new_section_description)
        .assertTextContains("A draft")
    composeTestRule.runOnIdle {
      assertEquals(listOf("  "), viewModel.titleEdits)
      assertEquals(listOf("A draft"), viewModel.descriptionEdits)
      assertEquals(1, viewModel.confirmations)
    }
  }

  @Test
  fun newSectionInputSurvivesScreenRecreation() {
    val file = longLore.copy(content = """{"version":1,"type":"lore","title":"The Kingdom"}""")
    val viewModel = loadLore(file)
    val restorationTester = StateRestorationTester(composeTestRule)
    restorationTester.setContent {
      SampleAppTheme { EditFileLore(viewModel = viewModel, onBack = {}, onSaved = {}) }
    }
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_list).performScrollToKey("add-section")

    composeTestRule
        .onNodeWithTag(C.Tag.edit_lore_new_section_title)
        .performTextReplacement("Geography")
    composeTestRule
        .onNodeWithTag(C.Tag.edit_lore_new_section_description)
        .performTextReplacement("Mountains")
    restorationTester.emulateSavedInstanceStateRestore()

    composeTestRule.onNodeWithTag(C.Tag.edit_lore_list).performScrollToKey("add-section")
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_new_section_title).assertTextContains("Geography")
    composeTestRule
        .onNodeWithTag(C.Tag.edit_lore_new_section_description)
        .assertTextContains("Mountains")
  }

  /** Loads [file] from an in-memory repository and waits for editable content. */
  private fun loadLore(file: JDRFile): EditFileViewModel {
    val viewModel = EditFileViewModel(NavigationWorkspaceRepository(listOf(file)))
    viewModel.loadFile(file.id)
    composeTestRule.waitUntil(TIMEOUT_MILLIS) { viewModel.uiState.value.lore != null }
    return viewModel
  }

  /** Records screen actions and supplies the resulting state so the screen can render it. */
  private class RecordingLoreEditor : EditFileInterfaceVM by EditFileViewModel() {
    override val uiState =
        MutableStateFlow(EditFileUiState(lore = LoreFile("The Kingdom", emptyList())))
    val titleEdits = mutableListOf<String>()
    val descriptionEdits = mutableListOf<String>()
    var confirmations = 0
      private set

    override fun onAddLoreSectionTitleChange(title: String) {
      titleEdits.add(title)
      uiState.value = uiState.value.copy(newSectionTitle = title)
    }

    override fun onAddLoreSectionDescriptionChange(description: String) {
      descriptionEdits.add(description)
      uiState.value = uiState.value.copy(newSectionDescription = description)
    }

    override fun addLoreSection() {
      confirmations++
      uiState.value =
          uiState.value.copy(
              fieldErrors =
                  mapOf(EditFileField.NewLoreSectionTitle to "Section title cannot be empty.")
          )
    }
  }

  private companion object {
    const val LORE_ID = "lore-1"
    const val SECTION_COUNT = 12
    const val TIMEOUT_MILLIS = 2_000L
  }
}
