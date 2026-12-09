// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.se.jdrnexus.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.gameManagement.campaigns.GroupLoadState
import com.github.se.jdrnexus.ui.gameManagement.campaigns.GroupRole
import com.github.se.jdrnexus.ui.gameManagement.campaigns.RoleBadge
import com.github.se.jdrnexus.ui.gameManagement.campaigns.UserGroup
import com.github.se.jdrnexus.ui.gameManagement.campaigns.gameManagementColors

/** Minimum width for an inline Manage button at the default font scale. */
private val MIN_INLINE_MANAGE_WIDTH = 240.dp

/**
 * The content of Home's Recent groups section: one row per group of [groups], in the given order,
 * with its name, the user's role and a "Manage" button that calls [onManage] with the group's id
 * and is disabled when [enabled] is false. While [loadState] is [GroupLoadState.Loading] a
 * placeholder replaces the rows; in every other state except [GroupLoadState.Success] nothing is
 * drawn, because Home itself shows the no-group and load-error cards. The header belongs to Home.
 */
@Composable
internal fun RecentGroupsSection(
    groups: List<UserGroup>,
    loadState: GroupLoadState,
    enabled: Boolean,
    onManage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
  when (loadState) {
    GroupLoadState.Loading ->
        Text(
            text = stringResource(R.string.home_recent_loading),
            modifier = modifier.testTag(C.Tag.recent_groups_loading),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    GroupLoadState.Success ->
        BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
          val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
          val stackManage = maxWidth < MIN_INLINE_MANAGE_WIDTH * fontScale
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            groups.forEach { RecentGroupRow(it, enabled, onManage, stackManage) }
          }
        }
    else -> Unit
  }
}

/** A recent group's name and role, with Manage below them when [stackManage] is true. */
@Composable
private fun RecentGroupRow(
    userGroup: UserGroup,
    enabled: Boolean,
    onManage: (String) -> Unit,
    stackManage: Boolean,
) {
  val id = userGroup.group.id
  val colors = gameManagementColors()
  val details: @Composable (Modifier) -> Unit = { modifier ->
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
          text = userGroup.group.name,
          color = colors.text,
          fontFamily = FontFamily.Serif,
          fontWeight = FontWeight.Bold,
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
      )
      RoleBadge(isGameMaster = userGroup.role == GroupRole.GAME_MASTER, colors = colors)
    }
  }
  val manage: @Composable () -> Unit = {
    FilledTonalButton(
        onClick = { onManage(id) },
        enabled = enabled,
        colors =
            ButtonDefaults.filledTonalButtonColors(
                containerColor = colors.raised,
                contentColor = colors.accent,
            ),
        modifier = Modifier.testTag(C.Tag.recentGroupManage(id)),
    ) {
      Text(stringResource(R.string.home_recent_manage))
    }
  }
  Box(modifier = Modifier.fillMaxWidth().testTag(C.Tag.recentGroupRow(id)).homeCard(colors)) {
    val contentModifier =
        Modifier.heightIn(min = 72.dp)
            .padding(start = 16.dp, top = 12.dp, end = 12.dp, bottom = 12.dp)
    if (stackManage) {
      Column(
          modifier = contentModifier.fillMaxWidth(),
          horizontalAlignment = Alignment.End,
      ) {
        details(Modifier.fillMaxWidth())
        manage()
      }
    } else {
      Row(
          modifier = contentModifier,
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        details(Modifier.weight(1f))
        manage()
      }
    }
  }
}
