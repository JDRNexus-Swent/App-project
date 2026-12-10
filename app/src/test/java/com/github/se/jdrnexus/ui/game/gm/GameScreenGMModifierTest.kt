// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.game.gm

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.emptyGroupGmViewModel
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The modifier given to the Game Master screen reaches the root of whatever it shows. */
@RunWith(AndroidJUnit4::class)
class GameScreenGMModifierTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val document =
      GroupDocument(id = "notes", name = "Notes", type = DocumentType.TEXT, isHidden = false)

  @Test
  fun theSessionIsInsideTheGivenModifier() {
    setContent {
      GameScreenGMContent(uiState = GameViewModelGMUiState(), modifier = Modifier.testTag(ROOT))
    }

    nodeInsideRoot(C.Tag.game_gm_list).assertExists()
  }

  @Test
  fun anOpenDocumentIsInsideTheGivenModifier() {
    setContent {
      GameScreenGMContent(
          uiState = GameViewModelGMUiState(groupDocuments = listOf(document)),
          modifier = Modifier.testTag(ROOT),
      )
    }
    val documentTag = C.Tag.gameGmDocument(document.id)
    composeTestRule.onNodeWithTag(C.Tag.game_gm_list).performScrollToNode(hasTestTag(documentTag))
    composeTestRule.onNodeWithTag(documentTag).performClick()

    // The reader keeps its own tag under the one the caller set.
    nodeInsideRoot(C.Tag.game_gm_document_reader).assertExists()
    composeTestRule.onNodeWithTag(C.Tag.game_gm_list).assertDoesNotExist()
  }

  @Test
  fun theScreenPassesItsModifierOn() {
    val viewModel = emptyGroupGmViewModel()
    setContent { GameScreenGM(viewModel = viewModel, modifier = Modifier.testTag(ROOT)) }

    nodeInsideRoot(C.Tag.game_gm_list).assertExists()
  }

  private fun setContent(content: @Composable () -> Unit) {
    composeTestRule.setContent { SampleAppTheme(darkTheme = false) { content() } }
  }

  /** The node tagged [tag] below the root the test gave its modifier to. */
  private fun nodeInsideRoot(tag: String) =
      composeTestRule.onNode(hasTestTag(tag) and hasAnyAncestor(hasTestTag(ROOT)))

  private companion object {
    const val ROOT = "gm-screen-root"
  }
}
