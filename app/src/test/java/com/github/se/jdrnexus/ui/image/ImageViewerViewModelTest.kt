// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.image

import com.github.se.jdrnexus.model.image.ImageError
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.utils.FakeImageRepository
import com.github.se.jdrnexus.utils.MainDispatcherRule
import com.github.se.jdrnexus.utils.NavigationWorkspaceRepository
import com.github.se.jdrnexus.utils.downloadUrlOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ImageViewerViewModelTest {
  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  private val image =
      JDRFile(
          id = "image-1",
          name = "Kingdom Map",
          ownerId = "user-1",
          type = DocumentType.IMAGE,
          content = "images/user-1/image-1",
      )
  private val lore = image.copy(id = "lore-1", type = DocumentType.TEXT)
  private val imageRepository =
      FakeImageRepository(workspaceRepository = NavigationWorkspaceRepository(listOf(image, lore)))

  private fun viewModel(fileId: String = image.id) = ImageViewerViewModel(fileId, imageRepository)

  @Test
  fun loadsTheNameAndDownloadLinkOfTheImage() = runTest {
    val viewModel = viewModel()
    assertEquals(ImageViewerUiState.Loading, viewModel.uiState.value)

    advanceUntilIdle()

    assertEquals(
        ImageViewerUiState.Ready(image.name, downloadUrlOf(image)),
        viewModel.uiState.value,
    )
  }

  @Test
  fun missingFileIsNotFound() = runTest {
    val viewModel = viewModel(fileId = "deleted")
    advanceUntilIdle()

    assertEquals(ImageViewerUiState.Error(ImageError.NOT_FOUND), viewModel.uiState.value)
    assertEquals(emptyList<JDRFile>(), imageRepository.downloadRequests)
  }

  @Test
  fun fileThatIsNotAnImageIsRefused() = runTest {
    val viewModel = viewModel(fileId = lore.id)
    advanceUntilIdle()

    assertEquals(ImageViewerUiState.Error(ImageError.NOT_AN_IMAGE), viewModel.uiState.value)
  }

  @Test
  fun downloadLinkFailureKeepsItsCause() = runTest {
    for (error in listOf(ImageError.PERMISSION_DENIED, ImageError.NETWORK, ImageError.NOT_FOUND)) {
      imageRepository.downloadFailure = error
      val viewModel = viewModel()
      advanceUntilIdle()

      assertEquals(ImageViewerUiState.Error(error), viewModel.uiState.value)
    }
  }

  @Test
  fun retryAfterAnErrorLoadsAgain() = runTest {
    imageRepository.downloadFailure = ImageError.NETWORK
    val viewModel = viewModel()
    advanceUntilIdle()

    imageRepository.downloadFailure = null
    viewModel.retry()
    assertEquals(ImageViewerUiState.Loading, viewModel.uiState.value)
    advanceUntilIdle()

    assertEquals(
        ImageViewerUiState.Ready(image.name, downloadUrlOf(image)),
        viewModel.uiState.value,
    )
    assertEquals(2, imageRepository.downloadRequests.size)
  }

  @Test
  fun retryWhileLoadingDoesNotLoadTwice() = runTest {
    val gate = CompletableDeferred<Unit>()
    imageRepository.downloadGate = gate
    val viewModel = viewModel()
    runCurrent()

    viewModel.retry()
    viewModel.retry()
    gate.complete(Unit)
    advanceUntilIdle()

    assertEquals(1, imageRepository.downloadRequests.size)
    assertEquals(
        ImageViewerUiState.Ready(image.name, downloadUrlOf(image)),
        viewModel.uiState.value,
    )
  }

  @Test
  fun pictureThatFailsToDownloadShowsItsCauseAndRetryClearsIt() = runTest {
    val viewModel = viewModel()
    advanceUntilIdle()

    for ((isNetwork, error) in listOf(true to ImageError.NETWORK, false to ImageError.UNKNOWN)) {
      viewModel.onImageLoadFailed(isNetwork)
      assertEquals(ImageViewerUiState.Error(error), viewModel.uiState.value)

      viewModel.retry()
      advanceUntilIdle()
      assertEquals(
          ImageViewerUiState.Ready(image.name, downloadUrlOf(image)),
          viewModel.uiState.value,
      )
    }
  }

  @Test
  fun pictureFailureOutsideReadyChangesNothing() = runTest {
    imageRepository.downloadFailure = ImageError.NETWORK
    val viewModel = viewModel()
    viewModel.onImageLoadFailed(isNetwork = false)
    assertEquals(ImageViewerUiState.Loading, viewModel.uiState.value)

    advanceUntilIdle()
    viewModel.onImageLoadFailed(isNetwork = false)
    assertEquals(ImageViewerUiState.Error(ImageError.NETWORK), viewModel.uiState.value)
  }
}
