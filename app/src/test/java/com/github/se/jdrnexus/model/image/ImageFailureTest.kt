// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.image

import org.junit.Assert.assertEquals
import org.junit.Test

/** Tests of [toImageError]. */
class ImageFailureTest {
  @Test
  fun imageExceptionKeepsItsErrorAndAnyOtherFailureIsUnknown() {
    assertEquals(ImageError.TOO_LARGE, ImageException(ImageError.TOO_LARGE).toImageError())
    assertEquals(ImageError.UNKNOWN, IllegalStateException("boom").toImageError())
  }
}
