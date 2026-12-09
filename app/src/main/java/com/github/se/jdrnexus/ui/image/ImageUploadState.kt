// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.image

import com.github.se.jdrnexus.model.image.ImageError

/**
 * Upload of a picked image, as shown by the personal space and the group workspace.
 *
 * @property progress Fraction uploaded, from 0 to 1, while an upload runs; null when none runs.
 * @property error Why the last upload failed, kept until the screen has shown it.
 */
data class ImageUploadState(val progress: Float? = null, val error: ImageError? = null) {
  /** Whether an upload is running; a new one is refused until it ends. */
  val isUploading: Boolean
    get() = progress != null
}
