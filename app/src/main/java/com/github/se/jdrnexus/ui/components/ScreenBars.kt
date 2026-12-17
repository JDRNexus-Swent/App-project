// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.github.se.jdrnexus.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.resources.C

private data class ScreenTab(
    val key: String,
    @StringRes val label: Int,
    val icon: ImageVector,
)

private val screenTabs =
    listOf(
        ScreenTab("Home", R.string.tab_home, Icons.Filled.Home),
        ScreenTab("Campaigns", R.string.tab_campaigns, Icons.AutoMirrored.Outlined.MenuBook),
        ScreenTab("Files", R.string.tab_files, Icons.Outlined.Folder),
        ScreenTab("Map", R.string.tab_map, Icons.Outlined.Map),
    )

/**
 * The app's top bar, with the [OfflineBanner] under it while the device is offline. [modifier]
 * applies to the bar itself, not to the banner.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun AppTopBar(
    title: String,
    modifier: Modifier = Modifier,
    titleModifier: Modifier = Modifier,
    titleContent: (@Composable () -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    backTestTag: String = C.Tag.shared_back_button,
    leadingContent: @Composable () -> Unit = {},
    trailingContent: @Composable () -> Unit = {},
) {
  val colors = MaterialTheme.colorScheme
  Column {
    CenterAlignedTopAppBar(
        modifier = modifier.testTag(C.Tag.shared_top_bar),
        title = {
          if (titleContent == null) {
            // Titles come from user names (groups, folders): one line, so a long one never
            // pushes the bar's buttons away.
            Text(
                title,
                modifier = titleModifier,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
          } else {
            titleContent()
          }
        },
        navigationIcon = {
          if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag(backTestTag),
            ) {
              Icon(
                  Icons.AutoMirrored.Filled.ArrowBack,
                  contentDescription = stringResource(R.string.common_back),
              )
            }
          } else {
            leadingContent()
          }
        },
        actions = { trailingContent() },
        colors =
            TopAppBarDefaults.topAppBarColors(
                containerColor = colors.surface,
                titleContentColor = colors.onSurface,
                navigationIconContentColor = colors.primary,
                actionIconContentColor = colors.primary,
            ),
    )
    OfflineBanner()
  }
}

@Composable
fun ScreenBottomBar(
    selectedTab: String,
    onTabSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
  val colors = MaterialTheme.colorScheme
  NavigationBar(
      modifier = modifier.testTag(C.Tag.shared_bottom_bar),
      containerColor = colors.surface,
  ) {
    screenTabs.forEach { tab ->
      NavigationBarItem(
          selected = selectedTab == tab.key,
          onClick = { onTabSelected(tab.key) },
          enabled = enabled,
          icon = { Icon(tab.icon, contentDescription = null) },
          label = { Text(stringResource(tab.label)) },
          modifier =
              Modifier.testTag(C.Tag.bottomTab(tab.key.lowercase())).semantics {
                selected = selectedTab == tab.key
              },
          colors =
              NavigationBarItemDefaults.colors(
                  selectedIconColor = colors.primary,
                  selectedTextColor = colors.primary,
                  indicatorColor = colors.surfaceContainerLowest,
                  unselectedIconColor = colors.onSurfaceVariant,
                  unselectedTextColor = colors.onSurfaceVariant,
              ),
      )
    }
  }
}
