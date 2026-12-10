// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.game

/*
 * Turn rules of a combat, as pure functions on a session. The session stores the combatants in
 * the order they were added and the id of the current one; the turn order is always computed, so
 * changing an initiative sorts the order again while the current turn stays on the same combatant.
 */

/** Highest initiative first; on a tie, the combatant added first goes first. */
fun List<GameCombatant>.inTurnOrder(): List<GameCombatant> =
    // sortedByDescending is stable: equal initiatives keep the order they were added in.
    sortedByDescending { it.initiative }

/** Starts a combat at round one, with the turn on the first combatant of the order. */
fun GameSessionSnapshot.withCombatStarted(): GameSessionSnapshot {
  if (!(!isCombatActive)) throw GameSessionException(GameSessionError.COMBAT_ACTIVE)
  return copy(
      isCombatActive = true,
      currentRound = 1,
      currentCombatantId = combatants.inTurnOrder().firstOrNull()?.id,
  )
}

/** Ends the combat and clears the turn marker; the combatants stay for the next combat. */
fun GameSessionSnapshot.withCombatEnded(): GameSessionSnapshot =
    if (!isCombatActive) this else copy(isCombatActive = false, currentCombatantId = null)

/**
 * Moves the turn to the next combatant of the order. After the last one, the turn goes back to the
 * first and the round increases by one. Does nothing outside a combat or when it has nobody.
 */
fun GameSessionSnapshot.withNextTurn(): GameSessionSnapshot {
  if (!isCombatActive) return this
  val order = combatants.inTurnOrder()
  if (order.isEmpty()) return this
  val index = order.indexOfFirst { it.id == currentCombatantId }
  return when {
    // Nobody had the turn yet (the combat started empty): the first combatant takes it.
    index == -1 -> copy(currentCombatantId = order.first().id)
    index < order.lastIndex -> copy(currentCombatantId = order[index + 1].id)
    else -> {
      if (!(currentRound < Int.MAX_VALUE)) throw GameSessionException(GameSessionError.ROUND_LIMIT)
      copy(currentCombatantId = order.first().id, currentRound = currentRound + 1)
    }
  }
}

/**
 * Adds [combatant] at the end of the order of addition. During a combat that has nobody with the
 * turn, the turn goes to the first combatant of the new order.
 */
fun GameSessionSnapshot.withCombatant(combatant: GameCombatant): GameSessionSnapshot {
  if (!(combatants.none { it.id == combatant.id }))
      throw GameSessionException(GameSessionError.COMBATANT_EXISTS)
  val added = copy(combatants = combatants + combatant)
  return if (isCombatActive && currentCombatantId == null) {
    added.copy(currentCombatantId = added.combatants.inTurnOrder().first().id)
  } else added
}

/** Changes the initiative of a combatant; the order is sorted again, the turn does not move. */
fun GameSessionSnapshot.withInitiative(combatantId: String, initiative: Int): GameSessionSnapshot {
  if (!(combatants.any { it.id == combatantId }))
      throw GameSessionException(GameSessionError.COMBATANT_NOT_FOUND)
  return copy(
      combatants =
          combatants.map { combatant ->
            if (combatant.id != combatantId) combatant
            else
                when (combatant) {
                  is GamePlayerCombatant -> combatant.copy(initiative = initiative)
                  is GameCombatNPC -> combatant.copy(initiative = initiative)
                }
          }
  )
}

/**
 * Removes a combatant. Removing the current one passes the turn to the next one, as [withNextTurn]
 * would; removing the only combatant clears the marker. An unknown id changes nothing.
 */
fun GameSessionSnapshot.withoutCombatant(combatantId: String): GameSessionSnapshot {
  if (combatants.none { it.id == combatantId }) return this
  val remaining = combatants.filterNot { it.id == combatantId }
  return when {
    currentCombatantId != combatantId -> copy(combatants = remaining)
    remaining.isEmpty() -> copy(combatants = remaining, currentCombatantId = null)
    // With another combatant left, the next turn never lands on the removed one.
    else -> withNextTurn().copy(combatants = remaining)
  }
}
