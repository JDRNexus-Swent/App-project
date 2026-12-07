// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.github.se.jdrnexus.ui.gameManagement.campaigns.GroupLoadState
import com.github.se.jdrnexus.ui.gameManagement.campaigns.UserGroup

/** The content of Home's Recent groups section. */
@Composable
internal fun RecentGroupsSection(
    groups: List<UserGroup>,
    loadState: GroupLoadState,
    enabled: Boolean,
    onManage: (String) -> Unit,
    modifier: Modifier = Modifier,
) = Unit
