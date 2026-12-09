// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.se.jdrnexus.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.gameManagement.campaigns.GroupLoadState
import com.github.se.jdrnexus.ui.gameManagement.campaigns.GroupRole
import com.github.se.jdrnexus.ui.gameManagement.campaigns.UserGroup
import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import com.github.se.jdrnexus.utils.bounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecentGroupsSectionTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val groups =
      listOf(
          UserGroup(CampaignGroup(id = "a", name = "Sunken Crown"), GroupRole.GAME_MASTER),
          UserGroup(CampaignGroup(id = "b", name = "Last Lantern"), GroupRole.PLAYER),
      )

  private fun show(
      loadState: GroupLoadState = GroupLoadState.Success,
      enabled: Boolean = true,
      onManage: (String) -> Unit = {},
  ) {
    composeTestRule.setContent {
      SampleAppTheme {
        RecentGroupsSection(
            groups = groups,
            loadState = loadState,
            enabled = enabled,
            onManage = onManage,
        )
      }
    }
  }

  private fun row(id: String) = composeTestRule.onNodeWithTag(C.Tag.recentGroupRow(id))

  private fun manage(id: String) = composeTestRule.onNodeWithTag(C.Tag.recentGroupManage(id))

  private fun assertRowShows(id: String, vararg texts: String) = texts.forEach {
    row(id).assert(hasAnyDescendant(hasText(it)))
  }

  private fun assertAbsent(tag: String) = composeTestRule.onNodeWithTag(tag).assertDoesNotExist()

  @Test
  fun rowsShowNameAndRoleInTheGivenOrder() {
    show()

    assertRowShows("a", "Sunken Crown", "GameMaster")
    assertRowShows("b", "Last Lantern", "Player")
    assertTrue(
        composeTestRule.bounds(C.Tag.recentGroupRow("a")).top <
            composeTestRule.bounds(C.Tag.recentGroupRow("b")).top
    )
  }

  @Test
  fun narrowCardsPutManageBelowTheRoleBadge() {
    composeTestRule.setContent {
      SampleAppTheme {
        Box(Modifier.width(180.dp)) {
          RecentGroupsSection(groups.take(1), GroupLoadState.Success, enabled = true, onManage = {})
        }
      }
    }

    val role = composeTestRule.onNodeWithText("GameMaster").getUnclippedBoundsInRoot()
    val manage = composeTestRule.bounds(C.Tag.recentGroupManage("a"))
    assertTrue(role.bottom <= manage.top)
  }

  @Test
  fun largerTextPutsManageBelowTheBadgeEvenOnAWiderCard() {
    composeTestRule.setContent {
      val density = LocalDensity.current.density
      CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
        SampleAppTheme {
          Box(Modifier.width(300.dp)) {
            RecentGroupsSection(
                groups.take(1),
                GroupLoadState.Success,
                enabled = true,
                onManage = {},
            )
          }
        }
      }
    }

    val role = composeTestRule.onNodeWithText("GameMaster").getUnclippedBoundsInRoot()
    val manage = composeTestRule.bounds(C.Tag.recentGroupManage("a"))
    assertTrue(role.bottom <= manage.top)
  }

  @Test
  fun manageReportsTheGroupOfItsRow() {
    val opened = mutableListOf<String>()
    show(onManage = { opened += it })

    manage("b").performClick()

    assertEquals(listOf("b"), opened)
  }

  @Test
  fun manageIsDisabledWhenNotEnabled() {
    val opened = mutableListOf<String>()
    show(enabled = false, onManage = { opened += it })

    manage("a").assertIsNotEnabled()
    manage("a").performClick()

    assertTrue(opened.isEmpty())
  }

  @Test
  fun loadingShowsThePlaceholderAndNoRows() {
    show(loadState = GroupLoadState.Loading)

    composeTestRule.onNodeWithTag(C.Tag.recent_groups_loading).assertExists()
    assertAbsent(C.Tag.recentGroupRow("a"))
  }

  @Test
  fun everyOtherStateRendersNothing() {
    var loadState by mutableStateOf<GroupLoadState>(GroupLoadState.Success)
    composeTestRule.setContent {
      SampleAppTheme { RecentGroupsSection(groups, loadState, enabled = true, onManage = {}) }
    }
    // The same groups show their rows in Success, so a missing row comes from the state.
    row("a").assertExists()

    listOf(GroupLoadState.Empty, GroupLoadState.SignedOut, GroupLoadState.Error("offline"))
        .forEach { state ->
          loadState = state
          composeTestRule.waitForIdle()
          assertAbsent(C.Tag.recentGroupRow("a"))
          assertAbsent(C.Tag.recent_groups_loading)
        }
  }
}
