// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.home

import androidx.annotation.DrawableRes
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.ui.gameManagement.campaigns.GameManagementUiState
import java.time.LocalDateTime

/** What Home's Upcoming sessions section shows. */
sealed interface UpcomingSessionsState {
  /** The groups or their sessions are still being loaded. */
  data object Loading : UpcomingSessionsState

  /** Nothing to show: no group, or none of the groups has a planned session. */
  data object Empty : UpcomingSessionsState

  /** The next sessions to show, soonest first, at most [MAX_UPCOMING_SESSIONS]. */
  data class Sessions(val items: List<UpcomingSession>) : UpcomingSessionsState
}

/** One card of the section. */
data class UpcomingSession(
    val groupId: String,
    val groupName: String,
    val isGameMaster: Boolean,
    val dateTime: LocalDateTime,
    val placeName: String,
    @DrawableRes val imageRes: Int,
)

/** Number of cards the section shows at most. */
const val MAX_UPCOMING_SESSIONS = 3

/** Maps the campaigns state to what the section shows. */
fun GameManagementUiState.toUpcomingSessionsState(): UpcomingSessionsState =
    UpcomingSessionsState.Loading

/** The default image of the group [groupId]. */
@DrawableRes fun defaultSessionImage(groupId: String): Int = R.drawable.session_cover_1
