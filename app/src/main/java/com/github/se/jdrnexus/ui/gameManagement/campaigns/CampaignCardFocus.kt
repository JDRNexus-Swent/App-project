// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.campaigns

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.github.se.jdrnexus.resources.C
import kotlinx.coroutines.launch

/** Shape of a group card on Campaigns, shared by the card and the border marking it. */
internal val CAMPAIGN_CARD_SHAPE = RoundedCornerShape(18.dp)

/** Width of the border that marks the card Home opened. */
private val FOCUS_BORDER_WIDTH = 3.dp

/** How long the border takes to fade out, in milliseconds. */
private const val FOCUS_BORDER_FADE_MILLIS = 2_000

/** Keys of the items before the first group card; a group id never starts with "leading_". */
internal const val HEADING_KEY = "leading_heading"
internal const val CREATE_KEY = "leading_create"
internal const val JOIN_KEY = "leading_join"
internal const val OFFLINE_HINT_KEY = "leading_offline_hint"
internal const val BANNER_KEY = "leading_banner"

/**
 * How many items the Campaigns list shows before the first group card: the heading, then, unless
 * the user is signed out, the create and join buttons and the offline hint when [isOnline] is
 * false, then the created-group banner when [hasBanner].
 */
internal fun campaignLeadingItemCount(
    loadState: GroupLoadState,
    isOnline: Boolean,
    hasBanner: Boolean,
): Int {
  val actions = if (loadState == GroupLoadState.SignedOut) 0 else if (isOnline) 2 else 3
  return 1 + actions + if (hasBanner) 1 else 0
}

/**
 * Jumps [listState] to the card of [focusGroupId], once, and starts [borderAlpha]'s fade. Waits
 * while [loadState] is not [GroupLoadState.Success], so Retry then jumps. The jump is instant, not
 * animated. A group missing from [groups] leaves the list where it is. Either way the focus is used
 * up: it is saved, so neither a rotation nor coming back from another screen jumps again. Does
 * nothing when [focusGroupId] is null.
 *
 * The effect runs after the composition that brought the groups into the list, so the list already
 * has the card to scroll to.
 *
 * @param leadingItemCount the number of list items before the first group card, see
 *   [campaignLeadingItemCount].
 */
@Composable
internal fun CampaignCardFocusEffect(
    focusGroupId: String?,
    loadState: GroupLoadState,
    groups: List<UserGroup>,
    leadingItemCount: Int,
    listState: LazyListState,
    borderAlpha: Animatable<Float, AnimationVector1D>,
) {
  var used by rememberSaveable(focusGroupId) { mutableStateOf(false) }
  // The fade has its own scope: it must not restart when the groups change during the two seconds.
  val fadeScope = rememberCoroutineScope()
  LaunchedEffect(focusGroupId, loadState, groups) {
    if (focusGroupId == null || used || loadState != GroupLoadState.Success) return@LaunchedEffect
    used = true
    val index = groups.indexOfFirst { it.group.id == focusGroupId }
    if (index < 0) return@LaunchedEffect
    listState.scrollToItem(leadingItemCount + index)
    fadeScope.launch {
      borderAlpha.snapTo(1f)
      borderAlpha.animateTo(0f, tween(FOCUS_BORDER_FADE_MILLIS, easing = LinearEasing))
    }
  }
}

/**
 * Draws a border of [color] around the card of [groupId] at [alpha] of its opacity, on top of the
 * card; adds nothing when [alpha] is 0, so the card is as usual once the border has faded.
 */
internal fun Modifier.campaignCardFocusBorder(groupId: String, alpha: Float, color: Color) =
    if (alpha <= 0f) this
    else
        testTag(C.Tag.groupFocusBorder(groupId))
            .border(FOCUS_BORDER_WIDTH, color.copy(alpha = alpha), CAMPAIGN_CARD_SHAPE)
