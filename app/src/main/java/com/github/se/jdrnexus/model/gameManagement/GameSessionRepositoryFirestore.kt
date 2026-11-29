// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.gameManagement

import com.github.se.jdrnexus.codec.JDRFileJsonCodec
import com.github.se.jdrnexus.model.personalSpace.CampaignGroup
import com.github.se.jdrnexus.model.personalSpace.safeFirestoreRequest
import com.github.se.jdrnexus.model.repository.DiceRepository
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/** Firestore-backed session store; security rules authorize campaign reads and GM-only writes. */
class GameSessionRepositoryFirestore(
    private val firestore: FirebaseFirestore,
    private val diceRepository: DiceRepository,
) : GameSessionRepository {

  override suspend fun loadActivities(groupId: String): Result<List<GameActivityEntry>> =
      safeFirestoreRequest {
        require(groupId.isNotBlank()) { "Group ID cannot be empty." }
        val diceRolls =
            diceRepository.getDiceRollsHistory(groupId).getOrThrow().map { roll ->
              GameActivityEntry(
                  id = roll.documentId,
                  userId = roll.userId,
                  playerName = roll.username,
                  action = "Rolled ${roll.diceType} with modifier ${roll.modifier}",
                  diceResult = roll.totalValue.toString(),
                  timestamp = roll.timestamp?.time ?: System.currentTimeMillis(),
              )
            }
        val actions =
            firestore
                .collection(GROUPS_COLLECTION)
                .document(groupId)
                .collection(ACTIVITIES_COLLECTION)
                .get()
                .await()
                .documents
                .mapNotNull { document ->
                  val data = document.data ?: return@mapNotNull null
                  runCatching {
                    GameActivityEntry(
                        id = document.id,
                        userId = data.string("userId"),
                        playerName = data.string("playerName"),
                        action = data.string("action"),
                        diceResult = data["diceResult"] as? String,
                        timestamp =
                            document.getDate("timestamp")?.time ?: System.currentTimeMillis(),
                    )
                  }
                      .getOrNull()
                }
        (diceRolls + actions).sortedByDescending(GameActivityEntry::timestamp)
      }

  override fun observeActivities(groupId: String): Flow<List<GameActivityEntry>> =
      combine(
          diceRepository.getDiceRollsStream(groupId).map { rolls ->
            rolls.map { roll ->
              GameActivityEntry(
                  id = roll.documentId,
                  userId = roll.userId,
                  playerName = roll.username,
                  action = "Rolled ${roll.diceType} with modifier ${roll.modifier}",
                  diceResult = roll.totalValue.toString(),
                  timestamp = roll.timestamp?.time ?: System.currentTimeMillis(),
              )
            }
          },
          observePlayerActions(groupId),
      ) { diceRolls, actions ->
        (diceRolls + actions).sortedByDescending(GameActivityEntry::timestamp)
      }

  override suspend fun recordActivity(
      groupId: String,
      userId: String,
      playerName: String,
      action: String,
      diceResult: String?,
  ): Result<Unit> = safeFirestoreRequest {
    require(groupId.isNotBlank()) { "Group ID cannot be empty." }
    require(userId.isNotBlank()) { "User ID cannot be empty." }
    require(playerName.isNotBlank()) { "Player name cannot be empty." }
    require(action.isNotBlank()) { "Activity action cannot be empty." }
    val group =
        firestore
            .collection(GROUPS_COLLECTION)
            .document(groupId)
            .get()
            .await()
            .toObject(CampaignGroup::class.java) ?: error("Campaign group not found.")
    require(group.gameMasterId == userId || group.participantIds.contains(userId)) {
      "User is not a member of this campaign group."
    }
    firestore
        .collection(GROUPS_COLLECTION)
        .document(groupId)
        .collection(ACTIVITIES_COLLECTION)
        .add(
            mapOf(
                "userId" to userId,
                "playerName" to playerName,
                "action" to action,
                "diceResult" to diceResult,
                "timestamp" to FieldValue.serverTimestamp(),
            )
        )
        .await()
  }

  override fun observeSession(groupId: String): Flow<GameSessionSnapshot> = callbackFlow {
    val registration =
        firestore
            .collection(GROUPS_COLLECTION)
            .document(groupId)
            .collection(GM_DATA_COLLECTION)
            .document(SESSION_DOCUMENT)
            .addSnapshotListener { snapshot, error ->
              when {
                error != null -> close(error)
                snapshot != null -> {
                  try {
                    trySend(decodeSession(snapshot.data))
                  } catch (failure: Exception) {
                    close(failure)
                  }
                }
              }
            }
    awaitClose { registration.remove() }
  }

  private fun observePlayerActions(groupId: String): Flow<List<GameActivityEntry>> = callbackFlow {
    val registration =
        firestore
            .collection(GROUPS_COLLECTION)
            .document(groupId)
            .collection(ACTIVITIES_COLLECTION)
            .addSnapshotListener { snapshot, error ->
              when {
                error != null -> close(error)
                snapshot != null -> {
                  try {
                    trySend(
                        snapshot.documents.mapNotNull { document ->
                          val data = document.data ?: return@mapNotNull null
                          runCatching {
                            GameActivityEntry(
                                id = document.id,
                                userId = data.string("userId"),
                                playerName = data.string("playerName"),
                                action = data.string("action"),
                                diceResult = data["diceResult"] as? String,
                                timestamp =
                                    document.getDate("timestamp")?.time
                                        ?: System.currentTimeMillis(),
                            )
                          }
                              .getOrNull()
                        }
                    )
                  } catch (failure: Exception) {
                    close(failure)
                  }
                }
              }
            }
    awaitClose { registration.remove() }
  }

  override suspend fun saveSession(
      groupId: String,
      session: GameSessionSnapshot,
  ): Result<Unit> = safeFirestoreRequest {
    require(groupId.isNotBlank()) { "Group ID cannot be empty." }
    session.validate()
    firestore
        .collection(GROUPS_COLLECTION)
        .document(groupId)
        .collection(GM_DATA_COLLECTION)
        .document(SESSION_DOCUMENT)
        .set(encodeSession(session))
        .await()
  }

  override fun observeLore(groupId: String): Flow<List<GameLoreEntry>> =
      observeLoreQuery(groupId, sharedOnly = false)

  override fun observeSharedLore(groupId: String): Flow<List<GameLoreEntry>> =
      observeLoreQuery(groupId, sharedOnly = true)

  private fun observeLoreQuery(
      groupId: String,
      sharedOnly: Boolean,
  ): Flow<List<GameLoreEntry>> = callbackFlow {
    val collection =
        firestore.collection(GROUPS_COLLECTION).document(groupId).collection(LORE_COLLECTION)
    val query: Query = if (sharedOnly) collection.whereEqualTo("isShared", true) else collection
    val registration = query.addSnapshotListener { snapshot, error ->
      when {
        error != null -> close(error)
        snapshot != null -> {
          try {
            trySend(
                snapshot.documents.mapNotNull { document ->
                  document.data?.let { decodeLore(document.id, it) }
                }
            )
          } catch (failure: Exception) {
            close(failure)
          }
        }
      }
    }
    awaitClose { registration.remove() }
  }

  override suspend fun saveLore(groupId: String, lore: GameLoreEntry): Result<Unit> =
      safeFirestoreRequest {
        require(groupId.isNotBlank()) { "Group ID cannot be empty." }
        require(lore.id.isNotBlank()) { "Lore document ID cannot be empty." }
        require(lore.lore.title.isNotBlank()) { "Lore document title cannot be empty." }
        firestore
            .collection(GROUPS_COLLECTION)
            .document(groupId)
            .collection(LORE_COLLECTION)
            .document(lore.id)
            .set(encodeLore(lore))
            .await()
      }

  override suspend fun setLoreVisibility(
      groupId: String,
      documentId: String,
      isShared: Boolean,
  ): Result<Unit> = safeFirestoreRequest {
    require(groupId.isNotBlank()) { "Group ID cannot be empty." }
    require(documentId.isNotBlank()) { "Lore document ID cannot be empty." }
    firestore
        .collection(GROUPS_COLLECTION)
        .document(groupId)
        .collection(LORE_COLLECTION)
        .document(documentId)
        .update("isShared", isShared)
        .await()
  }

  private fun encodeSession(session: GameSessionSnapshot): Map<String, Any?> =
      mapOf(
          COMBATANTS_FIELD to session.combatants.map(::encodeCombatant),
          "isCombatActive" to session.isCombatActive,
          "currentRound" to session.currentRound,
          "currentCombatantId" to session.currentCombatantId,
          "npcs" to
              session.npcs.map { npc ->
                mapOf(
                    "id" to npc.id,
                    "name" to npc.name,
                    "portraitUrl" to npc.portraitUrl,
                    "information" to npc.information,
                )
              },
          "isGameStarted" to session.isGameStarted,
      )

  private fun encodeCombatant(combatant: GameCombatant): Map<String, Any?> =
      when (combatant) {
        is GamePlayerCombatant ->
            mapOf(
                "kind" to PLAYER_KIND,
                "id" to combatant.id,
                "sheetId" to combatant.sheetId,
                "ownerId" to combatant.ownerId,
                "name" to combatant.name,
                "initiative" to combatant.initiative,
            )
        is GameCombatNPC ->
            mapOf(
                "kind" to ENEMY_KIND,
                "id" to combatant.id,
                "character" to JDRFileJsonCodec.serializeCharacter(combatant.character),
                "initiative" to combatant.initiative,
                "sourceSheetId" to combatant.sourceSheetId,
            )
      }

  private fun decodeSession(data: Map<String, Any>?): GameSessionSnapshot {
    if (data == null) return GameSessionSnapshot()
    val combatants =
        if (data.containsKey(COMBATANTS_FIELD)) {
          (data[COMBATANTS_FIELD] as? List<*> ?: error("Invalid combatant data.")).map {
            decodeCombatant(it as? Map<*, *> ?: error("Invalid combatant data."))
          }
        } else {
          // Sessions saved before combatants existed only had enemies typed by hand.
          (data[LEGACY_ENEMIES_FIELD] as? List<*>)
              ?.map { decodeEnemy(it as? Map<*, *> ?: error("Invalid enemy data.")) }
              .orEmpty()
        }
    val npcs =
        (data["npcs"] as? List<*>)
            ?.map { item ->
              val npc = item as? Map<*, *> ?: error("Invalid NPC data.")
              GameNpc(
                  id = npc.string("id"),
                  name = npc.string("name"),
                  portraitUrl = npc["portraitUrl"] as? String,
                  information = npc.string("information"),
              )
            }
            .orEmpty()
    val round = (data["currentRound"] as? Number)?.toInt() ?: 1
    require(round >= 1) { "Combat round must be at least one." }
    val session =
        GameSessionSnapshot(
            combatants = combatants,
            isCombatActive = data["isCombatActive"] as? Boolean ?: false,
            currentRound = round,
            currentCombatantId = data["currentCombatantId"] as? String,
            npcs = npcs,
            isGameStarted = data["isGameStarted"] as? Boolean ?: false,
        )
    session.validate()
    return session
  }

  private fun decodeCombatant(data: Map<*, *>): GameCombatant =
      when (data["kind"]) {
        PLAYER_KIND ->
            GamePlayerCombatant(
                id = data.string("id"),
                sheetId = data.string("sheetId"),
                ownerId = data.string("ownerId"),
                name = data.string("name"),
                initiative = data.int("initiative"),
            )
        ENEMY_KIND -> decodeEnemy(data)
        else -> error("Invalid combatant kind.")
      }

  private fun decodeEnemy(data: Map<*, *>): GameCombatNPC =
      GameCombatNPC(
          id = data.string("id"),
          character =
              JDRFileJsonCodec.deserializeCharacter(
                  data["character"] as? String ?: error("Invalid enemy character.")
              ),
          initiative = data.int("initiative"),
          sourceSheetId = data["sourceSheetId"] as? String,
      )

  private fun encodeLore(lore: GameLoreEntry): Map<String, Any?> =
      mapOf(
          "content" to JDRFileJsonCodec.serializeLore(lore.lore),
          "isShared" to lore.isShared,
      )

  private fun decodeLore(id: String, data: Map<String, Any>): GameLoreEntry {
    val file =
        JDRFileJsonCodec.deserializeLore(
            data["content"] as? String ?: error("Invalid lore content.")
        )
    return GameLoreEntry(
        id = id,
        lore = file,
        isShared = data["isShared"] as? Boolean ?: false,
    )
  }

  private fun Map<*, *>.string(key: String): String =
      this[key] as? String ?: error("Invalid $key value.")

  private fun Map<*, *>.int(key: String): Int =
      (this[key] as? Number)?.toInt() ?: error("Invalid $key value.")

  private fun Map<*, *>.stringList(key: String): List<String> =
      ((this[key] as? List<*>) ?: emptyList<Any>()).map {
        it as? String ?: error("Invalid $key value.")
      }

  private companion object {
    const val GROUPS_COLLECTION = "campaign_groups"
    const val GM_DATA_COLLECTION = "gm_data"
    const val LORE_COLLECTION = "gm_lore"
    const val ACTIVITIES_COLLECTION = "activities"
    const val SESSION_DOCUMENT = "session"
    const val COMBATANTS_FIELD = "combatants"
    const val LEGACY_ENEMIES_FIELD = "enemies"
    const val PLAYER_KIND = "player"
    const val ENEMY_KIND = "enemy"
  }
}
