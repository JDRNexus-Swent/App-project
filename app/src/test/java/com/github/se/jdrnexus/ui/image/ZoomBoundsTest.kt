// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.image

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import org.junit.Assert.assertEquals
import org.junit.Test

class ZoomBoundsTest {
  private val box = Size(1000f, 2000f)

  // Compares by value: a clamped coordinate can be -0.0, which Offset.equals tells from 0.0.
  private fun assertOffset(expected: Offset, actual: Offset) {
    assertEquals(expected.x, actual.x, 0f)
    assertEquals(expected.y, actual.y, 0f)
  }

  @Test
  fun zoomStaysBetweenFitAndMax() {
    assertEquals(2f, zoomedScale(1f, 2f))
    assertEquals(MIN_ZOOM, zoomedScale(1f, 0.5f))
    assertEquals(MAX_ZOOM, zoomedScale(4f, 2f))
  }

  @Test
  fun pinchKeepsThePointUnderTheFingersInPlace() {
    // Doubling the zoom at 200 px right of the centre moves the picture 200 px left, so the point
    // that was under the fingers (200 px from the centre at 1×, 400 px at 2×) stays at x = 700.
    assertOffset(Offset(-200f, 0f), zoomedOffset(Offset.Zero, 2f, Offset(700f, 1000f), box))
    // At the centre, only the existing offset is scaled.
    assertOffset(Offset(200f, 100f), zoomedOffset(Offset(100f, 50f), 2f, box.center, box))
  }

  @Test
  fun fittedSizeKeepsTheAspectRatioInsideTheBox() {
    assertEquals(Size(1000f, 500f), fittedSize(Size(4000f, 2000f), box))
    assertEquals(Size(500f, 2000f), fittedSize(Size(100f, 400f), box))
  }

  @Test
  fun fittedSizeIsTheBoxWhileThePictureSizeIsUnknown() {
    assertEquals(box, fittedSize(Size.Unspecified, box))
    assertEquals(box, fittedSize(Size.Zero, box))
  }

  @Test
  fun fittedPictureCannotMove() {
    assertOffset(Offset.Zero, boundedOffset(Offset(300f, -300f), 1f, box, box))
  }

  @Test
  fun zoomedPictureMovesUntilItsEdgesReachTheBox() {
    // At 2x, a 1000 x 500 picture is 2000 x 1000: 500 to spare on each side horizontally, and
    // still shorter than the 2000-high box, so it stays centred vertically.
    val content = Size(1000f, 500f)
    assertOffset(Offset(200f, 0f), boundedOffset(Offset(200f, 50f), 2f, content, box))
    assertOffset(Offset(500f, 0f), boundedOffset(Offset(900f, 0f), 2f, content, box))
    assertOffset(Offset(-500f, 0f), boundedOffset(Offset(-900f, -80f), 2f, content, box))
  }
}
