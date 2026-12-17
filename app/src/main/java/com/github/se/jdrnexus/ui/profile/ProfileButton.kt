// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.resources.C

/** Diameter of the round profile button. */
private val PROFILE_BUTTON_SIZE = 38.dp

/**
 * Space Home and Campaigns put before the profile button, in portrait and landscape, on top of the
 * 4 dp the top bar keeps by itself. The circle then sits 20 dp from the screen edge, in line with
 * the Campaigns content and with the last item of Home's landscape top bar.
 */
val PROFILE_BUTTON_EDGE_INSET = 16.dp

/**
 * Round avatar button opening the profile screen, meant for a top bar's leading slot. Home and
 * Campaigns both show it.
 *
 * It shows a person icon and, when [pictureUrl] is not empty, the user's picture cropped to the
 * circle over it. While the picture loads, or when it cannot be loaded, the image stays
 * transparent, so the icon remains visible.
 *
 * @param onClick Called when the user opens the profile screen.
 * @param pictureUrl URL of the signed-in user's profile picture; empty when there is none.
 * @param enabled Whether the button reacts to taps; Home disables it while the user signs out.
 */
@Composable
fun ProfileButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pictureUrl: String = "",
    enabled: Boolean = true,
) {
  val colors = MaterialTheme.colorScheme
  IconButton(
      onClick = onClick,
      enabled = enabled,
      modifier =
          modifier
              .size(PROFILE_BUTTON_SIZE)
              .clip(CircleShape)
              .background(colors.surfaceContainerLowest)
              .border(1.dp, colors.outline, CircleShape)
              .testTag(C.Tag.open_profile),
  ) {
    Icon(
        Icons.Filled.Person,
        contentDescription = stringResource(R.string.profile_open),
        tint = colors.onSurfaceVariant,
    )
    if (pictureUrl.isNotEmpty()) {
      AsyncImage(
          model = pictureUrl,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize().testTag(C.Tag.open_profile_picture),
      )
    }
  }
}
