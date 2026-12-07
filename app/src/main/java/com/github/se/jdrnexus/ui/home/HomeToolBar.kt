// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.resources.C

/**
 * The labelled Dice and Soundboard buttons of Home. In portrait ([landscape] false) they share one
 * full-width row meant to sit below the scrolling content; in landscape they are stacked in a
 * [LANDSCAPE_TOOL_COLUMN_WIDTH] wide column that scrolls when its content, for example under a
 * large font, is taller than the space it has. Both buttons are disabled together when [enabled] is
 * false; [onDiceClick] and [onSoundboardClick] run when the matching button is tapped.
 */
@Composable
fun HomeToolBar(
    landscape: Boolean,
    enabled: Boolean,
    onDiceClick: () -> Unit,
    onSoundboardClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val dice: @Composable (Modifier) -> Unit = {
    HomeToolButton(
        icon = Icons.Filled.Casino,
        label = stringResource(R.string.home_dice),
        tag = C.Tag.home_dice_button,
        stacked = landscape,
        enabled = enabled,
        onClick = onDiceClick,
        modifier = it,
    )
  }
  val soundboard: @Composable (Modifier) -> Unit = {
    HomeToolButton(
        icon = Icons.Filled.Mic,
        label = stringResource(R.string.home_soundboard),
        tag = C.Tag.home_soundboard_button,
        stacked = landscape,
        enabled = enabled,
        onClick = onSoundboardClick,
        modifier = it,
    )
  }
  if (landscape) {
    BoxWithConstraints(
        modifier = modifier.width(LANDSCAPE_TOOL_COLUMN_WIDTH).testTag(C.Tag.home_tool_bar)
    ) {
      // The minimum height keeps the buttons at the top of the column; it scrolls when taller.
      Column(
          modifier =
              Modifier.verticalScroll(rememberScrollState())
                  .heightIn(min = maxHeight)
                  .padding(top = TOOL_GAP * 2, end = TOOL_GAP * 2, bottom = TOOL_GAP * 2),
          verticalArrangement = Arrangement.spacedBy(TOOL_GAP),
      ) {
        dice(Modifier.fillMaxWidth())
        soundboard(Modifier.fillMaxWidth())
      }
    }
  } else {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .testTag(C.Tag.home_tool_bar)
                .padding(horizontal = TOOL_GAP * 2, vertical = TOOL_GAP),
        horizontalArrangement = Arrangement.spacedBy(TOOL_GAP),
    ) {
      dice(Modifier.weight(1f))
      soundboard(Modifier.weight(1f))
    }
  }
}

/**
 * One tool button showing [icon] and [label]. The icon sits above the label when [stacked] and
 * beside it otherwise. [tag] identifies the button in tests; [onClick] runs when it is tapped while
 * [enabled].
 */
@Composable
private fun HomeToolButton(
    icon: ImageVector,
    label: String,
    tag: String,
    stacked: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  Button(
      onClick = onClick,
      enabled = enabled,
      modifier = modifier.defaultMinSize(minHeight = MIN_TOOL_HEIGHT).testTag(tag),
      shape = RoundedCornerShape(if (stacked) 16.dp else 24.dp),
      contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
      colors =
          ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.surface,
              contentColor = MaterialTheme.colorScheme.primary,
          ),
  ) {
    val content: @Composable () -> Unit = {
      Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(24.dp))
      Text(
          text = label,
          style = MaterialTheme.typography.labelLarge,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
      )
    }
    if (stacked) {
      Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        content()
      }
    } else {
      Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        content()
      }
    }
  }
}

/** Width of the landscape tool column, including its right padding. */
val LANDSCAPE_TOOL_COLUMN_WIDTH = 96.dp

/** Gap between the two tool buttons; the padding around them is a multiple of it. */
private val TOOL_GAP = 8.dp

/** Smallest height of a tool button, the minimum touch target. */
private val MIN_TOOL_HEIGHT = 48.dp
