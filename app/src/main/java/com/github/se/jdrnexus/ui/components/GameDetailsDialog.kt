// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.resources.C

/**
 * Popup with the details of a campaign game: its [title], the [placeLine] when known, and what the
 * Game Master wrote about the adventure ([description]). Shared by the Map ("View game details")
 * and the Campaigns card's info button, on the same [DialogFrame] as the other dialogs. When the
 * text is taller than the window, it scrolls between the title and the [actions], which stay
 * visible.
 *
 * @param title the popup's title.
 * @param description the group's description; a blank one says the Game Master hasn't written one.
 * @param placeLine the place and the distance to it, or null to show no place line.
 * @param isMember whether to show the "You're a member of this group." line; the Map shows it for
 *   the user's own sessions, and Campaigns, where every group is the user's, leaves it out.
 * @param onDismiss called by the close button, back and a tap outside.
 * @param dismissEnabled whether the close button is enabled; the Map disables it while a join runs.
 * @param actions shown at the bottom of the card; the Map puts the Join button there.
 * @param renderAsWindow whether to show the popup in its own window; tests render it inline, where
 *   its height can be bounded.
 */
@Composable
fun GameDetailsDialog(
    title: String,
    description: String,
    placeLine: String?,
    isMember: Boolean,
    onDismiss: () -> Unit,
    dismissEnabled: Boolean = true,
    actions: @Composable ColumnScope.() -> Unit = {},
    renderAsWindow: Boolean = true,
) {
  val colors = MaterialTheme.colorScheme
  DialogFrame(
      title = title,
      tag = C.Tag.game_details_dialog,
      closeTag = C.Tag.game_details_close,
      renderAsWindow = renderAsWindow,
      onDismiss = onDismiss,
      dismissEnabled = dismissEnabled,
  ) {
    // Takes the height left by the title and the actions, and scrolls within it.
    Column(
        modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      placeLine?.let {
        Text(
            it,
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            modifier =
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceVariant)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag(C.Tag.game_details_place),
        )
      }
      Text(
          stringResource(R.string.game_details_about),
          color = colors.onSurface,
          style = MaterialTheme.typography.titleSmall,
      )
      Text(
          description.ifBlank { stringResource(R.string.game_details_no_description) },
          color = if (description.isBlank()) colors.onSurfaceVariant else colors.onSurface,
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier.testTag(C.Tag.game_details_description),
      )
      if (isMember) {
        Text(
            stringResource(R.string.game_details_member),
            color = colors.primary,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.testTag(C.Tag.game_details_member),
        )
      }
    }
    actions()
  }
}
