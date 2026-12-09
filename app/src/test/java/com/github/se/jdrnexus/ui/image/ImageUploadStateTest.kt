// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.image

import com.github.se.jdrnexus.model.image.ImageError
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests of [ImageUploadState]. */
class ImageUploadStateTest {
  @Test
  fun stateIsUploadingOnlyWhileItHasAProgress() {
    assertFalse(ImageUploadState().isUploading)
    assertFalse(ImageUploadState(error = ImageError.NETWORK).isUploading)
    assertTrue(ImageUploadState(progress = 0f).isUploading)
  }
}
