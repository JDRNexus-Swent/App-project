// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.se.jdrnexus.ui.gameManagement.gm.sections

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.personalSpace.DocumentType
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.gameManagement.gm.GroupDocument

/**
 * Lists the group's lore and character sheets, each with its type and a "Hidden" mark when players
 * cannot see it. Tapping a row opens the sheet.
 *
 * @param documents Sheets to display in their supplied order.
 * @param loadFailed Whether the sheets could not be loaded; shows an error with a retry button.
 * @param onDismiss Called when the GM hides the section.
 * @param onOpen Receives the ID of the sheet the GM taps.
 * @param onRetry Loads the sheets again after a failure.
 */
@Composable
internal fun GmDocumentsSection(
    documents: List<GroupDocument>,
    loadFailed: Boolean,
    onDismiss: () -> Unit,
    onOpen: (String) -> Unit,
    onRetry: () -> Unit,
) {
  SectionCard(GmSection.DOCUMENTS, onDismiss = onDismiss) {
    if (loadFailed) GroupDocumentsLoadError(onRetry)
    if (documents.isEmpty()) {
      if (!loadFailed) {
        Text(
            stringResource(R.string.game_gm_empty_documents),
            modifier = Modifier.testTag(C.Tag.game_gm_empty_documents),
            color = MaterialTheme.colorScheme.tertiary,
        )
      }
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        documents.forEach { document -> DocumentRow(document) { onOpen(document.id) } }
      }
    }
  }
}

/**
 * Says the group's sheets could not be loaded, with a Retry button calling [onRetry]. Shown in
 * [GmDocumentsSection] and in the open sheet reader.
 */
@Composable
internal fun GroupDocumentsLoadError(onRetry: () -> Unit) {
  Column(modifier = Modifier.testTag(C.Tag.game_gm_documents_error)) {
    Text(
        stringResource(R.string.game_gm_documents_error),
        color = MaterialTheme.colorScheme.error,
    )
    TextButton(onClick = onRetry, modifier = Modifier.testTag(C.Tag.game_gm_documents_retry)) {
      Text(stringResource(R.string.game_gm_retry))
    }
  }
}

/** Displays one sheet's name, type and hidden mark; [onClick] opens it. */
@Composable
private fun DocumentRow(document: GroupDocument, onClick: () -> Unit) {
  val colors = MaterialTheme.colorScheme
  val isLore = document.type == DocumentType.TEXT
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .testTag(C.Tag.gameGmDocument(document.id))
              .clickable(onClick = onClick)
              .padding(vertical = 8.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
        if (isLore) Icons.Filled.Description else Icons.Filled.Person,
        contentDescription = null,
        tint = colors.onSecondary,
    )
    Column(modifier = Modifier.weight(1f)) {
      Text(
          document.name,
          color = colors.onSecondary,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
      )
      Text(
          stringResource(
              if (isLore) R.string.game_gm_document_lore else R.string.game_gm_document_character
          ),
          color = colors.tertiary,
          style = MaterialTheme.typography.bodySmall,
      )
    }
    if (document.isHidden) {
      Row(
          modifier = Modifier.testTag(C.Tag.gameGmDocumentHidden(document.id)),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
            Icons.Filled.VisibilityOff,
            contentDescription = null,
            tint = colors.tertiary,
            modifier = Modifier.size(16.dp),
        )
        Text(
            stringResource(R.string.game_gm_document_hidden),
            color = colors.tertiary,
            style = MaterialTheme.typography.labelMedium,
        )
      }
    }
  }
}
