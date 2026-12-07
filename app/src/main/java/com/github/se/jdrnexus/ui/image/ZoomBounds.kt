// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.image

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.times

/** Smallest zoom of [ImageViewerScreen]: the picture fitted to the screen. */
internal const val MIN_ZOOM = 1f

/** Largest zoom of [ImageViewerScreen]. */
internal const val MAX_ZOOM = 5f

/** The zoom after a pinch of [zoomChange] from [scale], kept between [MIN_ZOOM] and [MAX_ZOOM]. */
internal fun zoomedScale(scale: Float, zoomChange: Float): Float =
    (scale * zoomChange).coerceIn(MIN_ZOOM, MAX_ZOOM)

/**
 * The offset after zooming by [zoom] (new scale / old scale) around [centroid], a point of the box
 * of [boxSize], so that the part of the picture under the fingers stays under them. The picture is
 * drawn zoomed around the centre of the box and moved by the offset.
 */
internal fun zoomedOffset(offset: Offset, zoom: Float, centroid: Offset, boxSize: Size): Offset =
    offset * zoom + (centroid - boxSize.center) * (1 - zoom)

/**
 * The size a picture of [imageSize] is drawn at inside [boxSize] with [ContentScale.Fit], or
 * [boxSize] while the picture's size is not known.
 */
internal fun fittedSize(imageSize: Size, boxSize: Size): Size =
    if (!imageSize.isSpecified || imageSize.minDimension <= 0f || boxSize.minDimension <= 0f) {
      boxSize
    } else {
      imageSize * ContentScale.Fit.computeScaleFactor(imageSize, boxSize)
    }

/**
 * [offset] kept so that a picture drawn at [contentSize], zoomed by [scale] around the centre of
 * [boxSize], never moves its edges inside the box: along an axis where the zoomed picture is
 * smaller than the box, it stays centred.
 */
internal fun boundedOffset(offset: Offset, scale: Float, contentSize: Size, boxSize: Size): Offset {
  val maxX = ((contentSize.width * scale - boxSize.width) / 2).coerceAtLeast(0f)
  val maxY = ((contentSize.height * scale - boxSize.height) / 2).coerceAtLeast(0f)
  return Offset(offset.x.coerceIn(-maxX, maxX), offset.y.coerceIn(-maxY, maxY))
}
