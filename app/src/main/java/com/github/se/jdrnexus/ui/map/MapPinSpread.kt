// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.map

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin

/**
 * Where each game's pin is drawn, by game id. Games saved at the same place (their coordinates
 * match once rounded to 5 decimals, about a metre, as when several groups typed the same city)
 * would hide each other's pins, so each of them is drawn on a small circle around that place
 * instead, [PIN_GAP_METRES] from its neighbours and in game id order, so that the pins keep their
 * positions across reloads. Every other game keeps its own coordinates. Only the pins move:
 * distances and details use the real coordinates.
 */
internal fun spreadPins(games: List<MapGameUiModel>): Map<String, MapCoordinates> =
    games
        .groupBy { it.coordinates.roundedToAboutAMetre() }
        .values
        .flatMap { group ->
          if (group.size == 1) listOf(group.single().let { it.id to it.coordinates })
          else {
            // Neighbours on a regular polygon are 2 r sin(π / n) apart.
            val radius = PIN_GAP_METRES / (2 * sin(PI / group.size))
            val place = group.minBy { it.id }.coordinates
            group
                .sortedBy { it.id }
                .mapIndexed { index, game ->
                  game.id to place.movedBy(radius, angle = 2 * PI * index / group.size)
                }
          }
        }
        .toMap()

/** These coordinates rounded to 5 decimals, about a metre. */
private fun MapCoordinates.roundedToAboutAMetre() =
    (latitude * 1e5).roundToLong() to (longitude * 1e5).roundToLong()

/** These coordinates moved [metres] in the direction [angle] (radians, 0 is north). */
private fun MapCoordinates.movedBy(metres: Double, angle: Double): MapCoordinates {
  val north = metres * cos(angle) / METRES_PER_DEGREE_LATITUDE
  val east = metres * sin(angle) / (METRES_PER_DEGREE_LATITUDE * cos(Math.toRadians(latitude)))
  return copy(latitude = latitude + north, longitude = longitude + east)
}

/**
 * Space between the pins of games at one place: about a pin's width at the zoom a selected game is
 * shown at.
 */
internal const val PIN_GAP_METRES = 50.0

/** Length of one degree of latitude, nearly the same everywhere. */
internal const val METRES_PER_DEGREE_LATITUDE = 111_320.0
