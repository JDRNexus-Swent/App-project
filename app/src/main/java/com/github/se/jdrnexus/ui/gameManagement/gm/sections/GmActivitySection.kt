// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.se.jdrnexus.ui.gameManagement.gm.sections

import androidx.compose.runtime.Composable
import com.github.se.jdrnexus.ui.game.ActivityFeed
import com.github.se.jdrnexus.ui.game.ActivityItem

/**
 * Shows the campaign's recent actions in the shared [ActivityFeed], inside a card the GM can hide.
 *
 * @param activityFeed Campaign activity ordered from newest to oldest, or null while it loads.
 * @param loadFailed Whether the feed could not be loaded.
 * @param onDismiss Called when the GM hides the activity section.
 */
@Composable
internal fun GmActivitySection(
    activityFeed: List<ActivityItem>?,
    loadFailed: Boolean,
    onDismiss: () -> Unit,
) {
  SectionCard(GmSection.ACTIVITY, onDismiss = onDismiss) {
    ActivityFeed(activityFeed, loadFailed = loadFailed)
  }
}
