// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.image

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.jdrnexus.model.image.ImageError
import com.github.se.jdrnexus.model.image.ImageRepository
import com.github.se.jdrnexus.model.image.toImageError
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What the image viewer shows. */
sealed interface ImageViewerUiState {
  /** The image file and its download link are being read. */
  data object Loading : ImageViewerUiState

  /** The picture of the image file named [name] can be downloaded from [url]. */
  data class Ready(val name: String, val url: String) : ImageViewerUiState

  /** The picture cannot be shown, because of [error]. */
  data class Error(val error: ImageError) : ImageViewerUiState
}

/**
 * Loads the image file [fileId] for [ImageViewerScreen]: reads the file through
 * [WorkspaceRepository.getFile], then its download link through [ImageRepository.getDownloadUrl],
 * which refuses a file that is not an image. A missing file is [ImageError.NOT_FOUND]; any other
 * failure keeps the [ImageError] of the repository. Created per navigation entry, so the loaded
 * state survives rotation.
 */
class ImageViewerViewModel(
    private val fileId: String,
    private val workspaceRepository: WorkspaceRepository,
    private val imageRepository: ImageRepository,
) : ViewModel() {
  private val _uiState = MutableStateFlow<ImageViewerUiState>(ImageViewerUiState.Loading)

  /** The current state of the viewer; starts loading at once. */
  val uiState: StateFlow<ImageViewerUiState> = _uiState.asStateFlow()

  init {
    load()
  }

  /**
   * Loads the image again after an error. Does nothing while it is loading, so a double tap loads
   * once.
   */
  fun retry() {
    if (_uiState.value != ImageViewerUiState.Loading) load()
  }

  /**
   * Call when the picture could not be downloaded from the link of [ImageViewerUiState.Ready]:
   * shows [ImageError.UNKNOWN], from which [retry] asks for a new link.
   */
  fun onImageLoadFailed() {
    if (_uiState.value is ImageViewerUiState.Ready) {
      _uiState.value = ImageViewerUiState.Error(ImageError.UNKNOWN)
    }
  }

  private fun load() {
    _uiState.value = ImageViewerUiState.Loading
    viewModelScope.launch {
      _uiState.value =
          workspaceRepository
              .getFile(fileId)
              .fold(
                  onSuccess = { file ->
                    if (file == null) {
                      ImageViewerUiState.Error(ImageError.NOT_FOUND)
                    } else {
                      imageRepository
                          .getDownloadUrl(file)
                          .fold(
                              onSuccess = { ImageViewerUiState.Ready(file.name, it) },
                              onFailure = { ImageViewerUiState.Error(it.toImageError()) },
                          )
                    }
                  },
                  onFailure = { ImageViewerUiState.Error(it.toImageError()) },
              )
    }
  }
}
