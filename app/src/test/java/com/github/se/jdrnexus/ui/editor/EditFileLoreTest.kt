// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.github.se.jdrnexus.ui.editor

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.sheet.LoreFile
import com.github.se.jdrnexus.model.sheet.LoreSection
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.LocalIsOnline
import com.github.se.jdrnexus.ui.theme.LightColorScheme
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.FakeAuthRepository
import com.github.se.jdrnexus.utils.FakeUserGroupsRepository
import com.github.se.jdrnexus.utils.NavigationWorkspaceRepository
import com.github.se.jdrnexus.utils.fieldsWithoutSentenceCapitals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
class EditFileLoreTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()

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
  fun theTitleFieldCountsTheCharactersOfTheTitle() {
    val viewModel = loadLore(longLore)
    composeTestRule.setContent { ThemedLoreEditor(viewModel) }

    composeTestRule.onNodeWithTag(C.Tag.edit_lore_title).performTextReplacement("Ys")

    composeTestRule
        .onNodeWithTag(C.Tag.file_name_counter, useUnmergedTree = true)
        .assertTextEquals("2/50")
  }

  @Test
  fun offlineBannerShowsWhileScrolledToTheBottomAndHidesOnReconnect() {
    val viewModel = loadLore(longLore)
    var isOnline by mutableStateOf(true)
    composeTestRule.setContent { ThemedLoreEditor(viewModel, isOnline = isOnline) }
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_list).performScrollToKey("save")

    composeTestRule.runOnIdle { isOnline = false }

    composeTestRule.onNodeWithTag(C.Tag.offline_banner, useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_back).assertIsDisplayed()

    composeTestRule.runOnIdle { isOnline = true }

    composeTestRule.onNodeWithTag(C.Tag.offline_banner, useUnmergedTree = true).assertDoesNotExist()
  }

  @Test
  fun backWithoutChangesLeavesAtOnce() {
    var leaves = 0
    val viewModel = loadLore(longLore)
    composeTestRule.setContent { ThemedLoreEditor(viewModel, onBack = { leaves++ }) }

    composeTestRule.onNodeWithTag(C.Tag.edit_lore_back).performClick()

    composeTestRule.onNodeWithTag(C.Tag.edit_file_discard_dialog).assertDoesNotExist()
    composeTestRule.runOnIdle { assertEquals(1, leaves) }
  }

  @Test
  fun backWithAnEditedSectionAsksFirstAndKeepEditingStaysOnTheNote() {
    var leaves = 0
    val viewModel = loadLore(longLore)
    composeTestRule.setContent { ThemedLoreEditor(viewModel, onBack = { leaves++ }) }
    val description =
        composeTestRule.onNodeWithTag(C.Tag.editLoreSectionDescription(FIRST_SECTION_ID))
    description.performTextReplacement(EDITED_SECTION_TEXT)

    composeTestRule.onNodeWithTag(C.Tag.edit_lore_back).performClick()
    composeTestRule.onNodeWithTag(C.Tag.edit_file_discard_dialog).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.edit_lore_discard_body))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.edit_file_discard_cancel).performClick()

    composeTestRule.onNodeWithTag(C.Tag.edit_file_discard_dialog).assertDoesNotExist()
    description.assertTextContains(EDITED_SECTION_TEXT)
    composeTestRule.runOnIdle { assertEquals(0, leaves) }
  }

  @Test
  fun systemBackWithATypedNewSectionAsksFirstAndDiscardLeaves() {
    var leaves = 0
    val repository = NavigationWorkspaceRepository(listOf(longLore))
    val viewModel = loadLore(longLore, repository)
    composeTestRule.setContent { ThemedLoreEditor(viewModel, onBack = { leaves++ }) }
    // Typed through the view model: a focused text field would take the first Back to drop focus.
    composeTestRule.runOnIdle { viewModel.onAddLoreSectionTitleChange(NEW_SECTION_TITLE) }

    Espresso.pressBack()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(C.Tag.edit_file_discard_dialog).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.edit_file_discard_confirm).performClick()

    composeTestRule.onNodeWithTag(C.Tag.edit_file_discard_dialog).assertDoesNotExist()
    composeTestRule.runOnIdle {
      assertEquals(1, leaves)
      assertEquals(0, repository.fileUpdates)
    }
  }

  @Test
  fun backDuringASaveIsIgnoredAndTheSaveClosesTheEditor() {
    var leaves = 0
    var saves = 0
    val saveGate = CompletableDeferred<Unit>()
    val repository = NavigationWorkspaceRepository(listOf(longLore)).apply { updateGate = saveGate }
    val viewModel = loadLore(longLore, repository)
    composeTestRule.setContent {
      ThemedLoreEditor(viewModel, onBack = { leaves++ }, onSaved = { saves++ })
    }
    composeTestRule.runOnIdle {
      viewModel.updateLoreTitle(EDITED_TITLE)
      viewModel.saveJDRfile("New lore")
    }

    composeTestRule.onNodeWithTag(C.Tag.edit_lore_back).performClick()
    Espresso.pressBack()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.edit_file_discard_dialog).assertDoesNotExist()
    composeTestRule.runOnIdle { assertEquals(0, leaves) }
    saveGate.complete(Unit)
    composeTestRule.waitUntil(TIMEOUT_MILLIS) { saves == 1 }
    composeTestRule.runOnIdle { assertEquals(0, leaves) }
  }

  /**
   * The discard dialog lives in the view model, so a rotation that recreates the screen shows it
   * again, and Keep editing still closes it on the edited note.
   */
  @Test
  fun discardDialogSurvivesScreenRecreationAndKeepEditingStaysOnTheNote() {
    var leaves = 0
    val viewModel = loadLore(longLore)
    val description = openDiscardDialogThenRecreateScreen(viewModel, onBack = { leaves++ })

    composeTestRule.onNodeWithTag(C.Tag.edit_file_discard_cancel).performClick()

    composeTestRule.onNodeWithTag(C.Tag.edit_file_discard_dialog).assertDoesNotExist()
    description.assertTextContains(EDITED_SECTION_TEXT)
    composeTestRule.runOnIdle { assertEquals(0, leaves) }
  }

  /** Discard, in the dialog shown again after the screen is recreated, leaves without saving. */
  @Test
  fun discardAfterScreenRecreationLeavesWithoutSaving() {
    var leaves = 0
    val repository = NavigationWorkspaceRepository(listOf(longLore))
    val viewModel = loadLore(longLore, repository)
    openDiscardDialogThenRecreateScreen(viewModel, onBack = { leaves++ })

    composeTestRule.onNodeWithTag(C.Tag.edit_file_discard_confirm).performClick()

    composeTestRule.onNodeWithTag(C.Tag.edit_file_discard_dialog).assertDoesNotExist()
    composeTestRule.runOnIdle {
      assertEquals(1, leaves)
      assertEquals(0, repository.fileUpdates)
    }
  }

  @Test
  fun newSectionShowsDraftErrorOnTheTitleAndForwardsInputAndConfirmation() {
    val viewModel = RecordingLoreEditor()
    composeTestRule.setContent { ThemedLoreEditor(viewModel) }
    enterSectionDraft(title = "  ", description = "A draft")
    composeTestRule.onNodeWithText("New section").assertIsDisplayed()

    val draftControls =
        listOf(C.Tag.edit_lore_new_section_description, C.Tag.edit_lore_confirm_add_section)
    val offsets = verticalOffsets(C.Tag.edit_lore_new_section_title, draftControls)
    composeTestRule
        .onNodeWithTag(C.Tag.edit_lore_confirm_add_section)
        .assertTextContains("Confirm new section")
        .performClick()

    sectionTitleError(C.Tag.edit_lore_new_section_title).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.edit_lore_new_section_description)
        .assertTextContains("A draft")
    assertEquals(offsets, verticalOffsets(C.Tag.edit_lore_new_section_title, draftControls))
    composeTestRule.runOnIdle {
      assertEquals(listOf("  "), viewModel.titleEdits)
      assertEquals(listOf("A draft"), viewModel.descriptionEdits)
      assertEquals(1, viewModel.confirmations)
    }
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun onlyNewSectionPanelUsesTheDarkerBackground() {
    val section = LoreSection("history", "History", "First settlements")
    val viewModel = RecordingLoreEditor(LoreFile("The Kingdom", listOf(section)))
    composeTestRule.setContent { ThemedLoreEditor(viewModel) }

    val existingBackground =
        titleSupportingBackground(C.Tag.editLoreSectionTitle(section.sectionID))
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_list).performScrollToKey("add-section")
    val newBackground = titleSupportingBackground(C.Tag.edit_lore_new_section_title)

    assertEquals(LightColorScheme.background, existingBackground)
    assertTrue(newBackground.luminance() < existingBackground.luminance())
  }

  /** Samples the blank supporting area below the title's outlined input. */
  private fun titleSupportingBackground(tag: String): Color {
    val pixels = composeTestRule.onNodeWithTag(tag).captureToImage().toPixelMap()
    return pixels[pixels.width / 2, pixels.height - 2]
  }

  @Test
  @Config(qualifiers = "w240dp-h960dp-xhdpi", fontScale = 2f)
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun wrappedSectionErrorKeepsContentAndRemoveButtonInPlace() {
    val section = LoreSection("history", "", "First settlements")
    val viewModel = RecordingLoreEditor(LoreFile("The Kingdom", listOf(section)))
    composeTestRule.setContent { ThemedLoreEditor(viewModel) }
    val title = C.Tag.editLoreSectionTitle(section.sectionID)
    val error = sectionTitleError(title)
    val controls =
        listOf(
            C.Tag.editLoreSectionDescription(section.sectionID),
            C.Tag.editLoreRemoveSection(section.sectionID),
        )
    controls.forEach { composeTestRule.onNodeWithTag(it).assertIsDisplayed() }
    error.assertDoesNotExist()
    val offsets = verticalOffsets(title, controls)

    composeTestRule.runOnIdle {
      viewModel.uiState.value =
          viewModel.uiState.value.copy(
              fieldErrors =
                  mapOf(
                      EditFileField.LoreSectionTitle(section.sectionID) to
                          EditFileError.LORE_SECTION_TITLE_ERROR
                  )
          )
    }

    val layouts = mutableListOf<TextLayoutResult>()
    error.assertIsDisplayed().performSemanticsAction(SemanticsActions.GetTextLayoutResult) {
      it(layouts)
    }
    val errorLayout = layouts.single()
    assertTrue(errorLayout.lineCount > 1)
    assertFalse(errorLayout.hasVisualOverflow)
    assertEquals(SECTION_TITLE_ERROR.length, errorLayout.getLineEnd(errorLayout.lineCount - 1))
    assertEquals(offsets, verticalOffsets(title, controls))
  }

  @Test
  fun saveShowsProgressAndAllowsRetryAfterFailure() {
    val viewModel = RecordingLoreEditor()
    var saved = 0
    composeTestRule.setContent { ThemedLoreEditor(viewModel, onSaved = { saved++ }) }
    val list = composeTestRule.onNodeWithTag(C.Tag.edit_lore_list)
    val save = composeTestRule.onNodeWithTag(C.Tag.edit_lore_save)
    list.performScrollToKey("save")
    save.assertIsEnabled().performClick()
    composeTestRule.runOnIdle {
      // The lore editor passes the default lore name from strings.xml.
      assertEquals(listOf("New lore"), viewModel.saveRequests)
      viewModel.uiState.value = viewModel.uiState.value.copy(isSaving = true)
    }

    save.assertIsNotEnabled()
    composeTestRule
        .onNode(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo) and
                hasAnyAncestor(hasTestTag(C.Tag.edit_lore_save)),
            useUnmergedTree = true,
        )
        .assertIsDisplayed()
    composeTestRule.runOnIdle {
      viewModel.uiState.value =
          viewModel.uiState.value.copy(isSaving = false, error = EditFileError.SAVE_ERROR)
    }
    list.performScrollToKey("error")
    composeTestRule
        .onNodeWithTag(C.Tag.edit_lore_error)
        .assertTextContains("Unable to save this file.")
    composeTestRule.runOnIdle { assertEquals(0, saved) }

    save.assertIsEnabled().performClick()
    composeTestRule.runOnIdle {
      assertEquals(listOf("New lore", "New lore"), viewModel.saveRequests)
      viewModel.uiState.value = viewModel.uiState.value.copy(error = null, isSaved = true)
    }
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_error).assertDoesNotExist()
    composeTestRule.runOnIdle { assertEquals(1, saved) }
  }

  @Test
  // A tall window, so every field of the list is composed without scrolling.
  @Config(qualifiers = "w411dp-h1600dp")
  fun textFieldsAskTheKeyboardToCapitalizeSentences() {
    val section = LoreSection("history", "History", "First settlements")
    composeTestRule.setContent {
      ThemedLoreEditor(RecordingLoreEditor(LoreFile("The Kingdom", listOf(section))))
    }

    assertEquals(
        emptyList<String>(),
        composeTestRule.fieldsWithoutSentenceCapitals(
            C.Tag.edit_lore_title,
            C.Tag.editLoreSectionTitle(section.sectionID),
            C.Tag.editLoreSectionDescription(section.sectionID),
            C.Tag.edit_lore_new_section_title,
            C.Tag.edit_lore_new_section_description,
        ),
    )
  }

  /** Measures control positions relative to the title so list scrolling does not affect them. */
  private fun verticalOffsets(titleTag: String, controls: List<String>): List<Dp> {
    val titleTop = composeTestRule.onNodeWithTag(titleTag).getUnclippedBoundsInRoot().top
    return controls.map {
      composeTestRule.onNodeWithTag(it).getUnclippedBoundsInRoot().top - titleTop
    }
  }

  @Test
  fun newSectionInputSurvivesScreenRecreation() {
    val file = longLore.copy(content = """{"version":1,"type":"lore","title":"The Kingdom"}""")
    val viewModel = loadLore(file)
    val restorationTester = StateRestorationTester(composeTestRule)
    restorationTester.setContent { ThemedLoreEditor(viewModel) }
    enterSectionDraft(title = "Geography", description = "Mountains")
    restorationTester.emulateSavedInstanceStateRestore()

    composeTestRule.onNodeWithTag(C.Tag.edit_lore_list).performScrollToKey("add-section")
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_new_section_title).assertTextContains("Geography")
    composeTestRule
        .onNodeWithTag(C.Tag.edit_lore_new_section_description)
        .assertTextContains("Mountains")
  }

  /**
   * Renders the editor with the app's light theme and the test's connectivity and save callbacks.
   */
  @Composable
  private fun ThemedLoreEditor(
      viewModel: EditFileInterfaceVM,
      isOnline: Boolean = true,
      onBack: () -> Unit = {},
      onSaved: () -> Unit = {},
  ) {
    SampleAppTheme(darkTheme = false) {
      CompositionLocalProvider(LocalIsOnline provides isOnline) {
        EditFileLore(viewModel = viewModel, onBack = onBack, onSaved = onSaved)
      }
    }
  }

  /** Finds the error under the title [tag]. */
  private fun sectionTitleError(tag: String) =
      composeTestRule.onNode(
          hasText(SECTION_TITLE_ERROR) and hasAnyAncestor(hasTestTag(tag)),
          useUnmergedTree = true,
      )

  /** Scrolls to the new section form and fills its [title] and [description] fields. */
  private fun enterSectionDraft(title: String, description: String) {
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_list).performScrollToKey("add-section")
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_new_section_title).performTextReplacement(title)
    composeTestRule
        .onNodeWithTag(C.Tag.edit_lore_new_section_description)
        .performTextReplacement(description)
  }

  /** Loads [file] from [repository] and waits for editable content. */
  private fun loadLore(
      file: JDRFile,
      repository: NavigationWorkspaceRepository = NavigationWorkspaceRepository(listOf(file)),
  ): EditFileViewModel {
    val viewModel =
        EditFileViewModel(
            repository,
            FakeUserGroupsRepository(),
            FakeAuthRepository(),
        )
    viewModel.loadFile(file.id)
    composeTestRule.waitUntil(TIMEOUT_MILLIS) { viewModel.uiState.value.lore != null }
    return viewModel
  }

  /**
   * Edits the first section and taps Back so the discard dialog opens, then recreates the screen as
   * a rotation would, with the same view model, and checks the dialog is shown again.
   *
   * @return the edited section's description field.
   */
  private fun openDiscardDialogThenRecreateScreen(
      viewModel: EditFileViewModel,
      onBack: () -> Unit,
  ): SemanticsNodeInteraction {
    val restorationTester = StateRestorationTester(composeTestRule)
    restorationTester.setContent { ThemedLoreEditor(viewModel, onBack = onBack) }
    val description =
        composeTestRule.onNodeWithTag(C.Tag.editLoreSectionDescription(FIRST_SECTION_ID))
    description.performTextReplacement(EDITED_SECTION_TEXT)
    composeTestRule.onNodeWithTag(C.Tag.edit_lore_back).performClick()
    composeTestRule.onNodeWithTag(C.Tag.edit_file_discard_dialog).assertIsDisplayed()

    restorationTester.emulateSavedInstanceStateRestore()

    composeTestRule.onNodeWithTag(C.Tag.edit_file_discard_dialog).assertIsDisplayed()
    return description
  }

  /** Records screen actions and supplies the resulting state so the screen can render it. */
  private class RecordingLoreEditor(lore: LoreFile = LoreFile("The Kingdom", emptyList())) :
      EditFileInterfaceVM by EditFileViewModel(
          NavigationWorkspaceRepository(),
          FakeUserGroupsRepository(),
          FakeAuthRepository(),
      ) {
    override val uiState = MutableStateFlow(EditFileUiState(lore = lore))
    val titleEdits = mutableListOf<String>()
    val descriptionEdits = mutableListOf<String>()
    var confirmations = 0
      private set

    /** The default file name passed with each save request. */
    val saveRequests = mutableListOf<String>()

    override fun saveJDRfile(defaultName: String) {
      saveRequests += defaultName
    }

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
                  mapOf(EditFileField.NewLoreSectionTitle to EditFileError.LORE_SECTION_TITLE_ERROR)
          )
    }
  }

  private companion object {
    const val LORE_ID = "lore-1"
    const val SECTION_COUNT = 12
    const val SECTION_TITLE_ERROR = "Section title cannot be empty."
    const val TIMEOUT_MILLIS = 2_000L

    /** The section shown first in [longLore], so it is on screen without scrolling. */
    const val FIRST_SECTION_ID = "s1"
    const val EDITED_SECTION_TEXT = "The chapter, rewritten."
    const val NEW_SECTION_TITLE = "Geography"
    const val EDITED_TITLE = "The Empire"
  }
}
