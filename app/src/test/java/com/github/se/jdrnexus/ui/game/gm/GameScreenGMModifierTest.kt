// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.game.gm

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.FakeConnectivityRepository
import com.github.se.jdrnexus.utils.FakeGameSessionRepository
import com.github.se.jdrnexus.utils.GroupFilesWorkspaceRepository
import com.github.se.jdrnexus.utils.NavigationGroupRepository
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
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false) {
        GameScreenGMContent(
            uiState = GameViewModelGMUiState(),
            modifier = Modifier.testTag(ROOT),
        )
      }
    }

    composeTestRule
        .onNode(hasTestTag(C.Tag.game_gm_list) and hasAnyAncestor(hasTestTag(ROOT)))
        .assertExists()
  }

  @Test
  fun anOpenDocumentIsInsideTheGivenModifier() {
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false) {
        GameScreenGMContent(
            uiState = GameViewModelGMUiState(groupDocuments = listOf(document)),
            modifier = Modifier.testTag(ROOT),
        )
      }
    }
    val documentTag = C.Tag.gameGmDocument(document.id)
    composeTestRule.onNodeWithTag(C.Tag.game_gm_list).performScrollToNode(hasTestTag(documentTag))
    composeTestRule.onNodeWithTag(documentTag).performClick()

    composeTestRule
        .onNode(hasText(document.name) and hasAnyAncestor(hasTestTag(ROOT)))
        .assertExists()
    composeTestRule.onNodeWithTag(C.Tag.game_gm_list).assertDoesNotExist()
  }

  @Test
  fun theScreenPassesItsModifierOn() {
    val viewModel =
        GameViewModelGMViewModel(
            FakeGameSessionRepository(),
            GroupFilesWorkspaceRepository(),
            NavigationGroupRepository(CampaignGroup(id = "group-1", gameMasterId = "gm")),
            "group-1",
            FakeConnectivityRepository(isOnline = true),
        )
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false) {
        GameScreenGM(viewModel = viewModel, modifier = Modifier.testTag(ROOT))
      }
    }

    composeTestRule
        .onNode(hasTestTag(C.Tag.game_gm_list) and hasAnyAncestor(hasTestTag(ROOT)))
        .assertExists()
  }

  private companion object {
    const val ROOT = "gm-screen-root"
  }
}
