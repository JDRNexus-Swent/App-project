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
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextInput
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

  /**
   * A character sheet long enough that its save button is far below the header, with [actionCount]
   * actions below its stats.
   */
  private fun longCharacter(actionCount: Int = 0) =
      JDRFile(
          id = CHARACTER_ID,
          name = "Ilyra Vane",
          type = DocumentType.CHARACTER,
          content =
              """{"version":1,"type":"character","character":{"name":"Ilyra Vane","stats":[""" +
                  (1..STAT_COUNT).joinToString(",") {
                    """{"statID":"s$it","name":"Stat $it","value":$it}"""
                  } +
                  """],"actions":[""" +
                  (1..actionCount).joinToString(",") {
                    """{"actionID":"a$it","name":"Action $it","description":"Does $it"}"""
                  } +
                  """],"hp":{"current":10,"max":10}}}""",
      )

  @Test
  fun offlineBannerShowsWhileScrolledToTheBottomAndHidesOnReconnect() {
    val viewModel =
        EditFileViewModel(
            NavigationWorkspaceRepository(listOf(longCharacter())),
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
  fun addButtonsSayWhatTheyAdd() {
    showLoadedEditor()
    val list = composeTestRule.onNodeWithTag(C.Tag.edit_character_list)

    list.performScrollToKey("add-stat")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_add_stat).assert(hasText("Add stat"))

    list.performScrollToKey("add-action")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_add_action).assert(hasText("Add action"))
  }

  @Test
  fun tappingAddStatShowsOneEmptyRowWithItsNameFocused() {
    val viewModel = showLoadedEditor()
    val list = composeTestRule.onNodeWithTag(C.Tag.edit_character_list)

    list.performScrollToKey("add-stat")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_add_stat).performClick()
    list.performScrollToKey("add-stat")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_add_stat).performClick()

    val stats = composeTestRule.runOnIdle { viewModel.uiState.value.character!!.stats }
    assertEquals(STAT_COUNT + 1, stats.size)
    val statID = stats.last().statID
    composeTestRule.onNodeWithTag(C.Tag.editCharacterStatName(statID)).assertIsFocused()
    composeTestRule.onNodeWithTag(C.Tag.editCharacterStatValue(statID)).assert(hasText(""))
    composeTestRule.onNodeWithText(STAT_NAME_ERROR).assertDoesNotExist()
  }

  @Test
  fun anAddedStatsEmptyValueFieldShowsTheZeroItSavesOnceFocused() {
    val viewModel = showLoadedEditor()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("add-stat")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_add_stat).performClick()
    val statID = composeTestRule.runOnIdle {
      viewModel.uiState.value.character!!.stats.last().statID
    }

    composeTestRule.onNodeWithTag(C.Tag.editCharacterStatValue(statID)).performClick()

    composeTestRule
        .onNodeWithTag(C.Tag.editCharacterStatValue(statID))
        .assert(hasText(""))
        .assert(hasText(VALUE_PLACEHOLDER))
  }

  @Test
  fun tappingAddActionShowsOneEmptyRowWithItsNameFocused() {
    val viewModel = showLoadedEditor()
    val list = composeTestRule.onNodeWithTag(C.Tag.edit_character_list)

    list.performScrollToKey("add-action")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_add_action).performClick()
    list.performScrollToKey("add-action")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_add_action).performClick()

    val actions = composeTestRule.runOnIdle { viewModel.uiState.value.character!!.actions }
    assertEquals(1, actions.size)
    composeTestRule
        .onNodeWithTag(C.Tag.editCharacterActionName(actions.single().actionID))
        .assertIsFocused()
    composeTestRule.onNodeWithText(ACTION_NAME_ERROR).assertDoesNotExist()
  }

  @Test
  fun tappingAddStatAtTheTopOfTheListScrollsBackToTheNewRowAndFocusesIt() {
    val viewModel = showLoadedEditor(longCharacter(actionCount = STAT_COUNT))
    // With actions below, the add button scrolls to the top of the list and the last stat is
    // above the screen.
    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("add-stat")
    composeTestRule
        .onNodeWithTag(C.Tag.editCharacterStatName("s$STAT_COUNT"))
        .assertIsNotDisplayed()

    composeTestRule.onNodeWithTag(C.Tag.edit_character_add_stat).performClick()

    val statID = composeTestRule.runOnIdle {
      viewModel.uiState.value.character!!.stats.last().statID
    }
    composeTestRule
        .onNodeWithTag(C.Tag.editCharacterStatName(statID))
        .assertIsDisplayed()
        .assertIsFocused()
  }

  @Test
  fun erasingANewStatsNameLeavesAnEmptyRowWithoutAnError() {
    val viewModel = showLoadedEditor()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("add-stat")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_add_stat).performClick()
    val statID = composeTestRule.runOnIdle {
      viewModel.uiState.value.character!!.stats.last().statID
    }

    composeTestRule.onNodeWithTag(C.Tag.editCharacterStatName(statID)).performTextInput("L")
    composeTestRule.onNodeWithTag(C.Tag.editCharacterStatName(statID)).performTextReplacement("")

    composeTestRule.onNodeWithTag(C.Tag.editCharacterStatName(statID)).assertIsFocused()
    composeTestRule.onNodeWithText(STAT_NAME_ERROR).assertDoesNotExist()
    composeTestRule.runOnIdle {
      assertEquals("", viewModel.uiState.value.character!!.stats.last().name)
    }
  }

  @Test
  fun aStatValueThatIsNotANumberShowsItsErrorWhileTheFieldIsFocused() {
    showLoadedEditor()

    composeTestRule
        .onNodeWithTag(C.Tag.editCharacterStatValue("s1"))
        .performClick()
        .performTextReplacement("-")

    composeTestRule
        .onNodeWithTag(C.Tag.editCharacterStatValue("s1"))
        .assertIsFocused()
        .assert(hasText(STAT_VALUE_ERROR))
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
  fun anAddedStatsValueErrorClearsAfterLeavingTheEmptiedField() {
    val viewModel = showLoadedEditor()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_list).performScrollToKey("add-stat")
    composeTestRule.onNodeWithTag(C.Tag.edit_character_add_stat).performClick()
    val statID = composeTestRule.runOnIdle {
      viewModel.uiState.value.character!!.stats.last().statID
    }
    composeTestRule.onNodeWithTag(C.Tag.editCharacterStatName(statID)).performTextInput("Str")

    composeTestRule
        .onNodeWithTag(C.Tag.editCharacterStatValue(statID))
        .performClick()
        .performTextInput("-")
    composeTestRule.onNodeWithTag(C.Tag.editCharacterStatValue(statID)).performTextReplacement("")
    composeTestRule.onNodeWithTag(C.Tag.editCharacterStatName(statID)).performClick()

    composeTestRule.onNodeWithTag(C.Tag.editCharacterStatValue(statID)).assert(hasText(""))
    composeTestRule.onNodeWithText(STAT_VALUE_ERROR).assertDoesNotExist()
    composeTestRule.runOnIdle { assertTrue(viewModel.uiState.value.fieldErrors.isEmpty()) }
  }

  @Test
  fun leavingAValidStatValueKeepsTheSheetsError() {
    val viewModel = showLoadedEditor()
    composeTestRule
        .onNodeWithTag(C.Tag.editCharacterStatValue("s1"))
        .performClick()
        .performTextReplacement("2")
    // An error that is not about the field, as a failed save leaves one.
    composeTestRule.runOnIdle { viewModel.updateCharacterStatValue("missing", 1.0) }

    composeTestRule.onNodeWithTag(C.Tag.edit_character_current_hp).performClick()

    composeTestRule.runOnIdle {
      assertEquals(EditFileError.STAT_NOT_FOUND_ERROR, viewModel.uiState.value.error)
    }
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
        longCharacter()
            .copy(
                content =
                    """{"version":1,"type":"character","character":{"name":"Ilyra Vane",""" +
                        """"stats":[{"statID":"s1","name":"Strength","value":1}],""" +
                        """"actions":[{"actionID":"a1","name":"Strike","description":"Hits"}],""" +
                        """"hp":{"current":10,"max":10}}}"""
            )
    val viewModel = showLoadedEditor(character)
    composeTestRule.onNodeWithTag(C.Tag.edit_character_add_stat).performClick()
    composeTestRule.onNodeWithTag(C.Tag.edit_character_add_action).performClick()
    val (newStatID, newActionID) =
        composeTestRule.runOnIdle {
          val added = viewModel.uiState.value.character!!
          added.stats.last().statID to added.actions.last().actionID
        }

    assertEquals(
        emptyList<String>(),
        composeTestRule.fieldsWithoutSentenceCapitals(
            C.Tag.edit_character_name,
            C.Tag.editCharacterStatName("s1"),
            C.Tag.editCharacterStatName(newStatID),
            C.Tag.editCharacterActionName("a1"),
            C.Tag.editCharacterActionDescription("a1"),
            C.Tag.editCharacterActionName(newActionID),
            C.Tag.editCharacterActionDescription(newActionID),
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

  @Test
  fun theNameFieldCountsTheCharactersOfTheName() {
    showLoadedEditor()

    composeTestRule.onNodeWithTag(C.Tag.edit_character_name).performTextReplacement("Aria")

    composeTestRule
        .onNodeWithTag(C.Tag.file_name_counter, useUnmergedTree = true)
        .assertTextEquals("4/50")
  }

  /** Loads [character] into a real [EditFileViewModel] and shows its editor. */
  private fun showLoadedEditor(
      character: JDRFile = longCharacter(),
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
    const val STAT_NAME_ERROR = "Stat name cannot be empty."
    const val STAT_VALUE_ERROR = "Stat value must be a finite number."
    const val ACTION_NAME_ERROR = "Action name cannot be empty."
    const val VALUE_PLACEHOLDER = "0"
  }
}
