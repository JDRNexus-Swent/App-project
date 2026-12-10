// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

/**
 * Returns this scheme with the 12 "fixed" colour roles, declared here once so that both palettes
 * keep them equal, as Material defines them.
 */
private fun ColorScheme.withFixedRoles() =
    copy(
        primaryFixed = Brown86,
        primaryFixedDim = Brown77,
        onPrimaryFixed = Brown10,
        onPrimaryFixedVariant = Brown26,
        secondaryFixed = Gold90,
        secondaryFixedDim = Ochre76,
        onSecondaryFixed = Ochre13,
        onSecondaryFixedVariant = Ochre31,
        tertiaryFixed = Neutral88,
        tertiaryFixedDim = NeutralVariant76,
        onTertiaryFixed = Neutral10,
        onTertiaryFixedVariant = Brown29,
    )

/**
 * The app's dark palette. Every Material colour role except `scrim` and `surfaceTint` is set, so
 * built-in components (dialogs, text fields, menus) never fall back to Material's default purple:
 * `surfaceTint` defaults to this palette's `primary`, and `scrim`, the layer that dims the screen
 * behind a dialog, keeps Material's black. The "fixed" roles keep the same value in both themes, as
 * Material defines them. Each `on…` colour reaches 4.5:1 contrast on its matching background, and
 * `outline`, the text-field border, reaches 3:1 on the field fill, `background` and `surface` (both
 * checked by `ThemeTest`).
 */
internal val DarkColorScheme =
    darkColorScheme(
            primary = Gold77,
            onPrimary = Neutral5,
            primaryContainer = Gold32,
            onPrimaryContainer = Gold92,
            inversePrimary = Brown33,
            secondary = Ochre39,
            onSecondary = Neutral89,
            secondaryContainer = Ochre26,
            onSecondaryContainer = Gold91,
            tertiary = Brown61,
            onTertiary = Neutral5,
            tertiaryContainer = NeutralVariant27,
            onTertiaryContainer = NeutralVariant89,
            background = Neutral5,
            onBackground = Neutral89,
            surface = Neutral14,
            onSurface = Neutral89,
            surfaceVariant = Neutral14,
            onSurfaceVariant = Brown61,
            inverseSurface = Neutral89,
            inverseOnSurface = Neutral14,
            error = Red80,
            onError = Red20,
            errorContainer = Red28,
            onErrorContainer = Red90,
            outline = Brown50,
            outlineVariant = NeutralVariant27,
            surfaceBright = Neutral20,
            surfaceDim = Neutral5,
            surfaceContainerLowest = Neutral7,
            surfaceContainerLow = Neutral9,
            surfaceContainer = Neutral11,
            surfaceContainerHigh = Neutral14,
            surfaceContainerHighest = NeutralVariant17,
        )
        .withFixedRoles()

/**
 * The app's light palette. Every Material colour role except `scrim` and `surfaceTint` is set, so
 * built-in components (dialogs, text fields, menus) never fall back to Material's default purple:
 * `surfaceTint` defaults to this palette's `primary`, and `scrim`, the layer that dims the screen
 * behind a dialog, keeps Material's black. The "fixed" roles keep the same value in both themes, as
 * Material defines them. Each `on…` colour reaches 4.5:1 contrast on its matching background, and
 * `outline`, the text-field border, reaches 3:1 on the field fill, `background` and `surface` (both
 * checked by `ThemeTest`).
 */
internal val LightColorScheme =
    lightColorScheme(
            primary = Brown33,
            onPrimary = Color.White,
            primaryContainer = Brown86,
            onPrimaryContainer = Brown17,
            inversePrimary = Gold77,
            secondary = Ochre76,
            onSecondary = NeutralVariant16,
            secondaryContainer = Gold90,
            onSecondaryContainer = Ochre20,
            tertiary = Brown40,
            onTertiary = Color.White,
            tertiaryContainer = Neutral88,
            onTertiaryContainer = NeutralVariant14,
            background = Neutral93,
            onBackground = NeutralVariant16,
            surface = NeutralVariant86,
            onSurface = NeutralVariant16,
            surfaceVariant = NeutralVariant86,
            onSurfaceVariant = Brown40,
            inverseSurface = NeutralVariant16,
            inverseOnSurface = Neutral93,
            error = Red36,
            onError = Color.White,
            errorContainer = Red89,
            onErrorContainer = Red15,
            outline = Brown49,
            outlineVariant = NeutralVariant81,
            surfaceBright = Neutral94,
            surfaceDim = NeutralVariant83,
            surfaceContainerLowest = Neutral94,
            surfaceContainerLow = NeutralVariant91,
            surfaceContainer = NeutralVariant90,
            surfaceContainerHigh = NeutralVariant88,
            surfaceContainerHighest = NeutralVariant86,
        )
        .withFixedRoles()

/**
 * Wraps every screen of the app. Screens read their colours from [MaterialTheme.colorScheme]
 * ([LightColorScheme] or [DarkColorScheme]); [LocalAppUiColors] only adds what Material has no role
 * for (the dark-theme flag, the dice number colour and the campaign banner colours).
 *
 * @param darkTheme Whether to use the dark palette; follows the system setting by default.
 * @param content The screen content drawn with this theme.
 */
@Composable
fun SampleAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
  val colorScheme =
      when {
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
      }

  CompositionLocalProvider(
      LocalAppUiColors provides if (darkTheme) AppUiColors.Dark else AppUiColors.Light
  ) {
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
  }
}
