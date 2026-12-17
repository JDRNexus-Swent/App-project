// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.game.GameActivityEntry
import com.github.se.jdrnexus.resources.C

/**
 * One line of a group's activity feed: who did what, and the dice result if there is one.
 *
 * @property playerName The player's saved name; [ActivityFeed] shows its unknown-player text when
 *   it is blank.
 * @property action The saved action text, shown when [diceType] is null.
 * @property diceType The die rolled ("D20"), or null when the line is not a dice roll; when set,
 *   [ActivityFeed] writes the roll sentence from it and [modifier] instead of [action].
 * @property modifier The modifier added to the roll; only read when [diceType] is set.
 */
data class ActivityItem(
    val id: String,
    val playerName: String,
    val action: String,
    val diceResult: String?,
    val timestamp: Long = System.currentTimeMillis(),
    val diceType: String? = null,
    val modifier: Int = 0,
)

/** Maps a stored activity to the line drawn by [ActivityFeed]. */
fun GameActivityEntry.toActivityItem() =
    ActivityItem(
        id = id,
        playerName = playerName,
        action = action,
        diceResult = diceResult,
        timestamp = timestamp,
        diceType = diceType,
        modifier = modifier,
    )

/** Most entries the feed draws; older ones stay in the group's history. */
internal const val ACTIVITY_FEED_MAX_ENTRIES = 8

/** Vertical gap between two entries, and between the error and the entries. */
private val ENTRY_SPACING = 12.dp

/** Horizontal gap between an entry's bullet and its text. */
private val BULLET_GAP = 8.dp

/** Size of the progress indicator shown until the feed's first snapshot. */
private val LOADING_INDICATOR_SIZE = 24.dp

/**
 * Draws a group's activity feed, shared by the GM and the player game screens: one line per entry
 * with the player's name (the unknown-player text when it is blank), the action (for a dice roll, a
 * sentence built from the die and the modifier) and the result, in the given order, at most
 * [ACTIVITY_FEED_MAX_ENTRIES] entries.
 *
 * @param entries The group's activities, newest first (the repository's order), or null while the
 *   feed is loading.
 * @param modifier Modifier applied to the feed.
 * @param loadFailed Whether the feed could not be loaded; shows a message instead of the empty one.
 */
@Composable
fun ActivityFeed(
    entries: List<ActivityItem>?,
    modifier: Modifier = Modifier,
    loadFailed: Boolean = false,
) {
  Column(
      modifier = modifier.testTag(C.Tag.game_activity_feed),
      verticalArrangement = Arrangement.spacedBy(ENTRY_SPACING),
  ) {
    if (loadFailed) {
      Text(
          stringResource(R.string.game_activity_error),
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.testTag(C.Tag.game_activity_error),
      )
    } else if (entries == null) {
      CircularProgressIndicator(
          modifier = Modifier.size(LOADING_INDICATOR_SIZE).testTag(C.Tag.game_activity_loading)
      )
    } else if (entries.isEmpty()) {
      Text(
          stringResource(R.string.game_activity_empty),
          color = MaterialTheme.colorScheme.tertiary,
          modifier = Modifier.testTag(C.Tag.game_activity_empty),
      )
    }
    entries.orEmpty().take(ACTIVITY_FEED_MAX_ENTRIES).forEach { activity ->
      Row(
          modifier = Modifier.testTag(C.Tag.gameActivity(activity.id)),
          horizontalArrangement = Arrangement.spacedBy(BULLET_GAP),
      ) {
        Text(
            "•",
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
        )
        Text(
            stringResource(
                R.string.game_activity_entry,
                activity.playerName.ifBlank {
                  stringResource(R.string.game_activity_unknown_player)
                },
                activity.diceType?.let {
                  stringResource(R.string.game_activity_roll, it, activity.modifier)
                } ?: activity.action,
            ) +
                activity.diceResult
                    ?.let { stringResource(R.string.game_activity_dice_result, it) }
                    .orEmpty(),
            color = MaterialTheme.colorScheme.onSecondary,
        )
      }
    }
  }
}
