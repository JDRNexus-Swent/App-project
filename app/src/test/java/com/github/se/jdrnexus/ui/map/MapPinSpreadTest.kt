// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.map

import java.time.LocalDateTime
import kotlin.math.cos
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapPinSpreadTest {

  @Test
  fun aLoneGameKeepsItsCoordinates() {
    assertEquals(mapOf("a" to LAUSANNE), spreadPins(listOf(game("a", LAUSANNE))))
  }

  @Test
  fun gamesAtDifferentPlacesKeepTheirCoordinates() {
    val games = listOf(game("a", LAUSANNE), game("b", GENEVA))

    assertEquals(mapOf("a" to LAUSANNE, "b" to GENEVA), spreadPins(games))
  }

  @Test fun twoGamesAtOnePlaceMoveApartAroundIt() = assertSpreadAroundLausanne(count = 2)

  @Test fun sixGamesAtOnePlaceMoveApartAroundIt() = assertSpreadAroundLausanne(count = 6)

  @Test
  fun gamesUnderAMetreApartCountAsOnePlace() {
    // About 0.1 m north of Lausanne: the same place for a pin.
    val nearby = LAUSANNE.copy(latitude = LAUSANNE.latitude + 0.000001)

    val positions = spreadPins(listOf(game("a", LAUSANNE), game("b", nearby)))

    assertTrue(
        metresBetween(positions.getValue("a"), positions.getValue("b")) >= PIN_GAP_METRES - 1
    )
  }

  @Test
  fun theSameGamesGetTheSamePositionsInAnyOrder() {
    val games = listOf(game("a", LAUSANNE), game("b", LAUSANNE), game("c", LAUSANNE))

    assertEquals(spreadPins(games), spreadPins(games.reversed()))
  }

  /**
   * Spreads [count] games saved at Lausanne and checks that every two pins are a pin apart, that
   * none is further than a pin from Lausanne, and that they stay centred on it.
   */
  private fun assertSpreadAroundLausanne(count: Int) {
    val positions = spreadPins((1..count).map { game("g$it", LAUSANNE) }).values.toList()

    assertEquals(count, positions.size)
    for (i in positions.indices) {
      assertTrue(metresBetween(positions[i], LAUSANNE) <= PIN_GAP_METRES + 1)
      for (j in i + 1 until positions.size) {
        assertTrue(metresBetween(positions[i], positions[j]) >= PIN_GAP_METRES - 1)
      }
    }
    assertEquals(LAUSANNE.latitude, positions.map { it.latitude }.average(), 1e-9)
    assertEquals(LAUSANNE.longitude, positions.map { it.longitude }.average(), 1e-9)
  }

  /** Distance in metres between two nearby points, flat-earth approximation. */
  private fun metresBetween(a: MapCoordinates, b: MapCoordinates): Double {
    val north = (a.latitude - b.latitude) * METRES_PER_DEGREE
    val east = (a.longitude - b.longitude) * METRES_PER_DEGREE * cos(Math.toRadians(a.latitude))
    return hypot(north, east)
  }

  private fun game(id: String, coordinates: MapCoordinates) =
      MapGameUiModel(
          id = id,
          coordinates = coordinates,
          title = "Session $id",
          gameMasterName = "Alex",
          dateTime = LocalDateTime.of(2027, 1, 9, 19, 0),
          availableSeats = 2,
      )

  private companion object {
    val LAUSANNE = MapCoordinates(46.519962, 6.633597)
    val GENEVA = MapCoordinates(46.204391, 6.143158)

    /** The space spreadPins leaves between neighbouring pins, about a pin's width at zoom 16. */
    const val PIN_GAP_METRES = 50.0

    /** Length of one degree of latitude. */
    const val METRES_PER_DEGREE = 111_320.0
  }
}
