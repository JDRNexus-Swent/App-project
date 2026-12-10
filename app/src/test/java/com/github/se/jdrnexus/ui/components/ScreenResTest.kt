// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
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

  @Test
  fun appFieldColorsDefaultsToTheSignInFieldLook() {
    lateinit var fieldColors: TextFieldColors
    composeTestRule.setContent {
      MaterialTheme(
          colorScheme =
              lightColorScheme(
                  surfaceContainerHighest = Color.Red,
                  outline = Color.Green,
                  onSecondary = Color.Blue,
                  primary = Color.Magenta,
              )
      ) {
        fieldColors = appFieldColors()
      }
    }

    composeTestRule.runOnIdle {
      assertEquals(Color.Red, fieldColors.focusedContainerColor)
      assertEquals(Color.Red, fieldColors.unfocusedContainerColor)
      assertEquals(Color.Transparent, fieldColors.disabledContainerColor)
      assertEquals(Color.Green, fieldColors.focusedIndicatorColor)
      assertEquals(Color.Green, fieldColors.unfocusedIndicatorColor)
      assertEquals(Color.Blue, fieldColors.focusedTextColor)
      assertEquals(Color.Blue, fieldColors.unfocusedTextColor)
      assertEquals(Color.Magenta, fieldColors.cursorColor)
    }
  }

  @Test
  fun appFieldColorsAppliesTheFocusedBorderDisabledBackgroundAndLabelItIsGiven() {
    lateinit var fieldColors: TextFieldColors
    composeTestRule.setContent {
      fieldColors =
          appFieldColors(
              container = Color.Transparent,
              border = Color.Gray,
              text = Color.Black,
              cursor = Color.Black,
              focusedBorder = Color.Yellow,
              disabledContainer = Color.Cyan,
              label = Color.DarkGray,
          )
    }

    composeTestRule.runOnIdle {
      assertEquals(Color.Transparent, fieldColors.focusedContainerColor)
      assertEquals(Color.Cyan, fieldColors.disabledContainerColor)
      assertEquals(Color.Yellow, fieldColors.focusedIndicatorColor)
      assertEquals(Color.Gray, fieldColors.unfocusedIndicatorColor)
      assertEquals(Color.DarkGray, fieldColors.focusedLabelColor)
      assertEquals(Color.DarkGray, fieldColors.unfocusedLabelColor)
    }
  }

  private companion object {
    /** Set by this test on the divider, so it is not one of the app's tags. */
    const val DIVIDER_TAG = "divider_under_test"
    val DIVIDER_WIDTH = 120.dp
  }
}
