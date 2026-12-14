// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.bounds
import com.github.se.jdrnexus.utils.textLayout
import java.time.LocalDateTime
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
class UpcomingSessionsSectionTest {
  @get:Rule val composeTestRule = createComposeRule()
  private val defaultLocale = Locale.getDefault()

  @After
  fun restoreLocale() {
    Locale.setDefault(defaultLocale)
  }

  private fun session(index: Int, isGameMaster: Boolean = false) =
      UpcomingSession(
          groupId = "group-$index",
          groupName = "Campaign $index",
          isGameMaster = isGameMaster,
          dateTime = LocalDateTime.of(2026, 12, 10 + index, 19, 30),
          placeName = "Place $index",
          imageRes = defaultSessionImage("$index"),
      )

  private fun show(state: UpcomingSessionsState, landscape: Boolean = false) {
    composeTestRule.setContent { SampleAppTheme { UpcomingSessionsSection(state, landscape) } }
  }

  private fun card(index: Int) = composeTestRule.onNodeWithTag(C.Tag.homeUpcomingCard(index))

  @Test
  fun loadingShowsAProgressPlaceholder() {
    // The spinner animates forever, so the clock is paused before it appears.
    composeTestRule.mainClock.autoAdvance = false
    show(UpcomingSessionsState.Loading)
    composeTestRule.mainClock.advanceTimeBy(100)

    composeTestRule.onNodeWithTag(C.Tag.home_upcoming_loading).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.home_upcoming_empty).assertCountEquals(0)
  }

  @Test
  fun emptyShowsNoSessionPlanned() {
    show(UpcomingSessionsState.Empty)

    composeTestRule.onNodeWithTag(C.Tag.home_upcoming_empty).assertIsDisplayed()
    composeTestRule.onNodeWithText("No session planned").assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.home_upcoming_loading).assertCountEquals(0)
  }

  @Test
  fun sessionFailureShowsAnErrorInsteadOfAnEmptySchedule() {
    show(UpcomingSessionsState.Error)

    composeTestRule.onNodeWithTag(C.Tag.home_upcoming_error).assertIsDisplayed()
    composeTestRule.onNodeWithText("Couldn't load upcoming sessions").assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.home_upcoming_empty).assertCountEquals(0)
  }

  @Test
  fun cardShowsGroupNameRoleDateTimeAndPlace() {
    Locale.setDefault(Locale.US)
    show(UpcomingSessionsState.Sessions(listOf(session(1, isGameMaster = true))))

    card(0).assertIsDisplayed()
    composeTestRule.onNodeWithText("Campaign 1").assertIsDisplayed()
    composeTestRule.onNodeWithText("GameMaster").assertIsDisplayed()
    composeTestRule.onNodeWithText("Dec 11, 2026", substring = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("7:30", substring = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("Place 1").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.home_upcoming_image, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  @Test
  fun eachCardShowsItsOwnRoleBadge() {
    show(UpcomingSessionsState.Sessions(listOf(session(1, isGameMaster = true), session(2))))

    composeTestRule.onNodeWithText("GameMaster").assertExists()
    composeTestRule.onNodeWithText("Player").assertExists()
    composeTestRule.onNodeWithText("Campaign 2").assertExists()
    composeTestRule.onNodeWithText("Place 2").assertExists()
  }

  @Test
  fun singleSessionCardFillsTheFullWidth() {
    show(UpcomingSessionsState.Sessions(listOf(session(1))))

    assertEquals(
        composeTestRule.bounds(C.Tag.home_upcoming_pager).width,
        composeTestRule.bounds(C.Tag.homeUpcomingCard(0)).width,
    )
  }

  @Test
  fun twoSessionsShowTheSecondCardPartlyVisible() {
    show(UpcomingSessionsState.Sessions(listOf(session(1), session(2))))

    val pager = composeTestRule.bounds(C.Tag.home_upcoming_pager)
    val first = composeTestRule.bounds(C.Tag.homeUpcomingCard(0))
    val second = composeTestRule.bounds(C.Tag.homeUpcomingCard(1))
    assertTrue(first.width < pager.width)
    assertTrue(second.left < pager.right)
    assertTrue(second.right > pager.right)
  }

  @Test
  fun lastCardEndsAtThePagersRightEdge() {
    show(UpcomingSessionsState.Sessions(listOf(session(1), session(2))))

    composeTestRule.onNodeWithTag(C.Tag.home_upcoming_pager).performTouchInput { swipeLeft() }
    composeTestRule.waitForIdle()

    val pager = composeTestRule.bounds(C.Tag.home_upcoming_pager)
    assertEquals(pager.right, composeTestRule.bounds(C.Tag.homeUpcomingCard(1)).right)
  }

  @Test
  fun allDefaultImagesRender() {
    // One card per image: a malformed vector drawable throws when it is first drawn.
    val items = (0..5).map { session(it) }
    show(UpcomingSessionsState.Sessions(items))

    composeTestRule
        .onAllNodesWithTag(C.Tag.home_upcoming_image, useUnmergedTree = true)
        .assertCountEquals(items.size)
  }

  @Test
  fun aCoverIsDrawnOverTheDefaultPictureOnlyWhenTheGroupHasOne() {
    // The default picture stays under the cover, so it shows while the cover loads or fails.
    val withCover = session(1).copy(coverUrl = "https://storage.test/cover")
    show(UpcomingSessionsState.Sessions(listOf(withCover, session(2))))

    composeTestRule
        .onAllNodesWithTag(C.Tag.home_upcoming_image, useUnmergedTree = true)
        .assertCountEquals(2)
    composeTestRule
        .onAllNodesWithTag(C.Tag.home_upcoming_cover, useUnmergedTree = true)
        .assertCountEquals(1)
  }

  @Test
  fun landscapeShowsTheSameCards() {
    show(UpcomingSessionsState.Sessions(listOf(session(1), session(2))), landscape = true)

    card(0).assertIsDisplayed()
    composeTestRule.onNodeWithText("Campaign 1").assertIsDisplayed()
    // The picture sits beside the text, not above it.
    val name =
        composeTestRule
            .onNodeWithText("Campaign 1", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
    val firstImage =
        composeTestRule
            .onAllNodesWithTag(C.Tag.home_upcoming_image, useUnmergedTree = true)[0]
            .getUnclippedBoundsInRoot()
    assertTrue(firstImage.right <= name.left)
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun landscapeDateAndTimeFitsWithTwoSessions() {
    Locale.setDefault(Locale.US)
    composeTestRule.setContent {
      SampleAppTheme {
        Box(Modifier.width(316.dp)) {
          UpcomingSessionsSection(
              UpcomingSessionsState.Sessions(listOf(session(1), session(2))),
              landscape = true,
          )
        }
      }
    }

    val date =
        composeTestRule.onNodeWithText("Dec 11, 2026", substring = true, useUnmergedTree = true)
    assertFalse(date.textLayout().hasVisualOverflow)
  }
}
