// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.soundboard

import com.github.se.jdrnexus.model.soundboard.Soundboard
import com.github.se.jdrnexus.model.soundboard.SoundboardError
import kotlinx.coroutines.flow.StateFlow

/**
 * State rendered by the list of the signed-in user's soundboards.
 *
 * @property soundboards The user's saved boards in the order they were created. Empty while
 *   loading, after a load failure, or when the user has none.
 * @property loadState Whether the list is loading, empty, ready, or failed to load.
 * @property pendingDeletion The board the Game Master asked to delete, shown in the confirmation
 *   dialog, or null when the dialog is closed.
 * @property isDeleting Whether [pendingDeletion] is being deleted. The list's actions are disabled
 *   meanwhile.
 * @property deleteError Why the last deletion failed, shown in the open dialog, or null.
 */
data class SoundboardListUiState(
    val soundboards: List<Soundboard> = emptyList(),
    val loadState: SoundboardLoadState = SoundboardLoadState.Loading,
    val pendingDeletion: Soundboard? = null,
    val isDeleting: Boolean = false,
    val deleteError: SoundboardError? = null,
)

/**
 * Lists the signed-in user's soundboards and deletes them after a confirmation. The list follows
 * the saved boards, so it updates by itself after a save or a deletion. Signing out or switching
 * accounts reloads the list and closes the dialog.
 */
interface SoundboardListViewModelInterface {
  /** State for the screen to render. */
  val uiState: StateFlow<SoundboardListUiState>

  /**
   * Loads the list again after a failure. Does nothing while the list loads or is shown, or while a
   * deletion runs.
   */
  fun retry()

  /**
   * Opens the confirmation dialog for the listed board with [soundboardId]. Ignored while a
   * deletion runs, or if no listed board has that id.
   */
  fun requestDelete(soundboardId: String)

  /** Closes the confirmation dialog and clears its error. Ignored while the deletion runs. */
  fun dismissDelete()

  /**
   * Deletes [SoundboardListUiState.pendingDeletion] and the copies of its tracks and effects. On
   * success the dialog closes and the board leaves the list. On failure the dialog stays open with
   * [SoundboardListUiState.deleteError] set, so the Game Master can try again or cancel, unless the
   * board has already left the list: the dialog then closes without an error. Ignored when no
   * deletion is pending or one is already running.
   */
  fun confirmDelete()
}
