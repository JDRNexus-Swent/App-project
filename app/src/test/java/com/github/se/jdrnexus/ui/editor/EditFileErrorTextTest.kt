// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.editor

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditFileErrorTextTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun everyEditFileErrorShowsItsOwnSentence() {
    val shown = mutableMapOf<EditFileError, String>()

    composeTestRule.setContent { EditFileError.entries.forEach { shown[it] = it.text() } }
    composeTestRule.waitForIdle()

    assertEquals(SENTENCE_OF_EACH_ERROR, shown)
  }

  private companion object {
    /** The exact sentence the sheet editor shows for each [EditFileError]. */
    val SENTENCE_OF_EACH_ERROR =
        mapOf(
            EditFileError.ACTION_NOT_FOUND_ERROR to "Action not found.",
            EditFileError.ACTION_NAME_ERROR to "Action name cannot be empty.",
            EditFileError.CHARACTER_REQUIRED_ERROR to "Load a character file before editing.",
            EditFileError.CURRENT_HP_ERROR to "Current HP must be a non-negative number.",
            EditFileError.CURRENT_HP_EXCEEDS_MAX_ERROR to "Current HP cannot exceed maximum HP.",
            EditFileError.FILE_NOT_FOUND to "File not found.",
            EditFileError.FOLDER_ERROR to "Folders cannot be edited as files.",
            EditFileError.INVALID_JSON_ERROR to "Unable to read this file. Check its JSON format.",
            EditFileError.LOAD_BEFORE_SAVE_ERROR to "Load a file before saving.",
            EditFileError.LOAD_ERROR to "Unable to load this file.",
            EditFileError.LORE_REQUIRED_ERROR to "Load a lore file before editing.",
            EditFileError.MAX_HP_ERROR to "Maximum HP must be a non-negative number.",
            EditFileError.SAVE_ERROR to "Unable to save this file.",
            EditFileError.READ_ONLY_ERROR to "You cannot edit a file you do not own.",
            EditFileError.SECTION_NOT_FOUND_ERROR to "Section not found.",
            EditFileError.STAT_NOT_FOUND_ERROR to "Stat not found.",
            EditFileError.STAT_NAME_ERROR to "Stat name cannot be empty.",
            EditFileError.STAT_VALUE_ERROR to "Stat value must be a finite number.",
            EditFileError.LORE_SECTION_TITLE_ERROR to "Section title cannot be empty.",
            EditFileError.SERIALIZATION_FAILED to "Unable to serialize this file.",
            EditFileError.OFFLINE to "The connection was lost. Try again.",
        )
  }
}
