// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

/** Backend state of the current fetch. Exactly one of these at a time. */
sealed interface LoadState {
  data object Loading : LoadState

  data object SignedOut : LoadState

  data object Success : LoadState

  data class Error(val message: String) : LoadState
}
