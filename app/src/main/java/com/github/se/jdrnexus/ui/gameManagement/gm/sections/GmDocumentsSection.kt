// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.se.jdrnexus.ui.gameManagement.gm.sections

import androidx.compose.runtime.Composable
import com.github.se.jdrnexus.ui.gameManagement.gm.GroupDocument

/** Stub until the section is implemented. */
@Composable
internal fun GmDocumentsSection(
    documents: List<GroupDocument>,
    loadFailed: Boolean,
    onDismiss: () -> Unit,
    onOpen: (String) -> Unit,
    onRetry: () -> Unit,
) {
  SectionCard(GmSection.DOCUMENTS, onDismiss = onDismiss) {}
}
