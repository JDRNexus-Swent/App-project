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
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.image.ImageError
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.utils.FakeImageRepository
import com.github.se.jdrnexus.utils.NavigationWorkspaceRepository
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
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
  private val image =
      JDRFile(
          id = "image-1",
          name = "Kingdom Map",
          ownerId = "user-1",
          type = DocumentType.IMAGE,
          content = "images/user-1/image-1",
      )
  private val workspace = NavigationWorkspaceRepository(listOf(image))
  private var backs = 0

  /** A small PNG on disk, so Coil opens it without network. */
  private val pictureLink: String by lazy {
    val file = File(context.cacheDir, "viewer-test.png")
    file.outputStream().use {
      Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888)
          .compress(Bitmap.CompressFormat.PNG, 100, it)
    }
    Uri.fromFile(file).toString()
  }

  private fun showViewer(imageRepository: FakeImageRepository, fileId: String = image.id) {
    val viewModel = ImageViewerViewModel(fileId, imageRepository)
    composeTestRule.setContent { ImageViewerScreen(viewModel, onBack = { backs++ }) }
  }

  private fun waitForTag(tag: String) {
    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
  }

  @Test
  fun showsLoadingThenThePictureTitledWithTheFileName() {
    val gate = CompletableDeferred<Unit>()
    showViewer(
        FakeImageRepository(
            workspaceRepository = workspace,
            downloadGate = gate,
            linkFor = { pictureLink },
        )
    )

    composeTestRule.onNodeWithTag(C.Tag.image_viewer_loading).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.image_default_name))
        .assertIsDisplayed()

    gate.complete(Unit)
    waitForTag(C.Tag.image_viewer_picture)
    composeTestRule.onNodeWithText(image.name).assertIsDisplayed()
    // The indicator goes once Coil has drawn the picture.
    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithTag(C.Tag.image_viewer_loading).fetchSemanticsNodes().isEmpty()
    }
    composeTestRule.onNodeWithTag(C.Tag.image_viewer_error).assertDoesNotExist()
  }

  @Test
  fun errorShowsItsMessageAndRetryLoadsThePicture() {
    val imageRepository =
        FakeImageRepository(
            workspaceRepository = workspace,
            downloadFailure = ImageError.NETWORK,
            linkFor = { pictureLink },
        )
    showViewer(imageRepository)

    waitForTag(C.Tag.image_viewer_error)
    composeTestRule
        .onNodeWithText(context.getString(R.string.image_viewer_error_network))
        .assertIsDisplayed()

    imageRepository.downloadFailure = null
    composeTestRule.onNodeWithTag(C.Tag.image_viewer_retry).performClick()

    waitForTag(C.Tag.image_viewer_picture)
    composeTestRule.onNodeWithTag(C.Tag.image_viewer_error).assertDoesNotExist()
  }

  @Test
  fun missingFileShowsTheNotFoundMessage() {
    showViewer(FakeImageRepository(workspaceRepository = workspace), fileId = "deleted")

    waitForTag(C.Tag.image_viewer_error)
    composeTestRule
        .onNodeWithText(context.getString(R.string.image_viewer_error_not_found))
        .assertIsDisplayed()
  }

  @Test
  fun pictureThatCannotBeOpenedShowsTheUnknownError() {
    val missing = Uri.fromFile(File(context.cacheDir, "missing.png")).toString()
    showViewer(FakeImageRepository(workspaceRepository = workspace, linkFor = { missing }))

    waitForTag(C.Tag.image_viewer_error)
    composeTestRule
        .onNodeWithText(context.getString(R.string.image_viewer_error_unknown))
        .assertIsDisplayed()
  }

  @Test
  fun backButtonLeaves() {
    showViewer(FakeImageRepository(workspaceRepository = workspace, linkFor = { pictureLink }))

    composeTestRule.onNodeWithTag(C.Tag.shared_back_button).performClick()

    assertEquals(1, backs)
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
