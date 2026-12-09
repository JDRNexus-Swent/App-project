// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.campaigns

import com.github.se.jdrnexus.model.group.CampaignGroup
import org.junit.Assert.assertEquals
import org.junit.Test

class GameManagementUiStateTest {
  /**
   * One case of [GameManagementUiState.recentGroups]: the user's groups, the opened ids, the
   * result.
   */
  private class Case(
      val name: String,
      val groupIds: List<String>,
      val recentGroupIds: List<String>?,
      val expected: List<String>,
  )

  private val cases =
      listOf(
          Case(
              "opened groups newest first",
              listOf("a", "b", "c"),
              listOf("c", "b", "a"),
              listOf("c", "b", "a"),
          ),
          Case(
              "filled with other groups in list order",
              listOf("a", "b", "c", "d"),
              listOf("c"),
              listOf("c", "a", "b"),
          ),
          Case(
              "only the three newest opened",
              listOf("a", "b", "c", "d"),
              listOf("d", "c", "b", "a"),
              listOf("d", "c", "b"),
          ),
          Case(
              "skips opened groups the user left",
              listOf("a", "b", "c"),
              listOf("gone", "c"),
              listOf("c", "a", "b"),
          ),
          Case("empty until the opened ids are known", listOf("a", "b", "c"), null, emptyList()),
      )

  @Test
  fun recentGroupsFollowTheOpenedIdsInEveryCase() {
    cases.forEach { case ->
      val state =
          GameManagementUiState(
              loadState = GroupLoadState.Success,
              groups =
                  case.groupIds.map { UserGroup(CampaignGroup(id = it), GroupRole.GAME_MASTER) },
              recentGroupIds = case.recentGroupIds,
          )

      assertEquals(case.name, case.expected, state.recentGroups.map { it.group.id })
    }
  }
}
