// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.annotation.DrawableRes
import androidx.test.core.app.ApplicationProvider
import com.github.se.jdrnexus.R
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * Checks that the drawing of each app logo sits in the middle of its image. The profile screen
 * shows the logo cropped to a circle as the default picture, so a logo drawn off-centre in its file
 * shows off-centre in the circle.
 */
// Native graphics: Robolectric then really decodes the PNG pixels.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class AppLogoCenteringTest {

  private val context = ApplicationProvider.getApplicationContext<Context>()

  @Test
  fun lightLogoIsDrawnInTheMiddleOfItsImage() {
    assertDrawingIsCentered(R.drawable.app_logo_light, "app_logo_light")
  }

  @Test
  fun darkLogoIsDrawnInTheMiddleOfItsImage() {
    assertDrawingIsCentered(R.drawable.app_logo_dark, "app_logo_dark")
  }

  /**
   * Fails unless the box around the visible pixels of [logo] has its centre within
   * [MAX_OFFSET_FRACTION] of the image's centre, on each axis.
   */
  private fun assertDrawingIsCentered(@DrawableRes logo: Int, name: String) {
    // Not scaled to the screen density, so the pixels are those of the file.
    val options = BitmapFactory.Options().apply { inScaled = false }
    val bitmap = BitmapFactory.decodeResource(context.resources, logo, options)
    var left = bitmap.width
    var right = -1
    var top = bitmap.height
    var bottom = -1
    for (y in 0 until bitmap.height) {
      for (x in 0 until bitmap.width) {
        if (Color.alpha(bitmap.getPixel(x, y)) > VISIBLE_ALPHA) {
          left = minOf(left, x)
          right = maxOf(right, x)
          top = minOf(top, y)
          bottom = maxOf(bottom, y)
        }
      }
    }
    assertTrue("$name has no visible pixel", right >= 0)
    val offsetX = abs((left + right) / 2f - (bitmap.width - 1) / 2f) / bitmap.width
    val offsetY = abs((top + bottom) / 2f - (bitmap.height - 1) / 2f) / bitmap.height
    assertTrue(
        "$name drawing is off-centre horizontally by $offsetX",
        offsetX <= MAX_OFFSET_FRACTION,
    )
    assertTrue("$name drawing is off-centre vertically by $offsetY", offsetY <= MAX_OFFSET_FRACTION)
  }

  private companion object {
    /** Pixels more opaque than this belong to the drawing; the background is transparent. */
    const val VISIBLE_ALPHA = 40

    /** Largest gap allowed between the drawing's centre and the image's, as a share of its size. */
    const val MAX_OFFSET_FRACTION = 0.01f
  }
}
