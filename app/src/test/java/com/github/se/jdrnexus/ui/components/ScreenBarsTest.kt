// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.textLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
class ScreenBarsTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun sharedBarsRenderInBothThemesAndDispatchActions() {
    var darkTheme by mutableStateOf(false)
    var backClicks = 0
    var selectedTab = ""

    composeTestRule.setContent {
      SampleAppTheme(darkTheme = darkTheme) {
        Column {
          AppTopBar(title = "Screen", onBack = { backClicks++ })
          ScreenBottomBar(selectedTab = "Files", onTabSelected = { selectedTab = it })
        }
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.shared_top_bar).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()
    composeTestRule.onNodeWithTag(C.Tag.shared_bottom_bar).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("files")).assertIsSelected()
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("map")).performClick()
    assertEquals(1, backClicks)
    assertEquals("Map", selectedTab)

    composeTestRule.runOnIdle { darkTheme = true }
    composeTestRule.onNodeWithTag(C.Tag.shared_top_bar).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.shared_bottom_bar).assertIsDisplayed()
  }

  @Test
  // Native graphics: the default Robolectric text layout does not cut lines with an ellipsis.
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun aLongTitleStaysOnOneLineAndIsCut() {
    val title = "A very long group name ".repeat(10)
    composeTestRule.setContent { SampleAppTheme { AppTopBar(title = title, onBack = {}) } }

    val layout = composeTestRule.onNodeWithText(title, useUnmergedTree = true).textLayout()

    assertEquals(1, layout.lineCount)
    assertTrue(layout.isLineEllipsized(0))
    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).assertIsDisplayed()
  }

  @Test
  fun topBarShowsTheOfflineBannerOnlyWhileOffline() {
    var isOnline by mutableStateOf(true)
    composeTestRule.setContent {
      SampleAppTheme {
        CompositionLocalProvider(LocalIsOnline provides isOnline) { AppTopBar(title = "Screen") }
      }
    }
    composeTestRule.onNodeWithTag(C.Tag.offline_banner, useUnmergedTree = true).assertDoesNotExist()

    composeTestRule.runOnIdle { isOnline = false }

    composeTestRule.onNodeWithTag(C.Tag.shared_top_bar).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.offline_banner, useUnmergedTree = true).assertIsDisplayed()
  }

  @Test
  fun disabledBottomBarDoesNotDispatchTabActions() {
    var tabSelected = false
    composeTestRule.setContent {
      SampleAppTheme {
        ScreenBottomBar(
            selectedTab = "Campaigns",
            onTabSelected = { tabSelected = true },
            enabled = false,
        )
      }
    }

    listOf("home", "campaigns", "files", "map").forEach { tab ->
      composeTestRule.onNodeWithTag(C.Tag.bottomTab(tab)).assertIsNotEnabled()
    }
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("campaigns")).assertIsSelected()
    composeTestRule.onNodeWithTag(C.Tag.bottomTab("home")).performClick()
    assertEquals(false, tabSelected)
  }
}
