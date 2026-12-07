// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.image

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.jdrnexus.model.image.ImageError
import com.github.se.jdrnexus.model.image.ImageRepository
import com.github.se.jdrnexus.model.image.toImageError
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
 * Loads the image file [fileId] for [ImageViewerScreen] through [ImageRepository.getImage]: its
 * name and a download link to its picture. A failure keeps the [ImageError] of the repository (for
 * example [ImageError.NOT_FOUND] for a deleted file). Created per navigation entry, so the loaded
 * state survives rotation.
 */
class ImageViewerViewModel(
    private val fileId: String,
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
   * shows [ImageError.NETWORK] if [isNetwork], else [ImageError.UNKNOWN]; [retry] then asks for a
   * new link.
   */
  fun onImageLoadFailed(isNetwork: Boolean) {
    if (_uiState.value is ImageViewerUiState.Ready) {
      _uiState.value =
          ImageViewerUiState.Error(if (isNetwork) ImageError.NETWORK else ImageError.UNKNOWN)
    }
  }

  private fun load() {
    _uiState.value = ImageViewerUiState.Loading
    viewModelScope.launch {
      _uiState.value =
          imageRepository
              .getImage(fileId)
              .fold(
                  onSuccess = { ImageViewerUiState.Ready(it.name, it.url) },
                  onFailure = { ImageViewerUiState.Error(it.toImageError()) },
              )
    }
  }
}
