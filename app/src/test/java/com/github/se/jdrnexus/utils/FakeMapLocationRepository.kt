// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import com.github.se.jdrnexus.model.map.MapLocation
import com.github.se.jdrnexus.model.map.MapLocationRepository
import kotlinx.coroutines.CompletableDeferred

/**
 * In-memory [MapLocationRepository] shared by the Map and session planning tests. [searchCity]
 * returns [city] (or waits for [cityResponse]) and records each query in [searchQueries]; set
 * [cityFailure] or [deviceLocationFailure] to make a call throw.
 */
class FakeMapLocationRepository(
    private val city: MapLocation? = null,
    private val deviceLocation: MapLocation = MapLocation(0.0, 0.0),
    var deviceLocationFailure: Exception? = null,
    var cityFailure: Exception? = null,
    var cityResponse: CompletableDeferred<MapLocation?>? = null,
    val deviceResponse: CompletableDeferred<MapLocation>? = null,
) : MapLocationRepository {
  val searchQueries = mutableListOf<String>()
  var deviceLocationRequests = 0

  override suspend fun searchCity(query: String): MapLocation? {
    searchQueries += query
    cityFailure?.let { throw it }
    return cityResponse?.await() ?: city
  }

  override suspend fun getDeviceLocation(): MapLocation {
    deviceLocationRequests += 1
    deviceLocationFailure?.let { throw it }
    return deviceResponse?.await() ?: deviceLocation
  }
}
