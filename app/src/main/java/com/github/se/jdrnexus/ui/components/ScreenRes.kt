// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.se.jdrnexus.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.ui.theme.LocalAppUiColors

/**
 * Reusable JDRNexus logo used on the authentication screens. It shows the light or the dark version
 * of the logo image, following the current theme.
 *
 * @param modifier Controls the size and position of the logo.
 */
@Composable
fun JdrNexusLogo(
    modifier: Modifier = Modifier,
) {
  val isDarkTheme = LocalAppUiColors.current.isDarkTheme

  val logo =
      if (isDarkTheme) {
        R.drawable.app_logo_dark
      } else {
        R.drawable.app_logo_light
      }

  Image(
      painter = painterResource(id = logo),
      contentDescription = stringResource(R.string.logo_description),
      modifier = modifier,
      contentScale = ContentScale.Fit,
  )
}

/**
 * Reusable decorative divider used on the Sign In and Sign Up screens.
 *
 * It consists of a horizontal line on each side of a small diamond. The color is provided by the
 * screen so the divider follows the current Material theme.
 *
 * @param color Color used for the lines and diamond.
 * @param modifier Modifier applied to the divider's row, for example its padding or width.
 */
@Composable
fun DivideWithDiamonds(color: Color, modifier: Modifier = Modifier) {
  Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
    // Left side of the divider.
    HorizontalDivider(
        modifier = Modifier.weight(1f),
        color = color.copy(alpha = .5f),
    )
    // Diamond displayed in the center of the divider.
    Canvas(modifier = Modifier.size(14.dp).padding(horizontal = 2.dp)) {
      val path =
          Path().apply {
            moveTo(size.width / 2, 0f)
            lineTo(size.width, size.height / 2)
            lineTo(size.width / 2, size.height)
            lineTo(0f, size.height / 2)
            close()
          }

      drawPath(
          path = path,
          color = color,
      )
    }
    // Right side of the divider.
    HorizontalDivider(
        modifier = Modifier.weight(1f),
        color = color.copy(alpha = .5f),
    )
  }
}

/**
 * Shared colours for the outlined fields with custom styling.
 *
 * The defaults are the look of the sign-in, sign-up and workspace fields; other screens pass their
 * own values. A colour left [Color.Unspecified] keeps Material's default for it.
 *
 * @param container Background of the field, focused or not.
 * @param border Border of the field when it is not focused.
 * @param text Colour of the typed text.
 * @param cursor Colour of the cursor.
 * @param focusedBorder Border of the focused field; the same as [border] unless given.
 * @param disabledContainer Background of a disabled field.
 * @param label Colour of the label, focused or not.
 */
@Composable
fun appFieldColors(
    container: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    border: Color = MaterialTheme.colorScheme.outline,
    text: Color = MaterialTheme.colorScheme.onSecondary,
    cursor: Color = MaterialTheme.colorScheme.primary,
    focusedBorder: Color = border,
    disabledContainer: Color = Color.Unspecified,
    label: Color = Color.Unspecified,
): TextFieldColors =
    OutlinedTextFieldDefaults.colors(
        focusedContainerColor = container,
        unfocusedContainerColor = container,
        disabledContainerColor = disabledContainer,
        focusedBorderColor = focusedBorder,
        unfocusedBorderColor = border,
        focusedTextColor = text,
        unfocusedTextColor = text,
        focusedLabelColor = label,
        unfocusedLabelColor = label,
        cursorColor = cursor,
    )

/**
 * Narrowest screen that gets a side-by-side landscape layout: the smallest common phone in
 * landscape (640x360dp), where both panes still keep 48dp touch targets. Narrower ones, such as a
 * phone in split screen, keep the portrait layout.
 */
val MIN_LANDSCAPE_LAYOUT_WIDTH = 640.dp

/**
 * Whether a screen of [width] by [height] should use its side-by-side landscape layout: wider than
 * tall, and wide enough for two panes. Based on the space the screen gets rather than the device
 * orientation, so a resized window or split screen gets the layout that fits it.
 */
fun useLandscapeLayout(width: Dp, height: Dp): Boolean =
    width > height && width >= MIN_LANDSCAPE_LAYOUT_WIDTH

/**
 * Widest content of a landscape layout, about the widest phone in landscape. On wider screens, such
 * as tablets, the content is centered at this width instead of stretched, so it keeps the
 * proportions it has on a phone.
 */
val MAX_LANDSCAPE_CONTENT_WIDTH = 1000.dp
