// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.runtime.Composable

/**
 * Remembers the Android photo picker, limited to images. Calling the returned function opens the
 * picker; [onPicked] receives the chosen picture, and nothing happens when the user closes the
 * picker without choosing one.
 */
@Composable
fun rememberImagePicker(onPicked: (Uri) -> Unit): () -> Unit {
  val launcher = rememberLauncherForActivityResult(PickVisualMedia()) { uri -> uri?.let(onPicked) }
  return { launcher.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
}

/**
 * Returns the display name of the picture at [image] without its image extension (`"map.png"` gives
 * `"map"`), or [fallback] when [contentResolver] does not know a non-blank name for it or the name
 * is only digits, as the media id the Android photo picker gives instead of a file name. Only a
 * `.jpg`, `.jpeg`, `.png` or `.webp` ending is dropped, so a name without one keeps its dots (`"Dr.
 * Dre"` stays `"Dr. Dre"`).
 */
fun pickedImageName(contentResolver: ContentResolver, image: Uri, fallback: String): String {
  val displayName =
      try {
        contentResolver.query(image, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
          if (it.moveToFirst() && !it.isNull(0)) it.getString(0) else null
        }
      } catch (_: Exception) {
        // A provider that refuses the query only loses the name: the upload still checks the file.
        null
      }
  val name = displayName?.let(::withoutImageExtension)?.trim()
  // The Android photo picker gives a picture's media id ("1000012345.jpg"), not its file name.
  return if (name.isNullOrEmpty() || name.all(Char::isDigit)) fallback else name
}

/** The extensions of the picture types an upload accepts, which [pickedImageName] drops. */
private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

private fun withoutImageExtension(name: String): String {
  val extension = name.substringAfterLast('.', missingDelimiterValue = "")
  return if (extension.lowercase() in IMAGE_EXTENSIONS) name.substringBeforeLast('.') else name
}
