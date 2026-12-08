// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.ui.gameManagement.campaigns.gameManagementColors
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeCardTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val cardTag = "homeCard"
  private val cardText = "Card content"

  @Test
  fun homeCard_showsItsContent() {
    composeTestRule.setContent {
      MaterialTheme {
        Box(modifier = Modifier.testTag(cardTag).homeCard(gameManagementColors()).padding(16.dp)) {
          Text(cardText)
        }
      }
    }

    composeTestRule.onNodeWithTag(cardTag).assertIsDisplayed()
    composeTestRule.onNodeWithText(cardText).assertIsDisplayed()
  }
}
