// Co-authored-by: OpenAI Codex
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.map

import com.firebase.geofire.GeoFireUtils
import com.firebase.geofire.GeoLocation
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.tasks.await

/**
 * Reads public session listings from [MAP_SESSIONS_COLLECTION].
 *
 * Campaign groups are readable only by their members, so nearby players discover sessions through
 * this separate listing collection. Malformed listings are skipped rather than failing the map.
 *
 * Firestore cannot query a radius, so each listing must store, next to its `coordinates`, a
 * [GEOHASH_FIELD] computed with `GeoFireUtils.getGeoHashForLocation`. Listings without it never
 * appear around a location.
 */
class MapRepositoryFirestore(
    private val firestore: FirebaseFirestore,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
    private val now: () -> Instant = Instant::now,
) : MapRepository {

  override suspend fun loadGamesNear(location: MapLocation?): List<MapGame> {
    val sessions = firestore.collection(MAP_SESSIONS_COLLECTION)
    val now = now()
    if (location == null) {
      // Without a center there is no radius, so show every upcoming session, soonest first.
      return sessions
          .whereGreaterThanOrEqualTo(DATE_FIELD, Timestamp(now.epochSecond, now.nano))
          .get()
          .await()
          .documents
          .mapNotNull { it.toMapGame(center = null, now = now) }
          .sortedBy { it.dateTime }
    }

    // Each bound is a geohash range covering part of the circle; together they cover all of it.
    // The queries start together and run in parallel.
    val center = GeoLocation(location.latitude, location.longitude)
    val queries =
        GeoFireUtils.getGeoHashQueryBounds(center, RADIUS_KM * 1000).map { bound ->
          sessions.orderBy(GEOHASH_FIELD).startAt(bound.startHash).endAt(bound.endHash).get()
        }
    return queries
        .flatMap { it.await().documents }
        .distinctBy { it.id }
        .mapNotNull { it.toMapGame(center, now) }
        .sortedBy { it.distanceKm }
  }

  /**
   * The listing as a [MapGame], or null if it is malformed, has already started, or lies outside
   * the radius around [center]. The geohash ranges reach slightly past the circle, and Firestore
   * cannot combine them with a date range, so both are checked here.
   */
  private fun DocumentSnapshot.toMapGame(center: GeoLocation?, now: Instant): MapGame? {
    val point = get(COORDINATES_FIELD) as? GeoPoint ?: return null
    val start = (get(DATE_FIELD) as? Timestamp)?.toDate()?.toInstant() ?: return null
    if (start.isBefore(now)) return null
    val distanceKm = center?.let {
      GeoFireUtils.getDistanceBetween(GeoLocation(point.latitude, point.longitude), it) / 1000
    }
    if (distanceKm != null && distanceKm > RADIUS_KM) return null
    // Fractional seats round down; negative and NaN values are malformed.
    val seats =
        (get(AVAILABLE_SEATS_FIELD) as? Number)?.toDouble()?.takeIf {
          it >= 0 && it <= Int.MAX_VALUE
        } ?: return null
    return MapGame(
        id = id,
        latitude = point.latitude,
        longitude = point.longitude,
        title = text(TITLE_FIELD) ?: return null,
        // Blank when the Game Master has no name: the screens pick the text shown then.
        gameMasterName = get(GAME_MASTER_NAME_FIELD) as? String ?: return null,
        dateTime = LocalDateTime.ofInstant(start, zoneId),
        availableSeats = seats.toInt(),
        distanceKm = distanceKm,
        description = text(DESCRIPTION_FIELD).orEmpty(),
        placeName = text(PLACE_NAME_FIELD).orEmpty(),
    )
  }

  private fun DocumentSnapshot.text(field: String): String? =
      (get(field) as? String)?.takeIf { it.isNotBlank() }

  companion object {
    const val MAP_SESSIONS_COLLECTION = "map_sessions"
    const val GEOHASH_FIELD = "geohash"

    // The other fields of a listing, also written by PlannedSessionRepositoryFirestore.
    const val COORDINATES_FIELD = "coordinates"
    const val DATE_FIELD = "dateTime"
    const val TITLE_FIELD = "title"
    const val GAME_MASTER_NAME_FIELD = "gameMasterName"
    const val DESCRIPTION_FIELD = "description"
    const val AVAILABLE_SEATS_FIELD = "availableSeats"
    const val PLACE_NAME_FIELD = "placeName"

    /** Sessions further than this from the searched city or the user are not shown. */
    const val RADIUS_KM = 50.0
  }
}
