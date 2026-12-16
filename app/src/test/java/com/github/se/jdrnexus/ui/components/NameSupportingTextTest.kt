// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Tests of [NameSupportingText] and [FileNameSupportingText], the counters under name fields. */
@RunWith(AndroidJUnit4::class)
class NameSupportingTextTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun countsTheCharactersOfTheNameOutOfTheMaximum() {
    composeTestRule.setContent { SampleAppTheme { FileNameSupportingText("Maps") } }

    composeTestRule.onNodeWithTag(C.Tag.file_name_counter).assertTextEquals("4/50")
  }

  @Test
  fun countsUpToTheGivenMaximumUnderTheGivenTag() {
    composeTestRule.setContent {
      SampleAppTheme { NameSupportingText("Crown", maxLength = 20, counterTag = "counter") }
    }

    composeTestRule.onNodeWithTag("counter").assertTextEquals("5/20")
  }

  @Test
  fun showsItsMessageNextToTheCounter() {
    composeTestRule.setContent {
      SampleAppTheme { FileNameSupportingText("") { Text("A name is required.") } }
    }

    composeTestRule.onNodeWithText("A name is required.").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.file_name_counter).assertTextEquals("0/50")
  }
}
