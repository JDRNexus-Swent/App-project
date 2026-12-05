// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/*
 * The app's palette. Every colour of the theme is named here once, as a family and a tone: the
 * tone is the colour's lightness (CIELAB L*, 0 = black, 100 = white), so a higher number is
 * lighter, as in Material's tonal palettes. Two colours of a family that round to the same tone
 * take the next number. Screens use `MaterialTheme.colorScheme` and [LocalAppUiColors], never these
 * values directly.
 */
// Reds, used for errors.
internal val Red15 = Color(0xFF4A140D)
internal val Red20 = Color(0xFF5F1410)
internal val Red28 = Color(0xFF7A2318)
internal val Red36 = Color(0xFF9C2F23)
internal val Red80 = Color(0xFFFFB4A9)
internal val Red89 = Color(0xFFF9DAD4)
internal val Red90 = Color(0xFFFFDAD4)

// Golds.
internal val Gold32 = Color(0xFF5A4A14)
internal val Gold77 = Color(0xFFE2BC32)
internal val Gold90 = Color(0xFFF0E0BF)
internal val Gold91 = Color(0xFFF3E2BC)
internal val Gold92 = Color(0xFFF6E3A1)

// Ochres: golds closer to brown.
internal val Ochre13 = Color(0xFF2A1F08)
internal val Ochre20 = Color(0xFF3D2E10)
internal val Ochre26 = Color(0xFF4D3B18)
internal val Ochre31 = Color(0xFF5A4519)
internal val Ochre39 = Color(0xFF735927)
internal val Ochre44 = Color(0xFF80632D)
internal val Ochre67 = Color(0xFFC49B66)
internal val Ochre76 = Color(0xFFD9B87A)

// Browns.
internal val Brown10 = Color(0xFF2B1607)
internal val Brown17 = Color(0xFF3E2210)
internal val Brown26 = Color(0xFF5A3519)
internal val Brown28 = Color(0xFF51402F)
internal val Brown29 = Color(0xFF54412F)
internal val Brown33 = Color(0xFF704222)
internal val Brown40 = Color(0xFF735948)
internal val Brown49 = Color(0xFF8E6F57)
internal val Brown50 = Color(0xFF897362)
internal val Brown52 = Color(0xFF9D7354)
internal val Brown61 = Color(0xFFA98E79)
internal val Brown77 = Color(0xFFD8B99E)
internal val Brown86 = Color(0xFFEBD3BD)

// Warm neutrals with a little colour (chroma 8 to 13).
internal val NeutralVariant14 = Color(0xFF2E2018)
internal val NeutralVariant16 = Color(0xFF33251D)
internal val NeutralVariant17 = Color(0xFF33271F)
internal val NeutralVariant27 = Color(0xFF4A3C33)
internal val NeutralVariant76 = Color(0xFFCDB8A9)
internal val NeutralVariant81 = Color(0xFFD8C6B6)
internal val NeutralVariant83 = Color(0xFFDCCBBE)
internal val NeutralVariant86 = Color(0xFFE4D5C8)
internal val NeutralVariant88 = Color(0xFFE9DACD)
internal val NeutralVariant89 = Color(0xFFEADBCE)
internal val NeutralVariant90 = Color(0xFFEDDFD2)
internal val NeutralVariant91 = Color(0xFFF2E4D8)

// Warm neutrals with almost no colour (chroma below 8).
internal val Neutral5 = Color(0xFF17100D)
internal val Neutral7 = Color(0xFF1C140F)
internal val Neutral9 = Color(0xFF211813)
internal val Neutral10 = Color(0xFF241812)
internal val Neutral11 = Color(0xFF261C17)
internal val Neutral12 = Color(0xFF271C17)
internal val Neutral14 = Color(0xFF2C211B)
internal val Neutral20 = Color(0xFF3A2E27)
internal val Neutral88 = Color(0xFFE8D9CF)
internal val Neutral89 = Color(0xFFE9DDD2)
internal val Neutral93 = Color(0xFFF5E9DE)
internal val Neutral94 = Color(0xFFF7EDE4)

// Sage: a green-grey.
internal val Sage38 = Color(0xFF4E5D55)

/**
 * Theme values Material's colour scheme has no role for. All other colours come from
 * `MaterialTheme.colorScheme` (see [SampleAppTheme]).
 *
 * @property isDarkTheme Whether [SampleAppTheme] uses the dark palette; picks the logo and map
 *   style.
 * @property dieText Colour of the result number drawn on the dice pictures. The pictures are
 *   near-black in both themes, so it is the same light gold in both.
 * @property bannerText Text colour drawn on the campaign banner.
 * @property bannerColors Gradient of the campaign banner on the game-management screen.
 */
data class AppUiColors(
    val isDarkTheme: Boolean,
    val dieText: Color,
    val bannerText: Color,
    val bannerColors: List<Color>,
) {
  companion object {
    val Light =
        AppUiColors(
            isDarkTheme = false,
            dieText = Ochre76,
            bannerText = Color.White,
            bannerColors = listOf(Brown52, Sage38, Ochre67),
        )

    val Dark =
        AppUiColors(
            isDarkTheme = true,
            dieText = Ochre76,
            bannerText = Color.White,
            bannerColors = listOf(Brown28, Neutral12, Ochre44),
        )
  }
}

/** Provides the current [AppUiColors]; set by [SampleAppTheme]. */
val LocalAppUiColors = staticCompositionLocalOf { AppUiColors.Light }
