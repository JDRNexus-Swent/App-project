// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import com.github.se.jdrnexus.model.connectivity.OfflineException
import com.github.se.jdrnexus.model.workspace.WorkspaceError
import com.github.se.jdrnexus.model.workspace.WorkspaceException

/** Backend state of the current fetch. Exactly one of these at a time. */
sealed interface LoadState {
  data object Loading : LoadState

  data object SignedOut : LoadState

  data object Success : LoadState

  data class Error(val error: WorkspaceError) : LoadState
}

internal fun Throwable.toWorkspaceError(fallback: WorkspaceError): WorkspaceError =
    when (this) {
      is WorkspaceException -> error
      is OfflineException -> WorkspaceError.OFFLINE
      else -> fallback
    }
