// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.groups

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.DialogFrame
import com.github.se.jdrnexus.ui.components.NeedsConnectionHint
import com.github.se.jdrnexus.ui.home.defaultSessionImage

/** Size of the current cover's picture on the group management screen. */
private val ROW_PICTURE_WIDTH = 72.dp
private val ROW_PICTURE_HEIGHT = 48.dp

/** Size of each image's thumbnail in the cover picker. */
private val THUMBNAIL_SIZE = 48.dp

/** Tallest the picker's list grows before it scrolls, so the buttons stay on screen. */
private val LIST_MAX_HEIGHT = 320.dp

private val PICTURE_SHAPE = RoundedCornerShape(8.dp)

/**
 * The Game Master's cover line on the group management screen: the group's current cover, or the
 * default picture Home shows for the group [groupId] when it has none, and a button that opens the
 * cover picker.
 *
 * @param cover The current cover, or null when the group has none.
 * @param enabled Whether the button is enabled: online and no action running.
 * @param onChoose Opens the cover picker.
 */
@Composable
fun GroupCoverRow(
    groupId: String,
    cover: CoverImage?,
    enabled: Boolean,
    onChoose: () -> Unit,
) {
  Row(
      modifier = Modifier.fillMaxWidth().testTag(C.Tag.group_management_cover),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    CoverPicture(
        url = cover?.url,
        width = ROW_PICTURE_WIDTH,
        height = ROW_PICTURE_HEIGHT,
        pictureTag = C.Tag.group_management_cover_picture,
    ) {
      Image(
          painter = painterResource(defaultSessionImage(groupId)),
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
      )
    }
    Text(
        text = cover?.name ?: stringResource(R.string.group_cover_none),
        style = MaterialTheme.typography.bodyMedium,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
    )
    OutlinedButton(
        onClick = onChoose,
        enabled = enabled,
        modifier = Modifier.testTag(C.Tag.group_management_choose_cover),
    ) {
      Text(stringResource(R.string.group_management_choose_cover))
    }
  }
}

/**
 * Lets the Game Master choose the group's cover among [images], the group's images visible to its
 * players: a list of thumbnails with their names, the [current] cover checked, and a button that
 * removes the cover. While [images] are read, a progress indicator shows; when they could not be
 * read, a message and a Retry button ([onRetry]). While [isSaving], nothing can be chosen or
 * closed; [saveFailed] shows the failure, the picker staying open for a new try. Saving needs the
 * server: while not [isOnline], the images and the remove button are disabled and a "Needs a
 * connection" line says why.
 *
 * @param renderAsWindow whether the dialog opens in its own window; tests render it inline.
 */
@Composable
fun GroupCoverDialog(
    images: List<CoverImage>,
    load: CoverImagesLoad,
    current: CoverImage?,
    isSaving: Boolean,
    saveFailed: Boolean,
    isOnline: Boolean,
    renderAsWindow: Boolean,
    onChoose: (String) -> Unit,
    onRemove: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
  val canChoose = isOnline && !isSaving
  DialogFrame(
      title = stringResource(R.string.group_cover_title),
      tag = C.Tag.group_cover_dialog,
      closeTag = C.Tag.group_cover_close,
      renderAsWindow = renderAsWindow,
      onDismiss = onDismiss,
      dismissEnabled = !isSaving,
  ) {
    Text(
        stringResource(R.string.group_cover_explanation),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    when {
      load == CoverImagesLoad.LOADING ->
          CircularProgressIndicator(
              Modifier.align(Alignment.CenterHorizontally).testTag(C.Tag.group_cover_loading)
          )
      load == CoverImagesLoad.FAILED ->
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.group_cover_load_failed),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f).testTag(C.Tag.group_cover_load_failed),
            )
            TextButton(onClick = onRetry, modifier = Modifier.testTag(C.Tag.group_cover_retry)) {
              Text(stringResource(R.string.group_management_retry))
            }
          }
      images.isEmpty() ->
          Text(
              stringResource(R.string.group_cover_empty),
              modifier = Modifier.testTag(C.Tag.group_cover_empty),
          )
      else ->
          LazyColumn(
              modifier = Modifier.heightIn(max = LIST_MAX_HEIGHT),
              verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(images, key = { it.fileId }) { image ->
              CoverImageRow(
                  image = image,
                  isCurrent = image.fileId == current?.fileId,
                  enabled = canChoose,
                  onClick = { onChoose(image.fileId) },
              )
            }
          }
    }
    if (saveFailed) {
      Text(
          stringResource(R.string.group_cover_failed),
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.testTag(C.Tag.group_cover_failed),
      )
    }
    NeedsConnectionHint(isOnline = isOnline, tag = C.Tag.group_cover_needs_connection)
    if (current != null) {
      TextButton(
          onClick = onRemove,
          enabled = canChoose,
          modifier = Modifier.align(Alignment.End).testTag(C.Tag.group_cover_remove),
      ) {
        Text(stringResource(R.string.group_cover_remove))
      }
    }
  }
}

/** One image of the picker: its thumbnail and name, with a check mark when [isCurrent]. */
@Composable
private fun CoverImageRow(
    image: CoverImage,
    isCurrent: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .clip(PICTURE_SHAPE)
              .clickable(enabled = enabled, onClick = onClick)
              .padding(4.dp)
              .testTag(C.Tag.groupCoverImage(image.fileId)),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    CoverPicture(
        url = image.url,
        width = THUMBNAIL_SIZE,
        height = THUMBNAIL_SIZE,
        pictureTag = C.Tag.groupCoverImagePicture(image.fileId),
    ) {
      Icon(
          Icons.Filled.Image,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Text(
        image.name,
        style = MaterialTheme.typography.bodyLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
    )
    if (isCurrent) {
      Icon(
          Icons.Filled.CheckCircle,
          contentDescription = stringResource(R.string.group_cover_current),
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.testTag(C.Tag.groupCoverImageSelected(image.fileId)),
      )
    }
  }
}

/**
 * A rounded picture of [width] × [height]: [placeholder] is always drawn, and the picture at [url],
 * when there is one, covers it once loaded, so the placeholder stays while it loads and when it
 * fails. Decorative: the name is written next to it.
 */
@Composable
private fun CoverPicture(
    url: String?,
    width: Dp,
    height: Dp,
    pictureTag: String,
    placeholder: @Composable () -> Unit,
) {
  Box(
      modifier =
          Modifier.size(width, height)
              .clip(PICTURE_SHAPE)
              .background(MaterialTheme.colorScheme.surfaceContainerLowest)
              .border(1.dp, MaterialTheme.colorScheme.outline, PICTURE_SHAPE),
      contentAlignment = Alignment.Center,
  ) {
    placeholder()
    if (url != null) {
      AsyncImage(
          model = url,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize().testTag(pictureTag),
      )
    }
  }
}
