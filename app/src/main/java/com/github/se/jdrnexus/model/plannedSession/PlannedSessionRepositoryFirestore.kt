// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.plannedSession

import com.firebase.geofire.GeoFireUtils
import com.firebase.geofire.GeoLocation
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthUser
import com.github.se.jdrnexus.model.firestore.safeFirestoreRequest
import com.github.se.jdrnexus.model.map.MapRepositoryFirestore.Companion.AVAILABLE_SEATS_FIELD
import com.github.se.jdrnexus.model.map.MapRepositoryFirestore.Companion.COORDINATES_FIELD
import com.github.se.jdrnexus.model.map.MapRepositoryFirestore.Companion.DATE_FIELD
import com.github.se.jdrnexus.model.map.MapRepositoryFirestore.Companion.DESCRIPTION_FIELD
import com.github.se.jdrnexus.model.map.MapRepositoryFirestore.Companion.GAME_MASTER_NAME_FIELD
import com.github.se.jdrnexus.model.map.MapRepositoryFirestore.Companion.GEOHASH_FIELD
import com.github.se.jdrnexus.model.map.MapRepositoryFirestore.Companion.MAP_SESSIONS_COLLECTION
import com.github.se.jdrnexus.model.map.MapRepositoryFirestore.Companion.PLACE_NAME_FIELD
import com.github.se.jdrnexus.model.map.MapRepositoryFirestore.Companion.TITLE_FIELD
import com.github.se.jdrnexus.model.profile.ProfileRepository
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.GeoPoint
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.tasks.await

/**
 * [PlannedSessionRepository] on Firestore (DATA_ARCHITECTURE.md, section 1.10). A group's session
 * is the document `campaign_groups/{groupId}/sessions/next`, readable by the group's members. While
 * it is shown on the map, its public listing is `map_sessions/{groupId}`, with the fields
 * [com.github.se.jdrnexus.model.map.MapRepositoryFirestore] reads, plus the place's name.
 *
 * The signed-in user comes from [authRepository]. The Game Master's name is their profile name from
 * [profileRepository], else their sign-up name, else [DEFAULT_GAME_MASTER_NAME], so the Map never
 * drops the listing for a blank name. The group name and the Game Master's name are cut to
 * [PlannedSession.MAX_TEXT_LENGTH] characters before they are stored. The listing also copies the
 * group's description, cut to [PlannedSession.MAX_DESCRIPTION_LENGTH]. Dates are converted in
 * [zoneId]; [now] decides which sessions have already started.
 */
class PlannedSessionRepositoryFirestore(
    private val firestore: FirebaseFirestore,
    private val authRepository: AuthRepository,
    private val profileRepository: ProfileRepository,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
    private val now: () -> Instant = Instant::now,
) : PlannedSessionRepository {

  private val groups = firestore.collection(GROUPS_COLLECTION)

  override fun observeNextSession(groupId: String): Flow<PlannedSession?> = callbackFlow {
    val registration =
        sessionRef(groupId).addSnapshotListener { snapshot, error ->
          if (error != null) close(error) else trySend(snapshot?.toPlannedSession(groupId))
        }
    awaitClose { registration.remove() }
  }
      // Every failure, including an invalid id, ends the flow as a PlannedSessionException.
      .catch { throw it.toSessionException() }

  override fun observeNextSessions(groupIds: List<String>): Flow<List<PlannedSession>> =
      // combine never emits without flows, so no group gives an empty list directly.
      if (groupIds.isEmpty()) flowOf(emptyList())
      else
          combine(
              groupIds.map { id ->
                // A refused group counts as having no session, and is watched again later: a group
                // the phone has just created can be refused until the server lists it in the
                // user's groupIds.
                observeNextSession(id).retryWhen { e, attempt ->
                  val refused =
                      (e as? PlannedSessionException)?.error ==
                          PlannedSessionError.PERMISSION_DENIED
                  if (refused) {
                    emit(null)
                    delay(refusedGroupRetryDelayMs(attempt))
                  }
                  refused
                }
              }
          ) { sessions ->
            sessions.filterNotNull()
          }

  override suspend fun saveNextSession(session: PlannedSession): Result<Unit> = sessionRequest {
    session.validate().getOrThrow()
    val user =
        authRepository.authState.firstOrNull()
            ?: throw PlannedSessionException(PlannedSessionError.PERMISSION_DENIED)
    val gameMasterName = gameMasterName(user).take(PlannedSession.MAX_TEXT_LENGTH)
    val start = session.dateTime.atZone(zoneId).toInstant()
    val dateTime = Timestamp(start.epochSecond, start.nano)
    val coordinates = GeoPoint(session.latitude, session.longitude)

    // The session and its listing change together: nothing is half-saved. The group is read in the
    // same transaction: if it changes before the commit, Firestore runs it again, so the listing
    // always holds the group's current name and description.
    firestore
        .runTransaction { transaction ->
          val group = transaction.get(groups.document(session.groupId))
          val groupName = group.getString(NAME_FIELD).orEmpty().take(PlannedSession.MAX_TEXT_LENGTH)
          val description =
              group
                  .getString(GROUP_DESCRIPTION_FIELD)
                  .orEmpty()
                  .take(PlannedSession.MAX_DESCRIPTION_LENGTH)
          transaction.set(
              sessionRef(session.groupId),
              mapOf(
                  DATE_FIELD to dateTime,
                  PLACE_NAME_FIELD to session.placeName,
                  COORDINATES_FIELD to coordinates,
                  FREE_SEATS_FIELD to session.freeSeats,
                  SHOW_ON_MAP_FIELD to session.showOnMap,
                  GROUP_NAME_FIELD to groupName,
                  GAME_MASTER_NAME_FIELD to gameMasterName,
              ),
          )
          val listing = listingRef(session.groupId)
          if (session.showOnMap) {
            transaction.set(
                listing,
                mapOf(
                    COORDINATES_FIELD to coordinates,
                    GEOHASH_FIELD to
                        GeoFireUtils.getGeoHashForLocation(
                            GeoLocation(session.latitude, session.longitude)
                        ),
                    DATE_FIELD to dateTime,
                    TITLE_FIELD to groupName,
                    GAME_MASTER_NAME_FIELD to gameMasterName,
                    DESCRIPTION_FIELD to description,
                    AVAILABLE_SEATS_FIELD to session.freeSeats,
                    PLACE_NAME_FIELD to session.placeName,
                ),
            )
          } else {
            transaction.delete(listing)
          }
        }
        .await()
  }

  override suspend fun cancelNextSession(groupId: String): Result<Unit> = sessionRequest {
    // Deleting a missing document succeeds, so cancelling with nothing planned succeeds too.
    val batch = firestore.batch()
    batch.delete(sessionRef(groupId))
    batch.delete(listingRef(groupId))
    batch.commit().await()
  }

  private fun sessionRef(groupId: String) =
      groups.document(groupId).collection(SESSIONS_COLLECTION).document(NEXT_SESSION_ID)

  private fun listingRef(groupId: String) =
      firestore.collection(MAP_SESSIONS_COLLECTION).document(groupId)

  private suspend fun gameMasterName(user: AuthUser): String =
      profileRepository.getProfile(user.uid).getOrNull()?.username?.takeIf { it.isNotBlank() }
          ?: user.username?.takeIf { it.isNotBlank() }
          ?: DEFAULT_GAME_MASTER_NAME

  /**
   * The stored session, or null when there is none, it has already started (per [now]), or it is
   * malformed: a field missing or of the wrong type. Fields are cast, like
   * `MapRepositoryFirestore.toMapGame` does, because the typed getters (`getLong`...) throw on a
   * wrong type inside the snapshot listener, where the flow cannot catch it. It runs on each
   * snapshot, so a session that starts while it is observed stays until the next one.
   */
  private fun DocumentSnapshot.toPlannedSession(groupId: String): PlannedSession? {
    val start = (get(DATE_FIELD) as? Timestamp)?.toDate()?.toInstant() ?: return null
    if (!start.isAfter(now())) return null
    val point = get(COORDINATES_FIELD) as? GeoPoint ?: return null
    return PlannedSession(
        groupId = groupId,
        dateTime = LocalDateTime.ofInstant(start, zoneId),
        placeName = get(PLACE_NAME_FIELD) as? String ?: return null,
        latitude = point.latitude,
        longitude = point.longitude,
        freeSeats = (get(FREE_SEATS_FIELD) as? Number)?.toInt() ?: return null,
        showOnMap = get(SHOW_ON_MAP_FIELD) as? Boolean ?: return null,
        groupName = get(GROUP_NAME_FIELD) as? String ?: "",
        gameMasterName = get(GAME_MASTER_NAME_FIELD) as? String ?: "",
    )
  }

  // Runs [action]; a failure becomes a PlannedSessionException chosen from its type and code.
  private suspend fun sessionRequest(action: suspend () -> Unit): Result<Unit> =
      safeFirestoreRequest(action)
          .fold({ Result.success(it) }, { Result.failure(it.toSessionException()) })

  private fun Throwable.toSessionException(): PlannedSessionException =
      when {
        this is PlannedSessionException -> this
        this is FirebaseFirestoreException &&
            code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            PlannedSessionException(PlannedSessionError.PERMISSION_DENIED, this)
        else -> PlannedSessionException(PlannedSessionError.UNKNOWN, this)
      }

  companion object {
    // The session document and its seat field; GroupRepositoryFirestore.joinGroupFromMap also
    // writes the seat.
    const val SESSIONS_COLLECTION = "sessions"
    const val NEXT_SESSION_ID = "next"
    const val FREE_SEATS_FIELD = "freeSeats"

    // The Game Master's name when they have neither a profile name nor a sign-up name.
    private const val DEFAULT_GAME_MASTER_NAME = "Game Master"
    private const val GROUPS_COLLECTION = "campaign_groups"
    private const val NAME_FIELD = "name"
    private const val GROUP_DESCRIPTION_FIELD = "description"
    private const val SHOW_ON_MAP_FIELD = "showOnMap"
    private const val GROUP_NAME_FIELD = "groupName"

    // A refused group is watched again after 1 s, then 2 s, 4 s… never more than 32 s apart.
    private const val FIRST_REFUSED_RETRY_DELAY_MS = 1_000L
    private const val MAX_REFUSED_RETRY_DOUBLINGS = 5

    private fun refusedGroupRetryDelayMs(attempt: Long) =
        FIRST_REFUSED_RETRY_DELAY_MS shl
            attempt.coerceAtMost(MAX_REFUSED_RETRY_DOUBLINGS.toLong()).toInt()
  }
}
