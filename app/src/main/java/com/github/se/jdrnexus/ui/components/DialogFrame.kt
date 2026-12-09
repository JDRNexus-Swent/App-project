// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.github.se.jdrnexus.R

/**
 * The card, serif title and close button shared by the app's dialogs: the Campaigns invite, join
 * and description dialogs, and the game details popup. The close button and, in a window, back or a
 * tap outside call [onDismiss].
 *
 * @param tag test tag of the card.
 * @param closeTag test tag of the close button.
 * @param renderAsWindow whether to show the dialog in its own window; tests render it inline.
 * @param dismissEnabled whether the close button is enabled, e.g. false while the dialog saves.
 * @param content the dialog's body, placed under the title.
 */
@Composable
fun DialogFrame(
    title: String,
    tag: String,
    closeTag: String,
    renderAsWindow: Boolean,
    onDismiss: () -> Unit,
    dismissEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val card: @Composable () -> Unit = {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(colors.surface)
                .border(1.dp, colors.outline, RoundedCornerShape(18.dp))
                .padding(18.dp)
                .testTag(tag),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            color = colors.onSurface,
            fontFamily = FontFamily.Serif,
            fontSize = 23.sp,
            letterSpacing = 1.sp,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = onDismiss,
            enabled = dismissEnabled,
            colors = IconButtonDefaults.iconButtonColors(contentColor = colors.onSurfaceVariant),
            modifier = Modifier.testTag(closeTag),
        ) {
          Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.dialog_close))
        }
      }
      content()
    }
  }
  if (renderAsWindow) {
    Dialog(onDismissRequest = onDismiss) { card() }
  } else {
    card()
  }
}
