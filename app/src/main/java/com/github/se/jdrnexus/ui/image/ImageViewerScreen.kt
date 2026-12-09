// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.image

import androidx.annotation.StringRes
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.image.ImageError
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.AppTopBar
import java.io.FileNotFoundException
import java.io.IOException

/**
 * Shows one image file full screen, as loaded by [viewModel]; the display itself is
 * [ImageViewerContent].
 *
 * @param viewModel Loads the image file and its download link.
 * @param onBack Called by the top bar's back button; system back is left to the navigation.
 */
@Composable
fun ImageViewerScreen(viewModel: ImageViewerViewModel, onBack: () -> Unit) {
  val state by viewModel.uiState.collectAsState()
  ImageViewerContent(
      state = state,
      onBack = onBack,
      onRetry = viewModel::retry,
      onImageLoadFailed = viewModel::onImageLoadFailed,
  )
}

/**
 * The image viewer for [state]: a loading indicator, the picture, or an error with a retry button.
 * The picture is fitted to the screen; pinching zooms it (from [MIN_ZOOM] to [MAX_ZOOM]) around the
 * fingers and dragging moves it, without its edges ever entering the screen. Zoom and position are
 * not kept across rotation: the picture is fitted to the new screen again.
 *
 * @param state What to show.
 * @param onBack Called by the top bar's back button.
 * @param onRetry Called by the retry button of the error.
 * @param onImageLoadFailed Called when the picture of a [ImageViewerUiState.Ready] cannot be
 *   downloaded, with whether the failure came from the network.
 */
@Composable
internal fun ImageViewerContent(
    state: ImageViewerUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onImageLoadFailed: (isNetwork: Boolean) -> Unit,
) {
  Scaffold(
      topBar = {
        AppTopBar(
            title =
                (state as? ImageViewerUiState.Ready)?.name
                    ?: stringResource(R.string.image_default_name),
            onBack = onBack,
        )
      },
  ) { padding ->
    Box(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentAlignment = Alignment.Center,
    ) {
      when (state) {
        ImageViewerUiState.Loading -> LoadingIndicator()
        is ImageViewerUiState.Error -> ViewerError(state.error, onRetry = onRetry)
        is ImageViewerUiState.Ready ->
            ZoomableImage(url = state.url, name = state.name, onFailed = onImageLoadFailed)
      }
    }
  }
}

/**
 * Whether Coil failed to download a picture because of the connection. Coil reports transport
 * failures as [IOException]; an HTTP error answer and a missing local file are not network
 * problems.
 */
internal fun Throwable.isNetworkFailure(): Boolean =
    this is IOException && this !is FileNotFoundException

/** Text shown by the image viewer when it cannot show the picture because of this error. */
@get:StringRes
internal val ImageError.viewerMessageRes: Int
  get() =
      when (this) {
        ImageError.NOT_FOUND -> R.string.image_viewer_error_not_found
        ImageError.PERMISSION_DENIED -> R.string.image_viewer_error_permission
        ImageError.NETWORK -> R.string.image_viewer_error_network
        // The viewer only opens image files of a signed-in user, so these only come from an
        // unexpected state.
        ImageError.NOT_SIGNED_IN,
        ImageError.NOT_AN_IMAGE,
        ImageError.TOO_LARGE,
        ImageError.UNSUPPORTED_FORMAT,
        ImageError.UNKNOWN -> R.string.image_viewer_error_unknown
      }

@Composable
private fun LoadingIndicator() {
  CircularProgressIndicator(modifier = Modifier.testTag(C.Tag.image_viewer_loading))
}

/** The message of [error] and a button that loads the image again. */
@Composable
private fun ViewerError(error: ImageError, onRetry: () -> Unit) {
  Column(
      modifier = Modifier.padding(16.dp).testTag(C.Tag.image_viewer_error),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
        stringResource(error.viewerMessageRes),
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
    )
    Button(onClick = onRetry, modifier = Modifier.testTag(C.Tag.image_viewer_retry)) {
      Text(stringResource(R.string.image_viewer_retry))
    }
  }
}

/**
 * The picture at [url], fitted to the available space, with pinch-to-zoom and drag. A loading
 * indicator shows until the picture is drawn; [onFailed] is called if it cannot be downloaded, with
 * whether the network caused it.
 */
@Composable
private fun ZoomableImage(url: String, name: String, onFailed: (isNetwork: Boolean) -> Unit) {
  var boxSize by remember { mutableStateOf(Size.Zero) }
  var imageSize by remember(url) { mutableStateOf(Size.Unspecified) }
  var isLoading by remember(url) { mutableStateOf(true) }
  var scale by remember(url) { mutableFloatStateOf(MIN_ZOOM) }
  var offset by remember(url) { mutableStateOf(Offset.Zero) }
  val transformState = rememberTransformableState { centroid, zoomChange, panChange, _ ->
    val newScale = zoomedScale(scale, zoomChange)
    val moved = zoomedOffset(offset, newScale / scale, centroid, boxSize) + panChange
    offset = boundedOffset(moved, newScale, fittedSize(imageSize, boxSize), boxSize)
    scale = newScale
  }
  Box(
      modifier =
          Modifier.fillMaxSize()
              .onSizeChanged { boxSize = it.toSize() }
              .transformable(transformState)
              .testTag(C.Tag.image_viewer_picture),
      contentAlignment = Alignment.Center,
  ) {
    AsyncImage(
        model = url,
        contentDescription = name,
        contentScale = ContentScale.Fit,
        modifier =
            Modifier.fillMaxSize().graphicsLayer {
              scaleX = scale
              scaleY = scale
              translationX = offset.x
              translationY = offset.y
            },
        onState = { painterState ->
          when (painterState) {
            is AsyncImagePainter.State.Success -> {
              imageSize = painterState.painter.intrinsicSize
              isLoading = false
            }
            is AsyncImagePainter.State.Error ->
                onFailed(painterState.result.throwable.isNetworkFailure())
            else -> Unit
          }
        },
    )
    if (isLoading) LoadingIndicator()
  }
}
