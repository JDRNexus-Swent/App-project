// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.LocalIsOnline
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.FakeAuthRepository
import com.github.se.jdrnexus.utils.FakeUserGroupsRepository
import com.github.se.jdrnexus.utils.NavigationWorkspaceRepository
import com.github.se.jdrnexus.utils.fieldsWithoutSentenceCapitals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
class EditFileCharacterTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** A character sheet long enough that its save button is far below the header. */
  private val longCharacter =
      JDRFile(
          id = CHARACTER_ID,
          name = "Ilyra Vane",
          type = DocumentType.CHARACTER,
          content =
              """{"version":1,"type":"character","character":{"name":"Ilyra Vane","stats":[""" +
                  (1..STAT_COUNT).joinToString(",") {
                    """{"statID":"s$it","name":"Stat $it","value":$it}"""
                  } +
                  """],"actions":[],"hp":{"current":10,"max":10}}}""",
      )

  @Test
  fun offlineBannerShowsWhileScrolledToTheBottomAndHidesOnReconnect() {
    val viewModel =
        EditFileViewModel(
            NavigationWorkspaceRepository(listOf(longCharacter)),
            FakeUserGroupsRepository(),
            FakeAuthRepository(),
        )
    viewModel.loadFile(CHARACTER_ID)
    composeTestRule.waitUntil(TIMEOUT_MILLIS) { viewModel.uiState.value.character != null }
    var isOnline by mutableStateOf(true)
    composeTestRule.setContent {
      SampleAppTheme {
        CompositionLocalProvider(LocalIsOnline provides isOnline) {
          EditFileCharacter(viewModel = viewModel, onBack = {}, onSaved = {})
        }
      }
    }
    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("save")

    composeTestRule.runOnIdle { isOnline = false }

    composeTestRule.onNodeWithTag(C.Tag.offline_banner, useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_back).assertIsDisplayed()

    composeTestRule.runOnIdle { isOnline = true }

    composeTestRule.onNodeWithTag(C.Tag.offline_banner, useUnmergedTree = true).assertDoesNotExist()
  }

  @Test
  fun addButtonsDescribeConfirmingNewEntries() {
    showLoadedEditor()
    val list = composeTestRule.onNodeWithTag(C.Tag.edit_character_list)

    list.performScrollToKey("add-stat")
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_confirm_add_stat)
        .assert(hasText("Confirm new stat"))

    list.performScrollToKey("add-action")
    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_confirm_add_action)
        .assert(hasText("Confirm new action"))
  }

  @Test
  fun currentHealthPointsAboveTheMaximumStayShownWithTheirErrorAfterLeavingTheField() {
    val viewModel = showLoadedEditor()

    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_current_hp)
        .performClick()
        .performTextReplacement("25")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_max_hp).performClick()

    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_current_hp)
        .assert(hasText("25"))
        .assert(hasText("Current HP cannot exceed maximum HP."))
    composeTestRule.runOnIdle {
      assertEquals(
          mapOf(EditFileField.CharacterCurrentHp to EditFileError.CURRENT_HP_EXCEEDS_MAX_ERROR),
          viewModel.uiState.value.fieldErrors,
      )
    }
  }

  @Test
  fun aNegativeMaximumHealthPointsStayShownWithTheirErrorAfterLeavingTheField() {
    val viewModel = showLoadedEditor()

    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_max_hp)
        .performClick()
        .performTextReplacement("-5")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_current_hp).performClick()

    composeTestRule
        .onNodeWithTag(C.Tag.edit_character_max_hp)
        .assert(hasText("-5"))
        .assert(hasText("Maximum HP must be a non-negative number."))
    composeTestRule.runOnIdle {
      assertEquals(
          EditFileError.MAX_HP_ERROR,
          viewModel.uiState.value.fieldErrors[EditFileField.CharacterMaxHp],
      )
    }
  }

  @Test
  fun aStatValueThatIsNotANumberLeavesNoErrorAfterLeavingTheField() {
    val viewModel = showLoadedEditor()

    composeTestRule
        .onNodeWithTag(C.Tag.editCharacterStatValue("s1"))
        .performClick()
        .performTextReplacement("-")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_current_hp).performClick()

    composeTestRule.onNodeWithTag(C.Tag.editCharacterStatValue("s1")).assert(hasText("1.0"))
    composeTestRule.runOnIdle { assertTrue(viewModel.uiState.value.fieldErrors.isEmpty()) }
  }

  @Test
  fun aPastedStatValueThatIsNotFiniteLeavesNoErrorAfterLeavingTheField() {
    val viewModel = showLoadedEditor()

    // Kotlin parses these as NaN and Infinity, which a stat value cannot hold.
    listOf("NaN", "1e999").forEach { pasted ->
      composeTestRule
          .onNodeWithTag(C.Tag.editCharacterStatValue("s1"))
          .performClick()
          .performTextReplacement(pasted)
      composeTestRule.onNodeWithTag(C.Tag.edit_character_current_hp).performClick()

      composeTestRule.onNodeWithTag(C.Tag.editCharacterStatValue("s1")).assert(hasText("1.0"))
      composeTestRule.runOnIdle { assertTrue(viewModel.uiState.value.fieldErrors.isEmpty()) }
    }
  }

  @Test
  fun backWithoutChangesLeavesAtOnce() {
    var leaves = 0
    showLoadedEditor(onBack = { leaves++ })

    composeTestRule.onNodeWithTag(C.Tag.edit_character_back).performClick()

    composeTestRule.onNodeWithTag(C.Tag.edit_file_discard_dialog).assertDoesNotExist()
    composeTestRule.runOnIdle { assertEquals(1, leaves) }
  }

  @Test
  fun backWithChangesAsksFirstAndKeepEditingStaysOnTheSheet() {
    var leaves = 0
    showLoadedEditor(onBack = { leaves++ })
    composeTestRule.onNodeWithTag(C.Tag.edit_character_name).performTextReplacement(EDITED_NAME)

    composeTestRule.onNodeWithTag(C.Tag.edit_character_back).performClick()
    composeTestRule.onNodeWithTag(C.Tag.edit_file_discard_dialog).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.edit_file_discard_cancel).performClick()

    composeTestRule.onNodeWithTag(C.Tag.edit_file_discard_dialog).assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_name).assert(hasText(EDITED_NAME))
    composeTestRule.runOnIdle { assertEquals(0, leaves) }
  }

  @Test
  fun systemBackWithChangesAsksFirstAndDiscardLeaves() {
    var leaves = 0
    val viewModel = showLoadedEditor(onBack = { leaves++ })
    // Edited through the view model: a focused text field would take the first Back to drop focus.
    composeTestRule.runOnIdle { viewModel.updateCharacterName(EDITED_NAME) }

    Espresso.pressBack()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(C.Tag.edit_file_discard_dialog).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.edit_file_discard_confirm).performClick()

    composeTestRule.onNodeWithTag(C.Tag.edit_file_discard_dialog).assertDoesNotExist()
    composeTestRule.runOnIdle { assertEquals(1, leaves) }
  }

  @Test
  // A tall window, so every field of the list is composed without scrolling.
  @Config(qualifiers = "w411dp-h1600dp")
  fun textFieldsAskTheKeyboardToCapitalizeSentences() {
    val character =
        longCharacter.copy(
            content =
                """{"version":1,"type":"character","character":{"name":"Ilyra Vane",""" +
                    """"stats":[{"statID":"s1","name":"Strength","value":1}],""" +
                    """"actions":[{"actionID":"a1","name":"Strike","description":"Hits"}],""" +
                    """"hp":{"current":10,"max":10}}}"""
        )
    showLoadedEditor(character)

    assertEquals(
        emptyList<String>(),
        composeTestRule.fieldsWithoutSentenceCapitals(
            C.Tag.edit_character_name,
            C.Tag.editCharacterStatName("s1"),
            C.Tag.edit_character_new_stat_name,
            C.Tag.editCharacterActionName("a1"),
            C.Tag.editCharacterActionDescription("a1"),
            C.Tag.edit_character_new_action_name,
            C.Tag.edit_character_new_action_description,
        ),
    )
  }

  // A blank sheet name saves the file under the default character name from strings.xml.
  @Test
  fun savingWithABlankNameNamesTheFileNewCharacter() {
    val viewModel = showLoadedEditor()

    composeTestRule.onNodeWithTag(C.Tag.edit_character_name).performTextReplacement("")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("save")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_save).performClick()
    composeTestRule.waitUntil(TIMEOUT_MILLIS) { viewModel.uiState.value.isSaved }

    assertEquals("New character", viewModel.uiState.value.file?.name)
  }

  /** Loads [character] into a real [EditFileViewModel] and shows its editor. */
  private fun showLoadedEditor(
      character: JDRFile = longCharacter,
      onBack: () -> Unit = {},
  ): EditFileViewModel {
    val viewModel =
        EditFileViewModel(
            NavigationWorkspaceRepository(listOf(character)),
            FakeUserGroupsRepository(),
            FakeAuthRepository(),
        )
    viewModel.loadFile(CHARACTER_ID)
    composeTestRule.waitUntil(TIMEOUT_MILLIS) { viewModel.uiState.value.character != null }
    composeTestRule.setContent {
      SampleAppTheme { EditFileCharacter(viewModel = viewModel, onBack = onBack, onSaved = {}) }
    }
    return viewModel
  }

  private companion object {
    const val CHARACTER_ID = "character-1"
    const val EDITED_NAME = "Ilyra the Bold"
    const val STAT_COUNT = 12
    const val TIMEOUT_MILLIS = 2_000L
  }
}
