// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.image

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.image.ImageError
import com.github.se.jdrnexus.resources.C
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.UnknownHostException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
// Native graphics, so Coil decodes the test picture as on a device.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImageViewerScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private var backs = 0
  private var retries = 0
  private val imageFailures = mutableListOf<Boolean>()

  /** Puts back Coil's default loader after a test that replaced it. */
  @After
  fun restoreImageLoader() {
    SingletonImageLoader.reset()
  }

  /** A small PNG on disk, so Coil opens it without network. */
  private val pictureLink: String by lazy {
    val file = File(context.cacheDir, "viewer-test.png")
    file.outputStream().use {
      Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888)
          .compress(Bitmap.CompressFormat.PNG, 100, it)
    }
    Uri.fromFile(file).toString()
  }

  private fun showViewer(state: ImageViewerUiState) {
    composeTestRule.setContent {
      ImageViewerContent(
          state = state,
          onBack = { backs++ },
          onRetry = { retries++ },
          onImageLoadFailed = { imageFailures += it },
      )
    }
  }

  private fun waitForTag(tag: String, present: Boolean = true) {
    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() == present
    }
  }

  @Test
  fun loadingShowsTheIndicatorUnderTheDefaultTitle() {
    showViewer(ImageViewerUiState.Loading)

    composeTestRule.onNodeWithTag(C.Tag.image_viewer_loading).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.image_default_name))
        .assertIsDisplayed()
  }

  @Test
  fun readyShowsThePictureTitledWithTheFileName() {
    showViewer(ImageViewerUiState.Ready("Kingdom Map", pictureLink))

    composeTestRule.onNodeWithTag(C.Tag.image_viewer_picture).assertIsDisplayed()
    composeTestRule.onNodeWithText("Kingdom Map").assertIsDisplayed()
    // The indicator goes once Coil has drawn the picture.
    waitForTag(C.Tag.image_viewer_loading, present = false)
    composeTestRule.onNodeWithTag(C.Tag.image_viewer_error).assertDoesNotExist()
    assertEquals(emptyList<Boolean>(), imageFailures)
  }

  @Test
  fun errorShowsItsMessageAndRetryAsksAgain() {
    showViewer(ImageViewerUiState.Error(ImageError.NETWORK))

    composeTestRule
        .onNodeWithText(context.getString(R.string.image_viewer_error_network))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.image_viewer_retry).performClick()

    assertEquals(1, retries)
  }

  @Test
  fun pictureThatCannotBeOpenedIsReportedAsNotANetworkFailure() {
    val missing = Uri.fromFile(File(context.cacheDir, "missing.png")).toString()
    showViewer(ImageViewerUiState.Ready("Kingdom Map", missing))

    composeTestRule.waitUntil(5_000) { imageFailures.isNotEmpty() }
    assertEquals(listOf(false), imageFailures)
  }

  @Test
  fun pictureThatCannotBeReachedIsReportedAsANetworkFailure() {
    // A loader that answers every request with a connection error, so no network is used.
    SingletonImageLoader.setUnsafe(
        ImageLoader.Builder(context)
            .components {
              add(
                  Interceptor { chain ->
                    ErrorResult(null, chain.request, UnknownHostException("offline"))
                  }
              )
            }
            .build()
    )
    showViewer(ImageViewerUiState.Ready("Kingdom Map", "https://example.invalid/map.png"))

    composeTestRule.waitUntil(5_000) { imageFailures.isNotEmpty() }
    assertEquals(listOf(true), imageFailures)
  }

  @Test
  fun backButtonLeaves() {
    showViewer(ImageViewerUiState.Loading)

    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()

    assertEquals(1, backs)
  }

  @Test
  fun onlyConnectionFailuresAreNetworkFailures() {
    assertTrue(UnknownHostException("offline").isNetworkFailure())
    assertTrue(IOException("connection reset").isNetworkFailure())
    assertFalse(FileNotFoundException("missing.png").isNetworkFailure())
    // Coil reports an HTTP error answer (an expired link) as a RuntimeException.
    assertFalse(RuntimeException("HTTP 403").isNetworkFailure())
  }

  @Test
  fun eachCauseHasItsOwnMessage() {
    assertEquals(R.string.image_viewer_error_not_found, ImageError.NOT_FOUND.viewerMessageRes)
    assertEquals(
        R.string.image_viewer_error_permission,
        ImageError.PERMISSION_DENIED.viewerMessageRes,
    )
    assertEquals(R.string.image_viewer_error_network, ImageError.NETWORK.viewerMessageRes)
    for (other in
        listOf(
            ImageError.NOT_SIGNED_IN,
            ImageError.NOT_AN_IMAGE,
            ImageError.TOO_LARGE,
            ImageError.UNSUPPORTED_FORMAT,
            ImageError.UNKNOWN,
        )) {
      assertEquals(R.string.image_viewer_error_unknown, other.viewerMessageRes)
    }
  }
}
