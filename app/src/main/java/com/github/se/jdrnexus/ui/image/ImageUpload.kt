// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.image

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.image.ImageError
import com.github.se.jdrnexus.model.text.cutToLength
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.DialogFrame
import com.github.se.jdrnexus.ui.components.FileNameSupportingText
import com.github.se.jdrnexus.ui.components.NeedsConnectionHint
import com.github.se.jdrnexus.ui.components.appFieldColors
import com.github.se.jdrnexus.ui.components.pickedImageName
import com.github.se.jdrnexus.ui.components.rememberImagePicker
import kotlin.math.roundToInt

/** Text shown to the user when an image upload fails with this error. */
@get:StringRes
val ImageError.messageRes: Int
  get() =
      when (this) {
        ImageError.TOO_LARGE -> R.string.image_error_too_large
        ImageError.UNSUPPORTED_FORMAT -> R.string.image_error_format
        ImageError.NETWORK -> R.string.image_error_network
        ImageError.NOT_SIGNED_IN -> R.string.image_error_not_signed_in
        ImageError.PERMISSION_DENIED -> R.string.image_error_permission
        // An upload never reads an existing file, so these only come from an unexpected state.
        ImageError.NOT_AN_IMAGE,
        ImageError.NOT_FOUND,
        ImageError.UNKNOWN -> R.string.image_error_unknown
      }

/**
 * Remembers the photo picker used to add an image file. Once a picture is chosen, a dialog asks for
 * its name, prefilled with the picture's display name without its image extension, or empty when
 * the picker gives none (the Android photo picker only gives a media id). Upload calls [onPicked]
 * with the picture and the trimmed name, or "Image" when it is blank; Cancel, the close button,
 * back or a tap outside upload nothing. The dialog and its text survive a configuration change.
 *
 * @param renderDialogsAsWindow Whether the name dialog opens in its own window; tests render it
 *   inline, as Robolectric never settles a text field in a dialog window.
 * @param isOnline Whether the upload can reach the server. While it is false, Upload is disabled
 *   and the dialog says a connection is needed; the name typed so far is kept.
 */
@Composable
fun rememberImageFilePicker(
    renderDialogsAsWindow: Boolean,
    isOnline: Boolean = true,
    onPicked: (image: Uri, name: String) -> Unit,
): () -> Unit {
  val contentResolver = LocalContext.current.contentResolver
  val defaultName = stringResource(R.string.image_default_name)
  // The picture waiting for its name, while the dialog is open.
  var picture by rememberSaveable { mutableStateOf<Uri?>(null) }
  var name by rememberSaveable { mutableStateOf("") }
  val pick = rememberImagePicker { image ->
    name =
        pickedImageName(contentResolver, image, fallback = "").cutToLength(JDRFile.MAX_NAME_LENGTH)
    picture = image
  }
  picture?.let { image ->
    ImageNameDialog(
        name = name,
        onNameChange = { name = it.cutToLength(JDRFile.MAX_NAME_LENGTH) },
        renderAsWindow = renderDialogsAsWindow,
        isOnline = isOnline,
        onUpload = {
          picture = null
          onPicked(image, name.trim().ifEmpty { defaultName })
        },
        onCancel = { picture = null },
    )
  }
  return pick
}

/**
 * The dialog of [rememberImageFilePicker] that asks for a picture's [name] before its upload, which
 * needs the server: Upload is disabled while [isOnline] is false.
 */
@Composable
private fun ImageNameDialog(
    name: String,
    onNameChange: (String) -> Unit,
    renderAsWindow: Boolean,
    isOnline: Boolean,
    onUpload: () -> Unit,
    onCancel: () -> Unit,
) {
  DialogFrame(
      title = stringResource(R.string.image_name_dialog_title),
      tag = C.Tag.image_name_dialog,
      closeTag = C.Tag.image_name_close,
      renderAsWindow = renderAsWindow,
      onDismiss = onCancel,
  ) {
    OutlinedTextField(
        value = name,
        onValueChange = onNameChange,
        label = { Text(stringResource(R.string.workspace_name)) },
        singleLine = true,
        colors = appFieldColors(),
        supportingText = { FileNameSupportingText(name) },
        modifier = Modifier.fillMaxWidth().testTag(C.Tag.image_name_input),
    )
    NeedsConnectionHint(isOnline = isOnline, tag = C.Tag.image_name_needs_connection)
    Button(
        onClick = onUpload,
        enabled = isOnline,
        modifier = Modifier.fillMaxWidth().testTag(C.Tag.image_name_upload),
    ) {
      Text(stringResource(R.string.image_name_dialog_upload))
    }
    TextButton(
        onClick = onCancel,
        modifier = Modifier.align(Alignment.CenterHorizontally).testTag(C.Tag.image_name_cancel),
    ) {
      Text(stringResource(R.string.workspace_cancel))
    }
  }
}

/** Shows the [progress] (from 0 to 1) of a running image upload as a bar and a percentage. */
@Composable
fun ImageUploadProgress(progress: Float, modifier: Modifier = Modifier) {
  Column(
      modifier = modifier.fillMaxWidth().testTag(C.Tag.image_upload_progress),
      verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(
        text = stringResource(R.string.image_uploading, (progress * 100).roundToInt()),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
  }
}

/**
 * Shows the message of [error] in [snackbarHostState] once, then calls [onShown] so the ViewModel
 * forgets the error. Nothing happens while [error] is null. While [enabled] is false (a dialog is
 * open and would hide the snackbar), the error waits and is shown once [enabled] is true again.
 */
@Composable
fun ImageUploadErrorEffect(
    error: ImageError?,
    snackbarHostState: SnackbarHostState,
    enabled: Boolean = true,
    onShown: () -> Unit,
) {
  val message = error?.let { stringResource(it.messageRes) }
  val currentOnShown by rememberUpdatedState(onShown)
  LaunchedEffect(error, enabled) {
    if (message != null && enabled) {
      // Cleared only after the snackbar: clearing changes the key, which would cancel it.
      snackbarHostState.showSnackbar(message)
      currentOnShown()
    }
  }
}

/**
 * Asks whether to leave a screen while an image upload runs, since leaving cancels it. [onLeave]
 * leaves anyway; [onStay] (also called on outside tap or back) keeps the user and the upload on the
 * screen.
 */
@Composable
fun LeaveWhileUploadingDialog(onLeave: () -> Unit, onStay: () -> Unit) {
  AlertDialog(
      modifier = Modifier.testTag(C.Tag.image_leave_dialog),
      onDismissRequest = onStay,
      title = { Text(stringResource(R.string.image_leave_title)) },
      text = { Text(stringResource(R.string.image_leave_message)) },
      confirmButton = {
        TextButton(onClick = onLeave, modifier = Modifier.testTag(C.Tag.image_leave_confirm)) {
          Text(stringResource(R.string.image_leave_confirm))
        }
      },
      dismissButton = {
        TextButton(onClick = onStay, modifier = Modifier.testTag(C.Tag.image_leave_stay)) {
          Text(stringResource(R.string.image_leave_stay))
        }
      },
  )
}
