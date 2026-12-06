// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.image

/** The [ImageError] of a failed [ImageRepository] call, or [ImageError.UNKNOWN] for any other. */
fun Throwable.toImageError(): ImageError = (this as? ImageException)?.error ?: ImageError.UNKNOWN
