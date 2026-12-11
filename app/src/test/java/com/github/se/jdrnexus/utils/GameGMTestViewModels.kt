// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.ui.game.gm.GameViewModelGMViewModel

/**
 * A Game Master view model for the screen tests: the group "group-1", led by "gm", with no session,
 * no sheets and no documents, on a connection that is online when [isOnline] is true.
 */
internal fun emptyGroupGmViewModel(isOnline: Boolean = true) =
    GameViewModelGMViewModel(
        FakeGameSessionRepository(),
        GroupFilesWorkspaceRepository(),
        NavigationGroupRepository(CampaignGroup(id = "group-1", gameMasterId = "gm")),
        "group-1",
        FakeConnectivityRepository(isOnline = isOnline),
    )
