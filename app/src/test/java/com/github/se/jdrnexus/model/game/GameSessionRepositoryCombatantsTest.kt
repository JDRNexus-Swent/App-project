// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.game

import com.github.se.jdrnexus.model.sheet.CharacterFile
import com.github.se.jdrnexus.model.sheet.CharacterHealthPoints
import com.github.se.jdrnexus.model.sheet.codec.JDRFileJsonCodec
import com.github.se.jdrnexus.utils.FakeDiceRepository
import com.github.se.jdrnexus.utils.FirebaseEmulatorTestUtils
import com.github.se.jdrnexus.utils.waitFor
import com.google.firebase.firestore.FirebaseFirestore
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The combatants of the session against the Firestore emulator, including the old format. */
@RunWith(RobolectricTestRunner::class)
class GameSessionRepositoryCombatantsTest {
  private lateinit var firestore: FirebaseFirestore
  private lateinit var repository: GameSessionRepositoryFirestore
  private val groupId = UUID.randomUUID().toString()

  private val goblin =
      CharacterFile("Goblin", emptyList(), emptyList(), CharacterHealthPoints(6, 8))
  private val aria =
      GamePlayerCombatant(
          id = "aria",
          sheetId = "aria-sheet",
          ownerId = PLAYER_ID,
          name = "Aria",
          initiative = 17,
      )
  private val goblinCopy =
      GameCombatNPC(id = "goblin-1", character = goblin, initiative = 14, sourceSheetId = "goblin")

  @Before
  fun setUp() {
    firestore = FirebaseEmulatorTestUtils.signInAs(GM_ID)
    runBlocking {
      FirebaseEmulatorTestUtils.writeGroupWithMembersBypassingRules(
          firestore,
          groupId,
          GM_ID,
          PLAYER_ID,
      )
    }
    repository = GameSessionRepositoryFirestore(firestore, FakeDiceRepository())
  }

  @After
  fun tearDown() {
    runBlocking {
      FirebaseEmulatorTestUtils.tearDown(
          firestore,
          "campaign_groups/$groupId/gm_data",
          "campaign_groups",
          "users",
      )
    }
  }

  @Test
  fun playerCharactersEnemiesAndTheCurrentTurnAreSavedAndObserved() = runBlocking {
    val session =
        GameSessionSnapshot(
            combatants = listOf(aria, goblinCopy, goblinCopy.copy(id = "goblin-2")),
            isCombatActive = true,
            currentRound = 2,
            currentCombatantId = "goblin-1",
        )

    assertEquals(Result.success(Unit), repository.saveSession(groupId, session))

    assertEquals(session, repository.observeSession(groupId).waitFor { it == session })
  }

  @Test
  fun aSessionSavedBeforeCombatantsLoadsItsEnemiesTypedByHand() = runBlocking {
    writeLegacySession("isCombatActive" to true, "currentRound" to 3)

    val session = repository.observeSession(groupId).waitFor { it.combatants.isNotEmpty() }

    assertEquals(
        GameSessionSnapshot(
            combatants = listOf(GameCombatNPC("enemy-1", goblin, 0, sourceSheetId = null)),
            isCombatActive = true,
            currentRound = 3,
            currentCombatantId = null,
        ),
        session,
    )
  }

  @Test
  fun savingASessionLoadedFromTheOldFormatStoresItAsCombatants() = runBlocking {
    writeLegacySession()
    val legacy = repository.observeSession(groupId).waitFor { it.combatants.isNotEmpty() }

    repository.saveSession(groupId, legacy.copy(currentRound = 2)).getOrThrow()

    val stored = sessionDocument().get().await().data.orEmpty()
    val combatants = (stored["combatants"] as List<*>).map { it as Map<*, *> }
    assertEquals(listOf("enemy" to "enemy-1"), combatants.map { it["kind"] to it["id"] })
    assertEquals(
        setOf("combatants"),
        stored.keys.filter { it == "combatants" || it == "enemies" }.toSet(),
    )
  }

  @Test
  fun corruptedCombatantsFailTheSessionStream() = runBlocking {
    val corruptedSessions =
        listOf(
            mapOf("combatants" to "not a list"),
            mapOf("combatants" to listOf("not a combatant")),
            mapOf("combatants" to listOf(mapOf("kind" to "dragon", "id" to "x"))),
            mapOf("combatants" to listOf(mapOf("kind" to "player", "id" to "aria"))),
            mapOf(
                "combatants" to
                    listOf(
                        mapOf(
                            "kind" to "player",
                            "id" to "aria",
                            "sheetId" to "aria-sheet",
                            "ownerId" to PLAYER_ID,
                            "name" to "Aria",
                            "initiative" to 17,
                        )
                    ),
                "isCombatActive" to true,
                "currentCombatantId" to "ghost",
            ),
        )

    val failures = corruptedSessions.map { observeSessionFailure(it) }

    assertEquals(
        listOf(
            "Invalid combatant data.",
            "Invalid combatant data.",
            "Invalid combatant kind.",
            "Invalid sheetId value.",
            GameSessionError.CURRENT_COMBATANT_MISSING.name,
        ),
        failures,
    )
  }

  private fun sessionDocument() =
      firestore.collection("campaign_groups/$groupId/gm_data").document("session")

  /**
   * Stores a session in the format used before combatants: one enemy "enemy-1" typed by hand in the
   * `enemies` field, with [fields] added to the document.
   */
  private suspend fun writeLegacySession(vararg fields: Pair<String, Any>) {
    val enemy =
        mapOf(
            "id" to "enemy-1",
            "character" to JDRFileJsonCodec.serializeCharacter(goblin),
            "initiative" to 0,
        )
    sessionDocument().set(mapOf("enemies" to listOf(enemy)) + fields).await()
  }

  /** Stores [data] as the session document and returns the error the session stream fails with. */
  private suspend fun observeSessionFailure(data: Map<String, Any>): String? {
    sessionDocument().set(data).await()
    return runCatching { repository.observeSession(groupId).waitFor { true } }
        .exceptionOrNull()
        ?.message
  }

  private companion object {
    const val GM_ID = "gm-1"
    const val PLAYER_ID = "player-1"
  }
}
