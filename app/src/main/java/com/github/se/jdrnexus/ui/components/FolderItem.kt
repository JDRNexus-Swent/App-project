// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.isContainer

/**
 * Card of one item in a file list: its type label, name and an optional one-line description.
 *
 * @param description The line under the name, hidden when blank. By default a folder's content, and
 *   nothing for a file: a file's content is its saved JSON (character, lore) or a storage path
 *   (image), never text to show.
 * @param actions Buttons shown under the name, such as [ItemActions], as on the folder cards, or
 *   null for none. The card grows to fit them.
 * @param iconSize Size of the icon and its square: [ItemIconSize.LIST] in plain lists such as the
 *   search results, [ItemIconSize.WORKSPACE] next to folder cards, so both icons match.
 * @param minHeight Smallest height of the card, for example a folder card's height measured with
 *   [FolderCardHeight], so that files and folders are the same size in one list.
 */
@Composable
fun FolderItem(
    folder: JDRFile,
    onFolderClicked: () -> Unit,
    modifier: Modifier = Modifier,
    description: String = if (folder.isContainer()) folder.content else "",
    cardColor: Color = MaterialTheme.colorScheme.surface,
    iconBackground: Color = MaterialTheme.colorScheme.surfaceVariant,
    primaryText: Color = MaterialTheme.colorScheme.onSurface,
    secondaryText: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    actions: (@Composable () -> Unit)? = null,
    iconSize: ItemIconSize = ItemIconSize.LIST,
    minHeight: Dp = 96.dp,
) {
  Card(
      onClick = onFolderClicked,
      modifier = modifier.fillMaxWidth().heightIn(min = minHeight),
      shape = RoundedCornerShape(12.dp),
      colors = CardDefaults.cardColors(containerColor = cardColor),
      border = BorderStroke(1.dp, borderColor),
  ) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = minHeight)
                .padding(horizontal = 15.dp, vertical = if (actions != null) 12.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
          modifier =
              Modifier.size(iconSize.box)
                  .clip(RoundedCornerShape(iconSize.corner))
                  .background(iconBackground),
          contentAlignment = Alignment.Center,
      ) {
        Icon(
            imageVector =
                when (folder.type) {
                  DocumentType.FOLDER,
                  DocumentType.GROUP_ROOT -> Icons.Filled.Folder
                  DocumentType.CHARACTER -> Icons.Filled.Person
                  DocumentType.TEXT -> Icons.AutoMirrored.Filled.MenuBook
                  DocumentType.IMAGE -> Icons.Filled.Image
                },
            contentDescription =
                when (folder.type) {
                  DocumentType.FOLDER,
                  DocumentType.GROUP_ROOT -> "Folder"
                  DocumentType.CHARACTER -> "Character"
                  DocumentType.TEXT -> "Text document"
                  DocumentType.IMAGE -> stringResource(R.string.image_default_name)
                },
            tint = accentColor,
            modifier = Modifier.size(iconSize.icon),
        )
      }
      Column(modifier = Modifier.weight(1f).padding(start = 14.dp, end = 10.dp)) {
        Text(
            text =
                when (folder.type) {
                  DocumentType.FOLDER,
                  DocumentType.GROUP_ROOT -> "FOLDER"
                  DocumentType.CHARACTER -> "CHARACTER SHEET"
                  DocumentType.TEXT -> "TEXT DOCUMENT"
                  DocumentType.IMAGE -> stringResource(R.string.image_type)
                },
            color = secondaryText,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.2.sp,
        )
        Text(
            text = folder.name,
            color = primaryText,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
        if (description.isNotBlank()) {
          Text(
              text = description,
              color = secondaryText,
              fontSize = 12.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(top = 3.dp),
          )
        }
        actions?.let { Box(modifier = Modifier.padding(top = 4.dp)) { it() } }
      }

      if (folder.isContainer()) {
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = secondaryText,
            modifier = Modifier.size(16.dp),
        )
      }
    }
  }
}

/**
 * Size of an item's icon: the [box] square holding it, with rounded [corner]s, and the [icon]
 * itself.
 */
enum class ItemIconSize(val box: Dp, val corner: Dp, val icon: Dp) {
  /** Plain file lists, such as the search results. */
  LIST(48.dp, 10.dp, 24.dp),

  /** Workspace cards: folder cards, and file cards shown next to them. */
  WORKSPACE(62.dp, 13.dp, 30.dp),
}
