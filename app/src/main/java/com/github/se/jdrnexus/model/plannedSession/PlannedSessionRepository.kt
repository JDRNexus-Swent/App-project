// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.plannedSession

import com.github.se.jdrnexus.model.group.CampaignGroup
import java.time.LocalDateTime
import kotlinx.coroutines.flow.Flow

/**
 * The next game session of a campaign group: one evening of play, planned by the group's Game
 * Master. A group has at most one.
 *
 * @property dateTime When the session starts, in the phone's time zone.
 * @property placeName The place as the Game Master typed it.
 * @property latitude Latitude of [placeName], as found by the city search.
 * @property longitude Longitude of [placeName], as found by the city search.
 * @property freeSeats Seats still open to new players; 0 means the table is full.
 * @property showOnMap Whether the session is also listed publicly on the Map.
 * @property groupName The group's name. [PlannedSessionRepository.saveNextSession] ignores the
 *   value given and stores a copy of the group's name, cut to [MAX_TEXT_LENGTH] characters; a
 *   session read back holds that copy, or "" when the stored document has none.
 * @property gameMasterName The Game Master's display name, saved, cut and read back like
 *   [groupName]; blank when the Game Master has no name, and the screen then shows its own text.
 */
data class PlannedSession(
    val groupId: String,
    val dateTime: LocalDateTime,
    val placeName: String,
    val latitude: Double,
    val longitude: Double,
    val freeSeats: Int,
    val showOnMap: Boolean,
    val groupName: String = "",
    val gameMasterName: String = "",
) {

  /**
   * Checks that the session can be stored: a group id and a place that are not blank, a place of at
   * most [MAX_PLACE_LENGTH] characters, coordinates on the globe, and no negative seats. A date in
   * the past is not checked here, because only the caller knows the current time.
   *
   * @return success, or a [PlannedSessionException] with [PlannedSessionError.INVALID_SESSION] when
   *   any check fails, without saying which.
   */
  fun validate(): Result<Unit> {
    val valid =
        groupId.isNotBlank() &&
            placeName.isNotBlank() &&
            placeName.length <= MAX_PLACE_LENGTH &&
            latitude in -90.0..90.0 &&
            longitude in -180.0..180.0 &&
            freeSeats >= 0
    return if (valid) Result.success(Unit)
    else Result.failure(PlannedSessionException(PlannedSessionError.INVALID_SESSION))
  }

  companion object {
    /**
     * Longest group name and Game Master name, in characters. The `map_sessions` rule in
     * `firestore.rules` applies the same limit to the listing's `title` and `gameMasterName`.
     */
    const val MAX_TEXT_LENGTH = 100

    /**
     * Longest group description copied to the listing, in characters: the group's own limit. The
     * `map_sessions` rule applies the same limit.
     */
    const val MAX_DESCRIPTION_LENGTH = CampaignGroup.MAX_DESCRIPTION_LENGTH

    /** Longest place name, in characters. The `map_sessions` rule applies the same limit. */
    const val MAX_PLACE_LENGTH = 200
  }
}

/**
 * Stores the next [PlannedSession] of each campaign group, readable by the group's members. When
 * the session has [PlannedSession.showOnMap], the repository also writes its public listing, which
 * the Map shows to every signed-in user; the listing's id is the group id, so a group has at most
 * one.
 *
 * A session whose start time has passed counts as no session: it is not emitted, and the next save
 * replaces it. The start time is checked when a value is emitted, so a session that starts while it
 * is being observed stays until the next change; a screen that needs it to disappear at the exact
 * time filters by time itself.
 *
 * Failures are returned as a [Result.failure] holding a [PlannedSessionException], except
 * [kotlinx.coroutines.CancellationException], which is rethrown. [observeNextSession] instead ends
 * with the [PlannedSessionException], for example when the user leaves the group or signs out;
 * [observeNextSessions] handles a refused group itself, see there.
 */
interface PlannedSessionRepository {

  /** Emits the group's next session, or null when none is planned, then again after each change. */
  fun observeNextSession(groupId: String): Flow<PlannedSession?>

  /**
   * Emits the next sessions of the groups in [groupIds] (the user's own groups, for the Map), then
   * again after each change. Groups without a session are left out; an empty [groupIds] emits an
   * empty list.
   *
   * A group whose read is refused ([PlannedSessionError.PERMISSION_DENIED], for example after the
   * user left it, or for a group the phone has just created that the server does not list in the
   * user's groups yet) counts as having no session, and is watched again after a delay that doubles
   * up to 32 s, until its read succeeds or the collection stops. Any other error ends the flow with
   * the [PlannedSessionException]. Signed out, every group is refused, so the flow emits an empty
   * list and keeps retrying until the caller stops collecting.
   */
  fun observeNextSessions(groupIds: List<String>): Flow<List<PlannedSession>>

  /**
   * Saves [session] as its group's next session, replacing any earlier one. Writes the public
   * listing when [PlannedSession.showOnMap] is true and removes it otherwise, in the same write, so
   * nothing is half-saved.
   *
   * @return [PlannedSessionError.INVALID_SESSION] when [PlannedSession.validate] fails,
   *   [PlannedSessionError.PERMISSION_DENIED] when the user is not the group's Game Master or is
   *   signed out, or [PlannedSessionError.UNKNOWN].
   */
  suspend fun saveNextSession(session: PlannedSession): Result<Unit>

  /**
   * Cancels the group's next session and removes its listing. Succeeds when nothing is planned.
   *
   * @return [PlannedSessionError.PERMISSION_DENIED] when the user is not the group's Game Master or
   *   is signed out, or [PlannedSessionError.UNKNOWN].
   */
  suspend fun cancelNextSession(groupId: String): Result<Unit>
}

/** Why a [PlannedSessionRepository] operation failed. */
enum class PlannedSessionError {
  INVALID_SESSION,
  PERMISSION_DENIED,
  UNKNOWN,
}

/** Failure of a [PlannedSessionRepository] operation. */
class PlannedSessionException(val error: PlannedSessionError, cause: Throwable? = null) :
    Exception(error.name, cause)
