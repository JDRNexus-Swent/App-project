// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.home

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.gameManagement.campaigns.GameManagementColors
import com.github.se.jdrnexus.ui.gameManagement.campaigns.RoleBadge
import com.github.se.jdrnexus.ui.gameManagement.campaigns.formatSessionStart
import com.github.se.jdrnexus.ui.gameManagement.campaigns.gameManagementColors

/** Height of a card's picture in the portrait layout. */
private val PORTRAIT_IMAGE_HEIGHT = 132.dp

/** Width of a card's picture in the landscape layout. */
private val LANDSCAPE_IMAGE_WIDTH = 112.dp

/** Part of the next card that stays visible next to a card, to show that the row can be swiped. */
private val NEXT_CARD_PEEK = 40.dp

/** Allow the date and time to wrap in the narrow landscape card. */
private const val LANDSCAPE_DATE_LINES = 2

/** Gap between two cards. */
private val CARD_SPACING = 12.dp

/**
 * Content of Home's Upcoming sessions section for [state]: a placeholder while loading, a slim "No
 * session planned" card when empty, an error card when the sessions failed to load, or a swipeable
 * row with one card per session. A single card fills the width; with several, the next card shows
 * partly. With [landscape], each card has its picture beside the text. The cards do nothing when
 * tapped. The layout draws the section's header and the group-load error, so this draws neither.
 */
@Composable
fun UpcomingSessionsSection(
    state: UpcomingSessionsState,
    landscape: Boolean,
    modifier: Modifier = Modifier,
) {
  val colors = gameManagementColors()
  when (state) {
    UpcomingSessionsState.Loading -> LoadingCard(colors, modifier)
    UpcomingSessionsState.Empty -> EmptyCard(colors, modifier)
    UpcomingSessionsState.Error -> ErrorCard(colors, modifier)
    is UpcomingSessionsState.Sessions -> SessionPager(state.items, landscape, colors, modifier)
  }
}

/** The swipeable row of [items]' cards. */
@Composable
private fun SessionPager(
    items: List<UpcomingSession>,
    landscape: Boolean,
    colors: GameManagementColors,
    modifier: Modifier,
) {
  val pagerState = rememberPagerState(pageCount = { items.size })
  // The peek is on the right until the last card is reached, then on the left, so that the last
  // card ends at the pager's right edge instead of stopping short of it.
  val onLast = items.size > 1 && pagerState.currentPage == items.lastIndex
  val endPeek by
      animateDpAsState(if (items.size > 1 && !onLast) NEXT_CARD_PEEK else 0.dp, label = "endPeek")
  val startPeek by animateDpAsState(if (onLast) NEXT_CARD_PEEK else 0.dp, label = "startPeek")
  HorizontalPager(
      state = pagerState,
      modifier = modifier.fillMaxWidth().testTag(C.Tag.home_upcoming_pager),
      contentPadding = PaddingValues(start = startPeek, end = endPeek),
      pageSpacing = CARD_SPACING,
      // The pager is as tall as the tallest card it composes; composing all of them keeps the
      // height the same on every page, as the help sheet's pager does.
      beyondViewportPageCount = items.size,
      verticalAlignment = Alignment.Top,
      key = { items[it].groupId },
  ) { index ->
    SessionCard(
        session = items[index],
        landscape = landscape,
        colors = colors,
        modifier =
            Modifier.semantics(mergeDescendants = true) {}.testTag(C.Tag.homeUpcomingCard(index)),
    )
  }
}

/**
 * One card: the group's picture with its role, then its name, the date and time, and the place. The
 * picture is the group's default one, covered by its cover once that has loaded, so the default
 * stays while the cover loads and when it fails.
 */
@Composable
private fun SessionCard(
    session: UpcomingSession,
    landscape: Boolean,
    colors: GameManagementColors,
    modifier: Modifier = Modifier,
) {
  val picture: @Composable (Modifier) -> Unit = { imageModifier ->
    Box(modifier = imageModifier) {
      Image(
          painter = painterResource(session.imageRes),
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.matchParentSize().testTag(C.Tag.home_upcoming_image),
      )
      session.coverUrl?.let { url ->
        AsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize().testTag(C.Tag.home_upcoming_cover),
        )
      }
      RoleBadge(
          isGameMaster = session.isGameMaster,
          colors = colors,
          modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
      )
    }
  }
  val details: @Composable (Modifier) -> Unit = { detailsModifier ->
    Column(modifier = detailsModifier.padding(12.dp), verticalArrangement = Arrangement.Center) {
      Text(
          text = session.groupName,
          color = colors.text,
          style = MaterialTheme.typography.titleLarge,
          fontFamily = FontFamily.Serif,
          maxLines = if (landscape) 2 else 1,
          overflow = TextOverflow.Ellipsis,
      )
      DetailLine(
          Icons.Filled.Event,
          formatSessionStart(session.dateTime),
          colors,
          maxLines = if (landscape) LANDSCAPE_DATE_LINES else 1,
      )
      DetailLine(Icons.Filled.Place, session.placeName, colors)
    }
  }
  val cardModifier = modifier.fillMaxWidth().homeCard(colors)
  if (landscape) {
    // The intrinsic height lets the picture fill the card's height, set by the text.
    Row(modifier = cardModifier.height(IntrinsicSize.Min)) {
      picture(Modifier.width(LANDSCAPE_IMAGE_WIDTH).fillMaxHeight())
      details(Modifier.weight(1f))
    }
  } else {
    Column(modifier = cardModifier) {
      picture(Modifier.fillMaxWidth().height(PORTRAIT_IMAGE_HEIGHT))
      details(Modifier)
    }
  }
}

/** One detail on a card, with an [icon] and up to [maxLines] lines of [text]. */
@Composable
private fun DetailLine(
    icon: ImageVector,
    text: String,
    colors: GameManagementColors,
    maxLines: Int = 1,
) {
  Row(
      modifier = Modifier.padding(top = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
    Text(
        text = text,
        color = colors.text,
        style = MaterialTheme.typography.bodyMedium,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
  }
}

/** The card shown while the sessions load. */
@Composable
private fun LoadingCard(colors: GameManagementColors, modifier: Modifier) {
  MessageCard(colors, modifier.testTag(C.Tag.home_upcoming_loading), minHeight = 96.dp) {
    CircularProgressIndicator(
        color = colors.accent,
        modifier = Modifier.size(24.dp),
        strokeWidth = 2.dp,
    )
    Text(
        text = stringResource(R.string.home_upcoming_loading),
        color = colors.secondaryText,
        style = MaterialTheme.typography.bodyMedium,
    )
  }
}

/** The slim card shown when no session is planned. */
@Composable
private fun EmptyCard(colors: GameManagementColors, modifier: Modifier) {
  MessageCard(colors, modifier.testTag(C.Tag.home_upcoming_empty), minHeight = 56.dp) {
    Icon(
        Icons.Filled.Event,
        contentDescription = null,
        tint = colors.secondaryText,
        modifier = Modifier.size(20.dp),
    )
    Text(
        text = stringResource(R.string.home_upcoming_empty),
        color = colors.secondaryText,
        style = MaterialTheme.typography.bodyMedium,
    )
  }
}

/** The card shown when the session listener fails. */
@Composable
private fun ErrorCard(colors: GameManagementColors, modifier: Modifier) {
  MessageCard(colors, modifier.testTag(C.Tag.home_upcoming_error), minHeight = 56.dp) {
    Icon(
        Icons.Filled.ErrorOutline,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.error,
        modifier = Modifier.size(20.dp),
    )
    Text(
        text = stringResource(R.string.home_upcoming_error),
        color = colors.text,
        style = MaterialTheme.typography.bodyMedium,
    )
  }
}

/** A bordered card with [content] in a row, at least [minHeight] tall. */
@Composable
private fun MessageCard(
    colors: GameManagementColors,
    modifier: Modifier,
    minHeight: Dp,
    content: @Composable () -> Unit,
) {
  Row(
      modifier =
          modifier
              .fillMaxWidth()
              .heightIn(min = minHeight)
              .homeCard(colors)
              .padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    content()
  }
}
