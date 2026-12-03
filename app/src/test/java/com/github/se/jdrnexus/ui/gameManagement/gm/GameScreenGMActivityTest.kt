// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.gm

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The activity section of the GM game screen: the same feed states as the player screen. */
@RunWith(AndroidJUnit4::class)
class GameScreenGMActivityTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  @Test
  fun feedNotLoadedYetShowsProgressInsteadOfNoRollsYet() {
    setContent(GameViewModelGMUiState())

    scrollTo(C.Tag.game_activity_loading).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.game_activity_empty).assertCountEquals(0)
  }

  @Test
  fun feedFailureShowsTheErrorInItsSection() {
    setContent(GameViewModelGMUiState(activityFeed = emptyList(), activityFeedFailed = true))

    scrollTo(C.Tag.game_activity_error).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.game_activity_empty).assertCountEquals(0)
  }

  private fun setContent(state: GameViewModelGMUiState) {
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false) { GameScreenGMContent(uiState = state) }
    }
  }

  private fun scrollTo(tag: String) =
      composeTestRule.onNodeWithTag(C.Tag.game_gm_list).performScrollToNode(hasTestTag(tag)).let {
        composeTestRule.onNodeWithTag(tag)
      }
}
