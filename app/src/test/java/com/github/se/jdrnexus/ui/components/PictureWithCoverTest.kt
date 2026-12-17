// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onChildAt
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.bounds
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Covers [PictureWithCover] on its own: what is drawn with and without a cover, and its size. */
@RunWith(AndroidJUnit4::class)
class PictureWithCoverTest {
  @get:Rule val composeTestRule = createComposeRule()

  private fun setPicture(coverUrl: String?, modifier: Modifier = Modifier.size(120.dp, 80.dp)) {
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false) {
        PictureWithCover(
            coverUrl = coverUrl,
            coverTag = COVER,
            modifier = modifier.testTag(BOX),
            overlay = { Text("GM", modifier = Modifier.align(Alignment.TopEnd).testTag(OVERLAY)) },
        ) {
          Box(Modifier.matchParentSize().testTag(DEFAULT))
        }
      }
    }
  }

  @Test
  fun withoutACoverOnlyTheDefaultPictureAndTheOverlayAreDrawn() {
    setPicture(coverUrl = null)

    composeTestRule.onNodeWithTag(DEFAULT, useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(COVER, useUnmergedTree = true).assertCountEquals(0)
    composeTestRule.onNodeWithTag(OVERLAY, useUnmergedTree = true).assertIsDisplayed()
  }

  @Test
  fun aCoverIsDrawnOverTheDefaultPictureWhichStaysUnderIt() {
    setPicture(coverUrl = "https://storage.test/cover")

    composeTestRule.onNodeWithTag(COVER, useUnmergedTree = true).assertIsDisplayed()
    // Kept for while the cover loads and when it fails.
    composeTestRule.onNodeWithTag(DEFAULT, useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag(OVERLAY, useUnmergedTree = true).assertIsDisplayed()
    // A Box draws its children in order: the default picture, then the cover, then the overlay.
    val box = composeTestRule.onNodeWithTag(BOX, useUnmergedTree = true)
    box.onChildAt(0).assert(hasTestTag(DEFAULT))
    box.onChildAt(1).assert(hasTestTag(COVER))
    box.onChildAt(2).assert(hasTestTag(OVERLAY))
  }

  @Test
  fun theCoverFillsExactlyTheBox() {
    setPicture(coverUrl = "https://storage.test/cover")

    assertEquals(composeTestRule.bounds(BOX), composeTestRule.bounds(COVER))
  }

  @Test
  fun aCoverNeverMakesTheBoxTallerThanItsDefaultPicture() {
    // The height comes from the default picture alone, as on Home's landscape card.
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false) {
        PictureWithCover(
            coverUrl = "https://storage.test/cover",
            coverTag = COVER,
            modifier = Modifier.width(120.dp).testTag(BOX),
        ) {
          Box(Modifier.fillMaxWidth().height(40.dp).testTag(DEFAULT))
        }
      }
    }

    assertEquals(40.dp, composeTestRule.bounds(BOX).bottom - composeTestRule.bounds(BOX).top)
    assertEquals(composeTestRule.bounds(DEFAULT), composeTestRule.bounds(COVER))
  }

  private companion object {
    const val BOX = "picture_box"
    const val DEFAULT = "picture_default"
    const val COVER = "picture_cover"
    const val OVERLAY = "picture_overlay"
  }
}
