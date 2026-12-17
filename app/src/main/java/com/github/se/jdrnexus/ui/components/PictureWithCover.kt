// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import coil3.compose.AsyncImage

/**
 * A group's picture: [defaultPicture] is always drawn, and the group's cover at [coverUrl], when it
 * has one, is drawn over it once loaded. So the default picture shows while the cover loads, when
 * it fails, and when the group has no cover. Then [overlay] is drawn above both, for content that
 * must stay visible over the cover.
 *
 * The cover fills exactly the box set by [modifier] and [defaultPicture], cropped to it: a cover of
 * any shape never changes the size of the box. It is decorative, so it has no content description.
 *
 * @param coverUrl download link of the group's cover, or null to show only [defaultPicture].
 * @param coverTag test tag of the cover, drawn only when [coverUrl] is set.
 * @param contentAlignment where [defaultPicture] and [overlay] place their children by default.
 */
@Composable
fun PictureWithCover(
    coverUrl: String?,
    coverTag: String,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.TopStart,
    overlay: @Composable BoxScope.() -> Unit = {},
    defaultPicture: @Composable BoxScope.() -> Unit,
) {
  Box(modifier = modifier, contentAlignment = contentAlignment) {
    defaultPicture()
    if (coverUrl != null) {
      AsyncImage(
          model = coverUrl,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          // matchParentSize, unlike fillMaxSize, is left out when the Box measures itself, so a
          // cover never makes the box larger than its default picture.
          modifier = Modifier.matchParentSize().testTag(coverTag),
      )
    }
    overlay()
  }
}
