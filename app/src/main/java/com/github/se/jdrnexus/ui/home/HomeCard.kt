// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.github.se.jdrnexus.ui.gameManagement.campaigns.GameManagementColors

/** Corner shape shared by every card on Home, the same 18 dp as the Campaigns group cards. */
internal val HOME_CARD_SHAPE = RoundedCornerShape(18.dp)

/**
 * Gives a Home card the look of the Campaigns cards: [HOME_CARD_SHAPE] corners, a [colors] card
 * fill and a 1 dp [colors] outline. Size and padding stay with the caller.
 */
internal fun Modifier.homeCard(colors: GameManagementColors): Modifier =
    this.clip(HOME_CARD_SHAPE).background(colors.card).border(1.dp, colors.outline, HOME_CARD_SHAPE)
