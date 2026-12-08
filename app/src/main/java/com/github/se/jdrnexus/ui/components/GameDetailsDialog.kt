// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.resources.C

/**
 * Popup with the details of a campaign game: its [title], the [placeLine] when known, and what the
 * Game Master wrote about the adventure ([description]). Shared by the Map ("View game details")
 * and the Campaigns card's info button. When the text is taller than the window, only the middle
 * (title, place, description) scrolls: the header and [actions] stay visible.
 *
 * @param title the popup's title.
 * @param description the group's description; a blank one says the Game Master hasn't written one.
 * @param placeLine the place and the distance to it, or null to show no place line.
 * @param isMember whether the signed-in user belongs to the group, which a line then says.
 * @param onDismiss called by the close button, back and a tap outside.
 * @param actions shown at the bottom of the card; the Map puts the Join button there.
 * @param renderAsWindow whether to show the card in its own window; tests render it inline, where
 *   its height can be bounded.
 */
@Composable
fun GameDetailsDialog(
    title: String,
    description: String,
    placeLine: String?,
    isMember: Boolean,
    onDismiss: () -> Unit,
    actions: @Composable ColumnScope.() -> Unit = {},
    renderAsWindow: Boolean = true,
) {
  val colors = MaterialTheme.colorScheme
  val card: @Composable () -> Unit = {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        modifier = Modifier.fillMaxWidth().testTag(C.Tag.game_details_dialog),
    ) {
      Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
              stringResource(R.string.game_details_header).uppercase(),
              color = colors.onSurfaceVariant,
              style = MaterialTheme.typography.labelSmall,
              modifier = Modifier.weight(1f),
          )
          IconButton(onClick = onDismiss, modifier = Modifier.testTag(C.Tag.game_details_close)) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.dialog_close))
          }
        }
        // Takes the height left by the header and the actions, and scrolls within it.
        Column(
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          // Serif title: the same branding as the Map's selected game card.
          Text(
              title,
              color = colors.onSurface,
              style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif),
          )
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
  }
  if (renderAsWindow) Dialog(onDismissRequest = onDismiss) { card() } else card()
}
