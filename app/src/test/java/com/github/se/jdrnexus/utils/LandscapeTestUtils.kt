// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

/**
 * Screen sizes shared by the landscape layout tests. A test forces one of them inside a large
 * Robolectric window, so it does not depend on the device orientation.
 */
object LandscapeTestSizes {
  /** A typical phone in landscape. */
  val PHONE = DpSize(844.dp, 390.dp)

  /**
   * The narrowest landscape size that gets the two-pane layout; its width is exactly
   * MIN_LANDSCAPE_LAYOUT_WIDTH.
   */
  val SMALL_PHONE = DpSize(640.dp, 360.dp)

  /** Half of a landscape phone in split screen: wider than tall, but too narrow for two panes. */
  val SPLIT_SCREEN = DpSize(420.dp, 390.dp)

  /** A typical phone in portrait, to check that a layout keeps its portrait form. */
  val PORTRAIT_PHONE = DpSize(390.dp, 844.dp)

  /** A tablet in landscape. */
  val TABLET = DpSize(1280.dp, 800.dp)

  /** Robolectric window qualifiers large enough to hold [TABLET]. */
  const val TABLET_WINDOW = "w1300dp-h900dp-xhdpi"
}

/**
 * Bounds of the node tagged [tag] in the unmerged tree, ignoring clipping by its parents. Fails if
 * the tag does not match exactly one node.
 */
fun ComposeTestRule.bounds(tag: String): DpRect =
    onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()

/** Whether some part of the screen can scroll vertically, i.e. its content does not fit. */
fun ComposeTestRule.anythingScrollsVertically(): Boolean =
    onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        .fetchSemanticsNodes()
        .any { it.config[SemanticsProperties.VerticalScrollAxisRange].maxValue() > 0f }
