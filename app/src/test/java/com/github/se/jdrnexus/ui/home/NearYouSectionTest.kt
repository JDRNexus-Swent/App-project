// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.se.jdrnexus.ui.home

import android.Manifest
import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.textLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
class NearYouSectionTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val permissionChecks = mutableListOf<Boolean>()
  private var mapOpened = 0
  private var retries = 0

  private fun show(state: NearYouState) {
    composeTestRule.setContent {
      SampleAppTheme {
        NearYouSection(
            state = state,
            onLocationPermissionChecked = { permissionChecks += it },
            onOpenMap = { mapOpened++ },
            onRetry = { retries++ },
        )
      }
    }
  }

  private fun assertOnlyShown(vararg tags: String) {
    val all =
        listOf(
            C.Tag.near_you_loading,
            C.Tag.near_you_empty,
            C.Tag.near_you_location_off,
            C.Tag.near_you_offline,
            C.Tag.near_you_error,
        )
    all.forEach { tag ->
      composeTestRule.onAllNodesWithTag(tag).assertCountEquals(if (tag in tags) 1 else 0)
    }
  }

  @Test
  fun loadingShowsOnlyThePlaceholder() {
    composeTestRule.mainClock.autoAdvance = false
    show(NearYouState.Loading)

    assertOnlyShown(C.Tag.near_you_loading)
  }

  @Test
  fun loadedShowsOneRowPerAdventureWithGameMasterAndDistance() {
    show(
        NearYouState.Loaded(
            listOf(
                NearYouAdventure("a", "Dragon Keep", "Morgane", 1.24),
                NearYouAdventure("b", "Ghost Ship", "Leo", 3.0),
                NearYouAdventure("c", "Iron Peak", "Ana", 4.96),
            )
        )
    )

    composeTestRule.onNodeWithTag(C.Tag.nearYouAdventure("a")).assertTextContains("Dragon Keep")
    composeTestRule.onNodeWithTag(C.Tag.nearYouAdventure("a")).assertTextContains("GM Morgane")
    composeTestRule.onNodeWithTag(C.Tag.nearYouAdventure("a")).assertTextContains("1.2 km from you")
    composeTestRule.onNodeWithTag(C.Tag.nearYouAdventure("b")).assertTextContains("3.0 km from you")
    composeTestRule.onNodeWithTag(C.Tag.nearYouAdventure("c")).assertIsDisplayed()
    assertOnlyShown()
  }

  @Test
  fun aGameMasterWithoutANameIsCalledGameMaster() {
    show(NearYouState.Loaded(listOf(NearYouAdventure("a", "Dragon Keep", "", 1.0))))

    composeTestRule.onNodeWithTag(C.Tag.nearYouAdventure("a")).assertTextContains("GM Game Master")
  }

  @Test
  fun emptyLoadedListShowsTheNoAdventureText() {
    show(NearYouState.Loaded(emptyList()))

    assertOnlyShown(C.Tag.near_you_empty)
    composeTestRule.onNodeWithText("No adventures within 10 km").assertIsDisplayed()
  }

  @Test
  fun locationOffShowsTheTextAndTheButtonOpensTheMap() {
    show(NearYouState.LocationOff)

    assertOnlyShown(C.Tag.near_you_location_off)
    composeTestRule.onNodeWithTag(C.Tag.near_you_open_map).performClick()

    assertEquals(1, mapOpened)
  }

  @Test
  fun everyStateShowsOneSeeMoreButtonThatOpensTheMap() {
    val states =
        listOf(
            NearYouState.Loading,
            NearYouState.Loaded(listOf(NearYouAdventure("a", "Dragon Keep", "Morgane", 1.0))),
            NearYouState.Loaded(emptyList()),
            NearYouState.LocationOff,
            NearYouState.Offline,
            NearYouState.Error(NearYouError.LOAD_FAILED),
        )
    var shown by mutableStateOf<NearYouState>(NearYouState.Loading)
    composeTestRule.mainClock.autoAdvance = false
    composeTestRule.setContent {
      SampleAppTheme {
        NearYouSection(
            state = shown,
            onLocationPermissionChecked = {},
            onOpenMap = { mapOpened++ },
            onRetry = {},
        )
      }
    }

    states.forEachIndexed { index, state ->
      shown = state
      composeTestRule.mainClock.advanceTimeByFrame()
      composeTestRule.onAllNodesWithTag(C.Tag.near_you_open_map).assertCountEquals(1)
      composeTestRule.onNodeWithTag(C.Tag.near_you_open_map).assertTextEquals("See more")
      composeTestRule.onNodeWithTag(C.Tag.near_you_open_map).performClick()
      assertEquals("$state", index + 1, mapOpened)
    }
  }

  @Test
  fun offlineShowsTheConnectionTextWithoutRetry() {
    show(NearYouState.Offline)

    assertOnlyShown(C.Tag.near_you_offline)
    composeTestRule.onAllNodesWithTag(C.Tag.near_you_retry).assertCountEquals(0)
  }

  @Test
  fun locationErrorShowsItsTextAndRetryCallsBack() {
    show(NearYouState.Error(NearYouError.LOCATION_FAILED))

    assertOnlyShown(C.Tag.near_you_error)
    composeTestRule.onNodeWithText("Couldn't get your location").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.near_you_retry).performClick()

    assertEquals(1, retries)
  }

  @Test
  fun loadErrorShowsItsOwnText() {
    show(NearYouState.Error(NearYouError.LOAD_FAILED))

    composeTestRule.onNodeWithText("Couldn't load adventures near you").assertIsDisplayed()
  }

  private fun grant(vararg permissions: String) {
    shadowOf(ApplicationProvider.getApplicationContext<Application>())
        .grantPermissions(*permissions)
  }

  @Test
  fun resumeReportsNoPermissionWhenNothingIsGranted() {
    show(NearYouState.Loading)

    assertEquals(listOf(false), permissionChecks)
  }

  @Test
  fun resumeReportsPermissionWhenOnlyCoarseIsGranted() {
    grant(Manifest.permission.ACCESS_COARSE_LOCATION)
    show(NearYouState.Loading)

    assertEquals(listOf(true), permissionChecks)
  }

  @Test
  fun resumeReportsPermissionWhenOnlyFineIsGranted() {
    grant(Manifest.permission.ACCESS_FINE_LOCATION)
    show(NearYouState.Loading)

    assertEquals(listOf(true), permissionChecks)
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun longAdventureAndGameMasterNamesEndWithAnEllipsis() {
    val adventure =
        NearYouAdventure(
            "a",
            "The Lost Mines of Phandelver",
            "Celestine of the Silver Mountains",
            1.2,
        )
    composeTestRule.setContent {
      SampleAppTheme {
        Box(Modifier.width(210.dp)) {
          NearYouSection(NearYouState.Loaded(listOf(adventure)), {}, {}, {})
        }
      }
    }

    listOf(adventure.title, adventure.gameMasterName).forEach { text ->
      val node = composeTestRule.onNodeWithText(text, substring = true, useUnmergedTree = true)
      assertTrue(node.textLayout().isLineEllipsized(0))
    }
  }
}
