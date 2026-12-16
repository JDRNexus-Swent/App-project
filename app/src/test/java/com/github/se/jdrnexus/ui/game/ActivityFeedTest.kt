// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.game

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ActivityFeedTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()

  @Test
  fun eachEntryShowsThePlayerTheActionAndTheResultOnOneLine() {
    setContent(
        listOf(
            ActivityItem("roll", "Mira", "Rolled D20 with modifier 3", "17"),
            ActivityItem("door", "Tomas", "Opened the door", null),
        )
    )

    composeTestRule.onNodeWithText("Mira · Rolled D20 with modifier 3 (17)").assertIsDisplayed()
    composeTestRule.onNodeWithText("Tomas · Opened the door").assertIsDisplayed()
  }

  @Test
  fun diceRollEntryShowsTheDieAndTheModifierInTheRollSentence() {
    setContent(
        listOf(
            ActivityItem("roll", "Mira", "", "17", diceType = "D20", modifier = 3),
            ActivityItem("malus", "Tomas", "", "1", diceType = "D6", modifier = -2),
        )
    )

    composeTestRule.onNodeWithText("Mira · Rolled D20 with modifier 3 (17)").assertIsDisplayed()
    composeTestRule.onNodeWithText("Tomas · Rolled D6 with modifier -2 (1)").assertIsDisplayed()
  }

  @Test
  fun unnamedPlayerIsShownWithTheUnknownPlayerName() {
    setContent(
        listOf(
            ActivityItem("roll", "", "", "4", diceType = "D4", modifier = 0),
            ActivityItem("door", " ", "Opened the door", null),
        )
    )

    composeTestRule
        .onNodeWithText("Unknown Player · Rolled D4 with modifier 0 (4)")
        .assertIsDisplayed()
    composeTestRule.onNodeWithText("Unknown Player · Opened the door").assertIsDisplayed()
  }

  @Test
  fun entriesKeepTheGivenNewestFirstOrderAndOnlyTheNewestAreShown() {
    val feed =
        (ACTIVITY_FEED_MAX_ENTRIES + 1 downTo 1).map {
          ActivityItem("a$it", "Mira", "Rolled", null)
        }
    setContent(feed)

    val entryTags = feed.map { C.Tag.gameActivity(it.id) }.toSet()
    val shownTags =
        composeTestRule
            .onAllNodes(
                SemanticsMatcher("is an activity entry") {
                  it.config.getOrNull(SemanticsProperties.TestTag) in entryTags
                }
            )
            .fetchSemanticsNodes()
            .map { it.config[SemanticsProperties.TestTag] }

    assertEquals(
        listOf("a9", "a8", "a7", "a6", "a5", "a4", "a3", "a2").map(C.Tag::gameActivity),
        shownTags,
    )
  }

  @Test
  fun feedNotLoadedYetShowsProgressInsteadOfTheEmptyMessage() {
    setContent(null)

    composeTestRule.onNodeWithTag(C.Tag.game_activity_loading).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.game_activity_empty).assertCountEquals(0)
  }

  @Test
  fun emptyFeedSaysThereAreNoRollsYet() {
    setContent(emptyList())

    composeTestRule
        .onNodeWithTag(C.Tag.game_activity_empty)
        .assertTextEquals(context.getString(R.string.game_activity_empty))
    composeTestRule.onAllNodesWithTag(C.Tag.game_activity_error).assertCountEquals(0)
  }

  @Test
  fun failedFeedShowsItsErrorInsteadOfTheEmptyMessage() {
    setContent(emptyList(), loadFailed = true)

    composeTestRule
        .onNodeWithTag(C.Tag.game_activity_error)
        .assertTextEquals(context.getString(R.string.game_activity_error))
    composeTestRule.onAllNodesWithTag(C.Tag.game_activity_empty).assertCountEquals(0)
  }

  private fun setContent(entries: List<ActivityItem>?, loadFailed: Boolean = false) {
    composeTestRule.setContent { SampleAppTheme { ActivityFeed(entries, loadFailed = loadFailed) } }
  }
}
