// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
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
import com.github.se.jdrnexus.ui.help.HelpUiState
import kotlinx.coroutines.launch

/** Shape of a group card on Campaigns, shared by the card and the border marking it. */
internal val CAMPAIGN_CARD_SHAPE = RoundedCornerShape(18.dp)

/** Width of the border that marks the card Home opened. */
private val FOCUS_BORDER_WIDTH = 3.dp

/** How long the border takes to fade out, in milliseconds. */
private const val FOCUS_BORDER_FADE_MILLIS = 2_000

/** The heading, actions and messages occupy one lazy item before the group cards. */
private const val CAMPAIGN_HEADER_ITEM_COUNT = 1

/**
 * Whether the focused card may flash: only once the first-visit help check has answered and no help
 * sheet is open, so the flash never starts and fades under a help sheet that opens late.
 */
internal fun allowsFocusHighlight(help: HelpUiState): Boolean =
    help.initialCheckComplete && !help.showHelp

/**
 * Jumps [listState] to [focusGroupId] after [loadState] reaches [GroupLoadState.Success]. A missing
 * group leaves the list where it is. A null ID leaves the list alone.
 *
 * A successful jump queues the [borderAlpha] fade until [allowHighlight] is true. Saved state keeps
 * the jump from repeating and preserves any pending fade across recreation.
 */
@Composable
internal fun CampaignCardFocusEffect(
    focusGroupId: String?,
    loadState: GroupLoadState,
    groups: List<UserGroup>,
    listState: LazyListState,
    borderAlpha: Animatable<Float, AnimationVector1D>,
    allowHighlight: Boolean,
) {
  var used by rememberSaveable(focusGroupId) { mutableStateOf(false) }
  var highlightPending by rememberSaveable(focusGroupId) { mutableStateOf(false) }
  val fadeScope = rememberCoroutineScope()

  LaunchedEffect(focusGroupId, loadState, groups) {
    if (focusGroupId == null || used || loadState != GroupLoadState.Success) return@LaunchedEffect
    val index = groups.indexOfFirst { it.group.id == focusGroupId }
    if (index >= 0) {
      listState.scrollToItem(CAMPAIGN_HEADER_ITEM_COUNT + index)
      highlightPending = true
    }
    used = true
  }

  LaunchedEffect(focusGroupId, highlightPending, allowHighlight) {
    if (focusGroupId == null || !highlightPending || !allowHighlight) return@LaunchedEffect
    highlightPending = false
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
