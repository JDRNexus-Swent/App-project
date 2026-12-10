// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.map

import android.app.Application
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsOn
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
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MapHelpPagesTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Application>()

  private val pages = mapHelpPages()

  @Test
  fun pagesGoFromThePinsToJoiningAGroup() {
    assertEquals(
        listOf(
            R.string.map_help_pins_title,
            R.string.map_help_search_title,
            R.string.map_help_card_title,
            R.string.map_help_join_title,
        ),
        pages.map { it.title },
    )
    assertEquals(
        listOf(
            R.string.map_help_pins_body,
            R.string.map_help_search_body,
            R.string.map_help_card_body,
            R.string.map_help_join_body,
        ),
        pages.map { it.body },
    )
  }

  @Test
  fun everyPageHasAnIllustrationAtAQuarterOfTheWindow() {
    pages.forEach { page ->
      assertNotNull(page.illustration)
      assertEquals(0.25f, page.illustrationMaxHeightFraction)
    }
  }

  @Test
  fun pinsPageShowsEveryKindOfPinAndTheUser() {
    setIllustration(pageIndex = 0)

    // A public listing's pin, unselected and selected, and a pin of one of the user's groups.
    composeTestRule.onAllNodesWithTag(C.Tag.map_game_pin).assertCountEquals(2)
    composeTestRule.onNodeWithTag(C.Tag.map_own_game_pin).assertIsDisplayed()
    composeTestRule.onNodeWithText(context.getString(R.string.map_you)).assertIsDisplayed()
  }

  @Test
  fun searchPageShowsTheSearchBarWithItsFiltersAndHelpButton() {
    setIllustration(pageIndex = 1)

    composeTestRule
        .onNodeWithText(context.getString(R.string.map_help_example_city))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.map_available_seats_filter).assertIsOn()
    composeTestRule.onNodeWithTag(C.Tag.help_button).assertIsDisplayed()
  }

  @Test
  fun cardPageShowsTheCardOfTheExampleGame() {
    setIllustration(pageIndex = 2)

    composeTestRule
        .onNodeWithTag(C.Tag.map_selected_game_title)
        .assertTextEquals(context.getString(R.string.campaign_help_example_name))
    val gameMaster = context.getString(R.string.map_help_example_game_master)
    composeTestRule
        .onNodeWithText(context.getString(R.string.map_game_master, gameMaster))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.map_selected_game_distance).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.map_view_game_details).assertIsDisplayed()
  }

  @Test
  fun joinPageShowsTheExampleDetailsWithAnEnabledJoinButton() {
    setIllustration(pageIndex = 3)

    composeTestRule.onNodeWithTag(C.Tag.game_details_dialog).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.map_help_example_description))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.map_join_button).assertIsDisplayed().assertIsEnabled()
    composeTestRule.onNodeWithText(context.getString(R.string.map_join_group)).assertIsDisplayed()
  }

  /**
   * Renders the illustration of page [pageIndex] on its own, without
   * [com.github.se.jdrnexus.ui.help.HelpIllustration], so its parts can be found by their text and
   * tags.
   */
  private fun setIllustration(pageIndex: Int) {
    val illustration = requireNotNull(pages[pageIndex].illustration)
    composeTestRule.setContent { SampleAppTheme(darkTheme = false) { illustration() } }
  }
}
