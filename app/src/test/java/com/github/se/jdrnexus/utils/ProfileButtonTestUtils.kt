// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import androidx.compose.ui.unit.dp

/**
 * Distance Home and Campaigns must keep between the profile button and the left screen edge, in
 * portrait and landscape: PROFILE_BUTTON_EDGE_INSET plus the 4 dp the top bar keeps around its
 * items. Written out rather than computed from the constant, so a change to the constant fails the
 * tests.
 */
val PROFILE_BUTTON_LEFT_EDGE_DISTANCE = 20.dp
