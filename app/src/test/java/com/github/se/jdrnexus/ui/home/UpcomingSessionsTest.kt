// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.home

import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.group.CampaignGroup
import com.github.se.jdrnexus.model.plannedSession.PlannedSession
import com.github.se.jdrnexus.ui.gameManagement.campaigns.GameManagementUiState
import com.github.se.jdrnexus.ui.gameManagement.campaigns.GroupLoadState
import com.github.se.jdrnexus.ui.gameManagement.campaigns.GroupRole
import com.github.se.jdrnexus.ui.gameManagement.campaigns.UserGroup
import com.github.se.jdrnexus.ui.gameManagement.campaigns.formatSessionStart
import com.github.se.jdrnexus.utils.plannedSession
import java.time.LocalDateTime
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpcomingSessionsTest {
  private val defaultLocale = Locale.getDefault()

  @After
  fun restoreLocale() {
    Locale.setDefault(defaultLocale)
  }

  private fun group(id: String, name: String = "Group $id", role: GroupRole = GroupRole.PLAYER) =
      UserGroup(CampaignGroup(id = id, name = name), role)

  private fun state(
      groups: List<UserGroup>,
      sessions: List<PlannedSession>,
      loadState: GroupLoadState = GroupLoadState.Success,
      loaded: Boolean = true,
  ) =
      GameManagementUiState(
          groups = groups,
          loadState = loadState,
          nextSessions = sessions.associateBy { it.groupId },
          nextSessionsLoaded = loaded,
      )

  private fun at(day: Int) = LocalDateTime.of(2026, 12, day, 20, 0)

  private fun sessionsOf(state: GameManagementUiState) =
      (state.toUpcomingSessionsState() as UpcomingSessionsState.Sessions).items

  @Test
  fun eachCardGetsItsGroupsCoverOrNone() {
    val result =
        sessionsOf(
            state(
                    listOf(group("a"), group("b")),
                    listOf(plannedSession("a", at(10)), plannedSession("b", at(11))),
                )
                .copy(coverUrls = mapOf("a" to "https://storage.test/a"))
        )

    assertEquals(listOf("https://storage.test/a", null), result.map { it.coverUrl })
    // The default picture is kept under the cover.
    assertEquals(defaultSessionImage("a"), result.first().imageRes)
  }

  @Test
  fun sessionsAreSortedSoonestFirst() {
    val result =
        sessionsOf(
            state(
                listOf(group("a"), group("b"), group("c")),
                listOf(
                    plannedSession("a", at(20)),
                    plannedSession("b", at(10)),
                    plannedSession("c", at(15)),
                ),
            )
        )

    assertEquals(listOf("b", "c", "a"), result.map { it.groupId })
  }

  @Test
  fun onlyTheThreeSoonestSessionsAreKept() {
    // The soonest session belongs to the last group, so keeping three before sorting would drop it.
    val result =
        sessionsOf(
            state(
                listOf("a", "b", "c", "d").map { group(it) },
                listOf(
                    plannedSession("a", at(12)),
                    plannedSession("b", at(11)),
                    plannedSession("c", at(13)),
                    plannedSession("d", at(10)),
                ),
            )
        )

    assertEquals(listOf("d", "b", "a"), result.map { it.groupId })
  }

  @Test
  fun itemsTakeNameRoleAndImageFromTheGroupNotTheSessionCopy() {
    val stored = plannedSession("a", at(10), "Le Dé d'Or").copy(groupName = "")
    val result =
        sessionsOf(state(listOf(group("a", "Strahd", GroupRole.GAME_MASTER)), listOf(stored)))

    assertEquals(
        listOf(
            UpcomingSession(
                groupId = "a",
                groupName = "Strahd",
                isGameMaster = true,
                dateTime = at(10),
                placeName = "Le Dé d'Or",
                imageRes = defaultSessionImage("a"),
            )
        ),
        result,
    )
  }

  @Test
  fun eachItemKeepsItsOwnRole() {
    val result =
        sessionsOf(
            state(
                listOf(
                    group("a", role = GroupRole.GAME_MASTER),
                    group("b", role = GroupRole.PLAYER),
                ),
                listOf(plannedSession("a", at(10)), plannedSession("b", at(11))),
            )
        )

    assertEquals(listOf(true, false), result.map { it.isGameMaster })
  }

  @Test
  fun sessionOfAGroupNoLongerListedIsDropped() {
    val result =
        sessionsOf(
            state(
                listOf(group("a")),
                listOf(plannedSession("a", at(10)), plannedSession("gone", at(5))),
            )
        )

    assertEquals(listOf("a"), result.map { it.groupId })
  }

  @Test
  fun loadedGroupsWithoutSessionsGiveEmpty() {
    assertEquals(
        UpcomingSessionsState.Empty,
        state(listOf(group("a")), emptyList()).toUpcomingSessionsState(),
    )
  }

  @Test
  fun noGroupGivesEmpty() {
    assertEquals(
        UpcomingSessionsState.Empty,
        state(emptyList(), emptyList(), GroupLoadState.Empty).toUpcomingSessionsState(),
    )
  }

  @Test
  fun groupsStillLoadingGiveLoading() {
    assertEquals(
        UpcomingSessionsState.Loading,
        state(emptyList(), emptyList(), GroupLoadState.Loading).toUpcomingSessionsState(),
    )
  }

  @Test
  fun signedOutGivesLoading() {
    assertEquals(
        UpcomingSessionsState.Loading,
        state(emptyList(), emptyList(), GroupLoadState.SignedOut).toUpcomingSessionsState(),
    )
  }

  @Test
  fun groupsLoadedButSessionsNotYetLoadedGiveLoading() {
    val groups = listOf(group("a"))
    // The same groups with the sessions loaded give the empty card, so only the flag differs.
    assertEquals(
        UpcomingSessionsState.Empty,
        state(groups, emptyList(), loaded = true).toUpcomingSessionsState(),
    )
    assertEquals(
        UpcomingSessionsState.Loading,
        state(groups, emptyList(), loaded = false).toUpcomingSessionsState(),
    )
  }

  @Test
  fun defaultImageIsPinnedForIdsZeroToFive() {
    // "0".hashCode() is 48 and 48 mod 6 is 0, so the ids "0" to "5" take the images in order.
    assertEquals(
        listOf(
            R.drawable.session_cover_1,
            R.drawable.session_cover_2,
            R.drawable.session_cover_3,
            R.drawable.session_cover_4,
            R.drawable.session_cover_5,
            R.drawable.session_cover_6,
        ),
        listOf("0", "1", "2", "3", "4", "5").map(::defaultSessionImage),
    )
  }

  @Test
  fun defaultImageSurvivesHashCodeIntMinValue() {
    // abs(Int.MIN_VALUE) is still negative, so abs() % 6 would be a negative index.
    assertEquals(Int.MIN_VALUE, "polygenelubricants".hashCode())

    assertEquals(R.drawable.session_cover_5, defaultSessionImage("polygenelubricants"))
  }

  @Test
  fun defaultImageForNegativeHashUsesFloorMod() {
    // Plain % would give the index -4 for this negative hash; floorMod gives 2.
    assertEquals(-1580979136, "zzzzzzzzzz".hashCode())

    assertEquals(R.drawable.session_cover_3, defaultSessionImage("zzzzzzzzzz"))
  }

  @Test
  fun sessionStartIsWrittenInThePhonesLanguage() {
    Locale.setDefault(Locale.FRANCE)
    val french = formatSessionStart(LocalDateTime.of(2026, 12, 5, 20, 0))
    Locale.setDefault(Locale.US)
    val english = formatSessionStart(LocalDateTime.of(2026, 12, 5, 20, 0))

    // The separator between date and time ("," or a space) depends on the JDK's locale data.
    assertTrue(french.startsWith("5 déc. 2026") && french.endsWith("20:00"))
    assertNotEquals(french, english)
  }
}
