// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.resources.C

/**
 * Card that replaces Home's Upcoming sessions and Recent groups for a user who is in no group. Its
 * button calls [onGoToCampaigns] and is disabled when [enabled] is false.
 */
@Composable
internal fun NoGroupCard(
    enabled: Boolean,
    onGoToCampaigns: () -> Unit,
    modifier: Modifier = Modifier,
) {
  HomeMessageCard(
      title = stringResource(R.string.home_no_group_title),
      message = stringResource(R.string.home_no_group_message),
      actionLabel = stringResource(R.string.home_no_group_action),
      enabled = enabled,
      onAction = onGoToCampaigns,
      actionTag = C.Tag.home_no_group_button,
      modifier = modifier.testTag(C.Tag.home_no_group),
  )
}

/**
 * Card that replaces Home's Upcoming sessions and Recent groups when the user's groups could not be
 * loaded. Its button calls [onRetry].
 */
@Composable
internal fun GroupsErrorCard(onRetry: () -> Unit, modifier: Modifier = Modifier) {
  HomeMessageCard(
      title = stringResource(R.string.home_groups_error_title),
      message = stringResource(R.string.home_groups_error_message),
      actionLabel = stringResource(R.string.home_groups_error_retry),
      enabled = true,
      onAction = onRetry,
      actionTag = C.Tag.home_groups_retry,
      modifier = modifier.testTag(C.Tag.home_groups_error),
  )
}

/** A card with a [title], a [message] and one button labelled [actionLabel]. */
@Composable
private fun HomeMessageCard(
    title: String,
    message: String,
    actionLabel: String,
    enabled: Boolean,
    onAction: () -> Unit,
    actionTag: String,
    modifier: Modifier = Modifier,
) {
  Card(
      modifier = modifier.fillMaxWidth(),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
          text = message,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Button(onClick = onAction, enabled = enabled, modifier = Modifier.testTag(actionTag)) {
        Text(actionLabel)
      }
    }
  }
}
