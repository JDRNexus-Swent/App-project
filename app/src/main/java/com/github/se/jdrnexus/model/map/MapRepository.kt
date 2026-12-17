// Co-authored-by: OpenAI Codex
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.map

import java.io.IOException
import java.time.LocalDateTime

/** Why [MapLocationRepository.getDeviceLocation] could not return the device location. */
enum class DeviceLocationError {
  /** Every location provider (network and GPS) is turned off on the device. */
  PROVIDERS_DISABLED,
  /** At least one provider is on, but none returned a location in time. */
  NO_FIX,
}

/**
 * Thrown by [MapLocationRepository.getDeviceLocation] when it cannot return a location. It carries
 * no message: read [error] for the reason.
 */
class DeviceLocationException(val error: DeviceLocationError) : IOException()

/**
 * Thrown by [MapLocationRepository.searchCity] when the device has no address search service (some
 * phones and emulators), so no city can be found on it.
 */
class CitySearchUnavailableException : IOException()

/**
 * A campaign session's location and details needed by the map feature.
 *
 * @property gameMasterName The Game Master's name, as written in the listing; blank when they have
 *   none.
 * @property description The group's description, as copied into the public listing; "" when the
 *   listing has none.
 * @property placeName The name of the session's place, as written in the listing; "" when it has
 *   none.
 */
data class MapGame(
    val id: String,
    val latitude: Double,
    val longitude: Double,
    val title: String,
    val gameMasterName: String,
    val dateTime: LocalDateTime,
    val availableSeats: Int,
    val distanceKm: Double? = null,
    val description: String = "",
    val placeName: String = "",
)

/** A geographic point returned by city search or device location. */
data class MapLocation(
    val latitude: Double,
    val longitude: Double,
    val label: String? = null,
)

/** Supplies the campaign sessions to display around a map center. */
interface MapRepository {
  /**
   * Returns the sessions to show around [location], with their distance when [location] is given.
   * With a null [location] there is no center, so no distance is set. Failures are thrown to the
   * caller.
   */
  suspend fun loadGamesNear(location: MapLocation?): List<MapGame>
}

/** Resolves city queries and the device's current location. */
interface MapLocationRepository {
  /**
   * Returns the coordinates of the best match for the city [query], or null if none is found.
   * Throws a [CitySearchUnavailableException] when the device cannot search addresses at all.
   */
  suspend fun searchCity(query: String): MapLocation?

  /**
   * Returns the current device location. Throws a [DeviceLocationException] when there is none:
   * [DeviceLocationError.PROVIDERS_DISABLED] if every location provider is turned off, and
   * [DeviceLocationError.NO_FIX] if no enabled provider returns a location. A revoked location
   * permission surfaces as a `SecurityException`.
   */
  suspend fun getDeviceLocation(): MapLocation
}
