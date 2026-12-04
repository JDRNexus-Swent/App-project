// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScreenResTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun divideWithDiamondsAppliesTheCallersModifierToItsRow() {
    composeTestRule.setContent {
      DivideWithDiamonds(
          color = Color.Black,
          modifier = Modifier.testTag(DIVIDER_TAG).width(DIVIDER_WIDTH),
      )
    }

    composeTestRule
        .onNodeWithTag(DIVIDER_TAG)
        .assertIsDisplayed()
        .assertWidthIsEqualTo(DIVIDER_WIDTH)
  }

  private companion object {
    /** Set by this test on the divider, so it is not one of the app's tags. */
    const val DIVIDER_TAG = "divider_under_test"
    val DIVIDER_WIDTH = 120.dp
  }
}
