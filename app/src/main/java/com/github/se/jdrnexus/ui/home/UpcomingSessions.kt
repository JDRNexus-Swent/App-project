// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.home

import androidx.annotation.DrawableRes
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.ui.gameManagement.campaigns.GameManagementUiState
import com.github.se.jdrnexus.ui.gameManagement.campaigns.GroupLoadState
import com.github.se.jdrnexus.ui.gameManagement.campaigns.GroupRole
import java.time.LocalDateTime

/** What Home's Upcoming sessions section shows. */
sealed interface UpcomingSessionsState {
  /** The groups or their sessions are still being loaded. */
  data object Loading : UpcomingSessionsState

  /** Nothing to show: no group, or none of the groups has a planned session. */
  data object Empty : UpcomingSessionsState

  /** The session listener failed for the user's groups. */
  data object Error : UpcomingSessionsState

  /** The next sessions to show, soonest first, at most [MAX_UPCOMING_SESSIONS]. */
  data class Sessions(val items: List<UpcomingSession>) : UpcomingSessionsState
}

/**
 * One card of the section.
 *
 * @property groupName Name of the group, read from the group itself.
 * @property isGameMaster Whether the user is the group's Game Master; false for a player.
 * @property dateTime Start of the planned session.
 * @property placeName Where the session takes place.
 * @property imageRes The group's default picture, shown while it has no cover, while the cover
 *   loads, and when the cover fails to load.
 * @property coverUrl A download link to the group's cover, or null when it has none to show.
 */
data class UpcomingSession(
    val groupId: String,
    val groupName: String,
    val isGameMaster: Boolean,
    val dateTime: LocalDateTime,
    val placeName: String,
    @DrawableRes val imageRes: Int,
    val coverUrl: String? = null,
)

/** Number of cards the section shows at most. */
const val MAX_UPCOMING_SESSIONS = 3

/**
 * Maps the campaigns state to what the section shows: [UpcomingSessionsState.Loading] while the
 * groups are loading, the user is signed out, or the groups' sessions have not answered yet
 * ([GameManagementUiState.nextSessionsLoaded] is false), or [UpcomingSessionsState.Error] when the
 * sessions failed to load. Otherwise each listed group's next session is joined with its group,
 * soonest first, at most [MAX_UPCOMING_SESSIONS], or [UpcomingSessionsState.Empty] when none is
 * left. The name and the role come from the group, because the name stored on the session can be
 * blank, and the cover from [GameManagementUiState.coverUrls]. A session whose group is no longer
 * listed is dropped. After a group-load failure the result is [UpcomingSessionsState.Empty] (or
 * Loading until the sessions answer), but the layout replaces the section with its error card, so
 * it is not shown.
 */
fun GameManagementUiState.toUpcomingSessionsState(): UpcomingSessionsState {
  if (
      loadState is GroupLoadState.Loading ||
          loadState is GroupLoadState.SignedOut ||
          !nextSessionsLoaded
  )
      return UpcomingSessionsState.Loading
  if (nextSessionsFailed) return UpcomingSessionsState.Error
  val items =
      groups
          .mapNotNull { userGroup ->
            nextSessions[userGroup.group.id]?.let { session ->
              UpcomingSession(
                  groupId = userGroup.group.id,
                  groupName = userGroup.group.name,
                  isGameMaster = userGroup.role == GroupRole.GAME_MASTER,
                  dateTime = session.dateTime,
                  placeName = session.placeName,
                  imageRes = defaultSessionImage(userGroup.group.id),
                  coverUrl = coverUrls[userGroup.group.id],
              )
            }
          }
          .sortedBy { it.dateTime }
          .take(MAX_UPCOMING_SESSIONS)
  return if (items.isEmpty()) UpcomingSessionsState.Empty else UpcomingSessionsState.Sessions(items)
}

private val DEFAULT_SESSION_IMAGES =
    listOf(
        R.drawable.session_cover_1,
        R.drawable.session_cover_2,
        R.drawable.session_cover_3,
        R.drawable.session_cover_4,
        R.drawable.session_cover_5,
        R.drawable.session_cover_6,
    )

/**
 * The image shown for the group [groupId] when it has none of its own. The same id always gives the
 * same image, because [String.hashCode] is defined by a fixed formula; changing the number of
 * images changes the image of most groups. `floorMod` keeps the index valid for a negative hash,
 * including [Int.MIN_VALUE].
 */
@DrawableRes
fun defaultSessionImage(groupId: String): Int =
    DEFAULT_SESSION_IMAGES[Math.floorMod(groupId.hashCode(), DEFAULT_SESSION_IMAGES.size)]
