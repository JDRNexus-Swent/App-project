// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.game

import com.github.se.jdrnexus.model.sheet.CharacterFile
import com.github.se.jdrnexus.model.sheet.CharacterHealthPoints
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CombatTurnsTest {
  // The example of #304. The GM adds them in an order unlike the turn order (Aria, Goblin 1,
  // Goblin 2, Borin): the first and last added are neither the first nor the last to play.
  private val aria = player("aria", "Aria", 17)
  private val goblin1 = enemy("goblin-1", 14)
  private val borin = player("borin", "Borin", 12)
  private val goblin2 = enemy("goblin-2", 14)
  private val example = GameSessionSnapshot(combatants = listOf(goblin1, borin, aria, goblin2))

  @Test
  fun turnOrderIsHighestInitiativeFirstWithTiesInTheOrderAdded() {
    val order = example.combatants.inTurnOrder()

    assertEquals(listOf("aria", "goblin-1", "goblin-2", "borin"), order.map { it.id })
  }

  @Test
  fun startingACombatPutsTheTurnOnTheFirstCombatantAtRoundOne() {
    val started = example.copy(currentRound = 4).withCombatStarted()

    assertEquals(
        example.copy(isCombatActive = true, currentRound = 1, currentCombatantId = "aria"),
        started,
    )
  }

  @Test
  fun startingAnEmptyCombatHasNoCurrentTurn() {
    val started = GameSessionSnapshot(currentRound = 4).withCombatStarted()

    assertTrue(started.isCombatActive)
    assertEquals(1, started.currentRound)
    assertNull(started.currentCombatantId)
  }

  @Test
  fun startingACombatTwiceIsRejected() {
    val started = example.withCombatStarted()

    val failure = assertThrows(IllegalArgumentException::class.java) { started.withCombatStarted() }

    assertEquals(GameSessionError.COMBAT_ACTIVE, (failure as GameSessionException).error)
  }

  @Test
  fun nextTurnFollowsTheOrderAndGoesBackToTheFirstWithANewRound() {
    var session = example.withCombatStarted()
    val turns = mutableListOf(session.currentCombatantId to session.currentRound)

    repeat(4) {
      session = session.withNextTurn()
      turns += session.currentCombatantId to session.currentRound
    }

    assertEquals(
        listOf("aria" to 1, "goblin-1" to 1, "goblin-2" to 1, "borin" to 1, "aria" to 2),
        turns,
    )
  }

  @Test
  fun nextTurnOutsideACombatChangesNothing() {
    assertEquals(example, example.withNextTurn())
  }

  @Test
  fun nextTurnInACombatWithNobodyChangesNothing() {
    val empty = GameSessionSnapshot(isCombatActive = true)

    assertEquals(empty, empty.withNextTurn())
  }

  @Test
  fun nextTurnWithoutACurrentCombatantGivesTheTurnToTheFirst() {
    // A session saved before turns existed: an active combat without a marker.
    val legacy = example.copy(isCombatActive = true, currentRound = 3)

    assertEquals(legacy.copy(currentCombatantId = "aria"), legacy.withNextTurn())
  }

  @Test
  fun nextTurnAfterTheLastCombatantOfTheLastPossibleRoundFails() {
    val session =
        example.copy(
            isCombatActive = true,
            currentRound = Int.MAX_VALUE,
            currentCombatantId = "borin",
        )

    val failure = assertThrows(GameSessionException::class.java) { session.withNextTurn() }

    assertEquals(GameSessionError.ROUND_LIMIT, (failure as GameSessionException).error)
  }

  @Test
  fun endingACombatClearsTheTurnAndKeepsTheCombatantsAndTheRound() {
    val session =
        example.copy(isCombatActive = true, currentRound = 2, currentCombatantId = "goblin-1")

    val ended = session.withCombatEnded()

    assertFalse(ended.isCombatActive)
    assertNull(ended.currentCombatantId)
    assertEquals(2, ended.currentRound)
    assertEquals(example.combatants, ended.combatants)
  }

  @Test
  fun endingACombatThatIsNotActiveChangesNothing() {
    assertEquals(example, example.withCombatEnded())
  }

  @Test
  fun changingAnInitiativeSortsTheOrderAgainAndKeepsTheCurrentTurn() {
    val session = example.withCombatStarted().withNextTurn() // Goblin 1's turn.

    val changed = session.withInitiative("borin", 20)

    assertEquals(
        listOf("borin", "aria", "goblin-1", "goblin-2"),
        changed.combatants.inTurnOrder().map { it.id },
    )
    assertEquals("goblin-1", changed.currentCombatantId)
    assertEquals(listOf(14, 20, 17, 14), changed.combatants.map { it.initiative })
  }

  @Test
  fun changingTheInitiativeOfAnUnknownCombatantIsRejected() {
    val failure =
        assertThrows(IllegalArgumentException::class.java) { example.withInitiative("ghost", 3) }

    assertEquals(GameSessionError.COMBATANT_NOT_FOUND, (failure as GameSessionException).error)
  }

  @Test
  fun removingTheCurrentCombatantPassesTheTurnToTheNextOne() {
    val session = example.withCombatStarted().withNextTurn() // Goblin 1's turn.

    val removed = session.withoutCombatant("goblin-1")

    assertEquals(listOf("borin", "aria", "goblin-2"), removed.combatants.map { it.id })
    assertEquals("goblin-2" to 1, removed.currentCombatantId to removed.currentRound)
  }

  @Test
  fun removingTheLastCombatantOfTheOrderDuringItsTurnStartsTheNextRound() {
    val session =
        example.copy(isCombatActive = true, currentRound = 2, currentCombatantId = "borin")

    val removed = session.withoutCombatant("borin")

    assertEquals("aria" to 3, removed.currentCombatantId to removed.currentRound)
  }

  @Test
  fun removingTheOnlyCombatantClearsTheTurnAndKeepsTheRound() {
    val session =
        GameSessionSnapshot(
            combatants = listOf(aria),
            isCombatActive = true,
            currentRound = 3,
            currentCombatantId = "aria",
        )

    val removed = session.withoutCombatant("aria")

    assertTrue(removed.combatants.isEmpty())
    assertNull(removed.currentCombatantId)
    assertEquals(3, removed.currentRound)
    assertTrue(removed.isCombatActive)
  }

  @Test
  fun removingAnotherCombatantKeepsTheCurrentTurn() {
    val session = example.withCombatStarted()

    val removed = session.withoutCombatant("borin")

    assertEquals("aria", removed.currentCombatantId)
    assertEquals(listOf("goblin-1", "aria", "goblin-2"), removed.combatants.map { it.id })
  }

  @Test
  fun removingAnUnknownCombatantChangesNothing() {
    val session = example.withCombatStarted()

    assertEquals(session, session.withoutCombatant("ghost"))
  }

  @Test
  fun addingACombatantToACombatWithNobodyGivesItTheTurn() {
    val session = GameSessionSnapshot().withCombatStarted()

    val added = session.withCombatant(borin)

    assertEquals("borin", added.currentCombatantId)
  }

  @Test
  fun addingACombatantToACombatWithoutATurnGivesTheTurnToTheFirstOfTheOrder() {
    // A session saved before turns existed: an active combat with combatants but no marker.
    val legacy = example.copy(isCombatActive = true, currentRound = 3)

    val added = legacy.withCombatant(enemy("goblin-3", 5))

    assertEquals("aria", added.currentCombatantId)
  }

  @Test
  fun addingACombatantKeepsTheCurrentTurnAndTheOrderOfAddition() {
    val session = GameSessionSnapshot(combatants = listOf(borin)).withCombatStarted()

    val added = session.withCombatant(aria)

    assertEquals("borin", added.currentCombatantId)
    assertEquals(listOf("borin", "aria"), added.combatants.map { it.id })
  }

  @Test
  fun addingACombatantOutsideACombatGivesNoTurn() {
    assertNull(GameSessionSnapshot().withCombatant(aria).currentCombatantId)
  }

  @Test
  fun addingTheSameCombatantIdTwiceIsRejected() {
    val failure =
        assertThrows(IllegalArgumentException::class.java) {
          example.withCombatant(goblin1.copy(initiative = 3))
        }

    assertEquals(GameSessionError.COMBATANT_EXISTS, (failure as GameSessionException).error)
  }

  private fun player(id: String, name: String, initiative: Int) =
      GamePlayerCombatant(
          id = id,
          sheetId = "$id-sheet",
          ownerId = "$id-owner",
          name = name,
          initiative = initiative,
      )

  private fun enemy(id: String, initiative: Int) =
      GameCombatNPC(
          id = id,
          character =
              CharacterFile("Goblin", emptyList(), emptyList(), CharacterHealthPoints(7, 7)),
          initiative = initiative,
          sourceSheetId = "goblin-sheet",
      )
}
