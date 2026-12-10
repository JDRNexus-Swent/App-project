// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.se.jdrnexus.ui.home

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.gameManagement.campaigns.gameManagementColors

/**
 * Content of Home's Near you section (the layout draws the header): the adventures of [state], or
 * the text that explains why there are none.
 *
 * Every time the screen resumes, including when Home is first shown, it reports through
 * [onLocationPermissionChecked] whether the location permission is granted, fine or coarse. Home
 * never asks for the permission: the "See more" chip under the section, shown in every state, calls
 * [onOpenMap] to open the Map, which does. [onRetry] is offered after an error.
 */
@Composable
fun NearYouSection(
    state: NearYouState,
    onLocationPermissionChecked: (Boolean) -> Unit,
    onOpenMap: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    onLocationPermissionChecked(context.hasLocationPermission())
  }
  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    when (state) {
      NearYouState.Loading ->
          CircularProgressIndicator(modifier = Modifier.testTag(C.Tag.near_you_loading))
      is NearYouState.Loaded ->
          if (state.adventures.isEmpty()) {
            NearYouMessage(Icons.Filled.Explore, R.string.near_you_empty, C.Tag.near_you_empty)
          } else {
            state.adventures.forEach { AdventureRow(it) }
          }
      NearYouState.LocationOff ->
          NearYouMessage(
              Icons.Filled.LocationOff,
              R.string.near_you_location_off,
              C.Tag.near_you_location_off,
          )
      NearYouState.Offline ->
          NearYouMessage(Icons.Filled.WifiOff, R.string.near_you_offline, C.Tag.near_you_offline)
      is NearYouState.Error ->
          NearYouMessage(
              Icons.Filled.Explore,
              when (state.error) {
                NearYouError.LOCATION_FAILED -> R.string.near_you_error_location
                NearYouError.LOAD_FAILED -> R.string.near_you_error_load
              },
              C.Tag.near_you_error,
          ) {
            NearYouAction(R.string.near_you_retry, C.Tag.near_you_retry, onRetry)
          }
    }
    AssistChip(
        onClick = onOpenMap,
        label = { Text(stringResource(R.string.near_you_see_more)) },
        leadingIcon = {
          Icon(
              Icons.Filled.Map,
              contentDescription = null,
              modifier = Modifier.size(AssistChipDefaults.IconSize),
              tint = gameManagementColors().accent,
          )
        },
        modifier = Modifier.testTag(C.Tag.near_you_open_map),
    )
  }
}

/** True when the user granted the fine or the coarse location, the rule the Map screen follows. */
private fun Context.hasLocationPermission(): Boolean =
    listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }

/** A card with an [icon] and the text [textRes] (tagged [tag]), then [action] if any. */
@Composable
private fun NearYouMessage(
    icon: ImageVector,
    textRes: Int,
    tag: String,
    action: (@Composable ColumnScope.() -> Unit)? = null,
) {
  Box(modifier = Modifier.fillMaxWidth().homeCard(gameManagementColors())) {
    Column(modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 8.dp)) {
      Row(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(end = 8.dp),
      ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = stringResource(textRes),
            modifier = Modifier.testTag(tag),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
      }
      action?.invoke(this)
    }
  }
}

/** A text button at the end of a [NearYouMessage]. */
@Composable
private fun ColumnScope.NearYouAction(labelRes: Int, tag: String, onClick: () -> Unit) {
  TextButton(
      onClick = onClick,
      modifier = Modifier.align(Alignment.End).testTag(tag),
  ) {
    Text(stringResource(labelRes))
  }
}

/** A card row with the adventure's title and Game Master, and its distance from the user. */
@Composable
private fun AdventureRow(adventure: NearYouAdventure) {
  val colors = gameManagementColors()
  Box(
      // Merged so a screen reader reads the row as one item and tests find its texts on the tag.
      modifier =
          Modifier.fillMaxWidth()
              .semantics(mergeDescendants = true) {}
              .testTag(C.Tag.nearYouAdventure(adventure.id))
              .homeCard(colors)
  ) {
    Row(
        modifier = Modifier.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
            text = adventure.title,
            style = MaterialTheme.typography.titleMedium,
            fontFamily = FontFamily.Serif,
            color = colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = stringResource(R.string.map_game_master, adventure.gameMasterName),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
          text = stringResource(R.string.map_distance_from_you, adventure.distanceKm),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}
