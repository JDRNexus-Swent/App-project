// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import com.github.se.jdrnexus.model.map.MapGame
import com.github.se.jdrnexus.model.map.MapLocation
import com.github.se.jdrnexus.model.map.MapRepository
import kotlinx.coroutines.CompletableDeferred

/**
 * In-memory [MapRepository] shared by the Map and Home tests. [loadGamesNear] records its argument
 * in [requestedLocations], then throws [failure] if set, otherwise returns the games of [response]
 * (waiting for it) or [games].
 *
 * Unlike the Firestore repository it applies no radius and no ordering: it returns [games] as
 * given, so a test feeds it only what the real repository could return.
 */
class FakeMapRepository(
    private val games: List<MapGame> = emptyList(),
    var failure: Exception? = null,
    var response: CompletableDeferred<List<MapGame>>? = null,
) : MapRepository {
  val requestedLocations = mutableListOf<MapLocation?>()

  override suspend fun loadGamesNear(location: MapLocation?): List<MapGame> {
    requestedLocations += location
    failure?.let { throw it }
    return response?.await() ?: games
  }
}
