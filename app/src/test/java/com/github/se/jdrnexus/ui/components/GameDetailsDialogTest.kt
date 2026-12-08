// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Covers the game details popup shared by the Map and the Campaigns screen. */
@RunWith(AndroidJUnit4::class)
class GameDetailsDialogTest {
  @get:Rule val composeTestRule = createComposeRule()

  private var dismissals = 0

  private fun setContent(
      description: String = "An old lantern beneath the city.",
      placeLine: String? = "EPFL · 1.2 km from you",
      isMember: Boolean = false,
      actions: @Composable ColumnScope.() -> Unit = {},
  ) = composeTestRule.setContent {
    SampleAppTheme(darkTheme = false) {
      GameDetailsDialog(
          title = "The Sunken Crown",
          description = description,
          placeLine = placeLine,
          isMember = isMember,
          onDismiss = { dismissals++ },
          actions = actions,
      )
    }
  }

  @Test
  fun theActionsAreShownBelowTheDescription() {
    setContent { Text("Join group") }

    composeTestRule.onNodeWithText("Join group").assertIsDisplayed()
    val description =
        composeTestRule.onNodeWithTag(C.Tag.game_details_description).fetchSemanticsNode()
    val action = composeTestRule.onNodeWithText("Join group").fetchSemanticsNode()
    assertTrue(action.boundsInRoot.top >= description.boundsInRoot.bottom)
  }

  @Test
  fun showsTheTitlePlaceAndDescription() {
    setContent()

    composeTestRule.onNodeWithText("The Sunken Crown").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.game_details_place)
        .assertTextEquals("EPFL · 1.2 km from you")
    composeTestRule.onNodeWithText("About the adventure").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.game_details_description)
        .assertTextEquals("An old lantern beneath the city.")
  }

  @Test
  fun withoutAPlaceLineNoPlaceIsShown() {
    setContent(placeLine = null)

    composeTestRule.onAllNodesWithTag(C.Tag.game_details_place).assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.game_details_description).assertIsDisplayed()
  }

  @Test
  fun aBlankDescriptionSaysTheGameMasterHasNotWrittenOne() {
    setContent(description = "  ")

    composeTestRule
        .onNodeWithTag(C.Tag.game_details_description)
        .assertTextEquals("The Game Master hasn't written a description yet.")
  }

  @Test
  fun aMemberSeesTheMemberLineAndNoOneSeesAJoinButton() {
    setContent(isMember = true)

    composeTestRule
        .onNodeWithTag(C.Tag.game_details_member)
        .assertTextEquals("You're a member of this group.")
    composeTestRule.onAllNodesWithText("Join group").assertCountEquals(0)
  }

  @Test
  fun aNonMemberSeesNoMemberLine() {
    setContent(isMember = false)

    composeTestRule.onAllNodesWithTag(C.Tag.game_details_member).assertCountEquals(0)
  }

  @Test
  fun closeCallsOnDismiss() {
    setContent()

    composeTestRule.onNodeWithTag(C.Tag.game_details_close).performClick()

    assertEquals(1, dismissals)
  }
}
