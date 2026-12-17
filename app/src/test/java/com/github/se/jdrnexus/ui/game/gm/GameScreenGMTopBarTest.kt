// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.game.gm

import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Covers the top bar of the Game Master screen. */
@RunWith(AndroidJUnit4::class)
class GameScreenGMTopBarTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun topBarShowsTheHeaderAndBackLeavesTheScreen() {
    var backs = 0
    setContent(onBack = { backs++ })

    composeTestRule.onNodeWithText("Campaign \u00b7 Game Master").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()

    assertEquals(1, backs)
  }

  @Test
  fun noBackButtonWithoutABackAction() {
    setContent(onBack = null)

    composeTestRule.onAllNodesWithTag(C.Tag.shared_back_button).assertCountEquals(0)
  }

  @Test
  fun soundboardIconShowsItsDescriptionAndOnlyOpensTheSoundboard() {
    var soundboardClicks = 0
    var diceClicks = 0
    var backs = 0
    setContent(
        onBack = { backs++ },
        onDiceClick = { diceClicks++ },
        onSoundboardClick = { soundboardClicks++ },
    )

    composeTestRule
        .onNodeWithTag(C.Tag.game_gm_soundboard)
        .assertIsDisplayed()
        .assertContentDescriptionEquals("Soundboard")
        .performClick()

    assertEquals(1, soundboardClicks)
    assertEquals(0, diceClicks)
    assertEquals(0, backs)
  }

  @Test
  fun soundboardIconIsHiddenWhileADocumentIsOpenInTheReader() {
    val notes = GroupDocument("notes", "Notes", DocumentType.TEXT, isHidden = false)
    setContent(onBack = null, uiState = GameViewModelGMUiState(groupDocuments = listOf(notes)))
    composeTestRule.onNodeWithTag(C.Tag.game_gm_soundboard).assertIsDisplayed()

    composeTestRule
        .onNodeWithTag(C.Tag.game_gm_list)
        .performScrollToNode(hasTestTag(C.Tag.gameGmDocument("notes")))
    composeTestRule.onNodeWithTag(C.Tag.gameGmDocument("notes")).performClick()

    composeTestRule.onNodeWithTag(C.Tag.game_gm_document_reader).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.game_gm_soundboard).assertCountEquals(0)
  }

  private fun setContent(
      onBack: (() -> Unit)?,
      uiState: GameViewModelGMUiState = GameViewModelGMUiState(),
      onDiceClick: () -> Unit = {},
      onSoundboardClick: () -> Unit = {},
  ) {
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false) {
        GameScreenGMContent(
            uiState = uiState,
            onDiceClick = onDiceClick,
            onSoundboardClick = onSoundboardClick,
            onBack = onBack,
        )
      }
    }
  }
}
