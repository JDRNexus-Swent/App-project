// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.gameManagement

import com.github.se.jdrnexus.model.filerepresentation.CharacterFile
import com.github.se.jdrnexus.model.filerepresentation.CharacterHealthPoints
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GameSessionSnapshotTest {
  private val goblin =
      GameCombatNPC(
          id = "enemy-1",
          character =
              CharacterFile("Goblin", emptyList(), emptyList(), CharacterHealthPoints(6, 8)),
          initiative = 12,
      )
  private val aria =
      GamePlayerCombatant(
          id = "aria",
          sheetId = "aria-sheet",
          ownerId = "player-1",
          name = "Aria",
          initiative = 17,
      )
  private val guide = GameNpc(id = "npc-1", name = "Guide", portraitUrl = null, information = "")

  @Test
  fun invalidEnemiesAreRejected() {
    val invalidEnemies =
        listOf(
            goblin.copy(id = " "),
            goblin.copy(character = goblin.character.copy(name = " ")),
            goblin.copy(character = goblin.character.copy(hp = CharacterHealthPoints(0, 0))),
            goblin.copy(character = goblin.character.copy(hp = CharacterHealthPoints(-1, 8))),
        )

    val rejections = invalidEnemies.map {
      rejectionOf(GameSessionSnapshot(combatants = listOf(it)))
    }

    assertEquals(
        listOf(
            "Enemy ID and name are required.",
            "Enemy ID and name are required.",
            "Enemy HP must be between zero and max HP.",
            "Enemy HP must be between zero and max HP.",
        ),
        rejections,
    )
  }

  @Test
  fun invalidPlayerCharactersAreRejected() {
    val invalidPlayers =
        listOf(
            aria.copy(id = " "),
            aria.copy(sheetId = " "),
            aria.copy(ownerId = ""),
            aria.copy(name = " "),
        )

    val rejections = invalidPlayers.map {
      rejectionOf(GameSessionSnapshot(combatants = listOf(it)))
    }

    assertEquals(List(4) { "Player character ID, sheet, owner and name are required." }, rejections)
  }

  @Test
  fun enemyWithABlankSourceSheetIsRejected() {
    val session = GameSessionSnapshot(combatants = listOf(goblin.copy(sourceSheetId = " ")))

    assertEquals("Enemy source sheet ID cannot be blank.", rejectionOf(session))
  }

  @Test
  fun aPlayerAndAnEnemyCannotShareAnId() {
    val session = GameSessionSnapshot(combatants = listOf(aria, goblin.copy(id = aria.id)))

    assertEquals("Combatant IDs must be unique.", rejectionOf(session))
  }

  @Test
  fun theCurrentTurnMustBelongToAnActiveCombatAndOneOfItsCombatants() {
    val outsideCombat = GameSessionSnapshot(combatants = listOf(aria), currentCombatantId = aria.id)
    val unknownCombatant =
        GameSessionSnapshot(
            combatants = listOf(aria),
            isCombatActive = true,
            currentCombatantId = "ghost",
        )

    assertEquals(
        listOf(
            "Only an active combat has a current turn.",
            "The current combatant is not in the combat.",
        ),
        listOf(rejectionOf(outsideCombat), rejectionOf(unknownCombatant)),
    )
  }

  @Test
  fun invalidNpcsAreRejected() {
    val invalidNpcs = listOf(guide.copy(id = " "), guide.copy(name = " "))

    val rejections = invalidNpcs.map { rejectionOf(GameSessionSnapshot(npcs = listOf(it))) }

    assertEquals(
        listOf("NPC ID and name are required.", "NPC ID and name are required."),
        rejections,
    )
  }

  private fun rejectionOf(session: GameSessionSnapshot): String? =
      assertThrows(IllegalArgumentException::class.java) { session.validate() }.message
}
