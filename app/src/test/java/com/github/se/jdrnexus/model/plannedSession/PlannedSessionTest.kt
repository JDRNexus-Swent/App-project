// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.plannedSession

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannedSessionTest {

  private val valid =
      PlannedSession(
          groupId = "group-1",
          dateTime = LocalDateTime.of(2026, 12, 5, 20, 0),
          placeName = "Lausanne",
          latitude = 46.52,
          longitude = 6.63,
          gameSystem = "D&D 5e",
          freeSeats = 0,
          showOnMap = true,
      )

  private fun assertInvalid(session: PlannedSession) {
    val error = session.validate().exceptionOrNull()
    assertEquals(
        PlannedSessionError.INVALID_SESSION,
        (error as PlannedSessionException).error,
    )
  }

  @Test
  fun aCompleteSessionWithAFullTableIsValid() {
    assertTrue(valid.validate().isSuccess)
  }

  @Test
  fun blankTextFieldsAreInvalid() {
    assertInvalid(valid.copy(groupId = " "))
    assertInvalid(valid.copy(placeName = ""))
    assertInvalid(valid.copy(gameSystem = "  "))
  }

  @Test
  fun negativeSeatsAreInvalid() {
    assertInvalid(valid.copy(freeSeats = -1))
  }

  @Test
  fun coordinatesOffTheGlobeAreInvalid() {
    assertInvalid(valid.copy(latitude = 90.1))
    assertInvalid(valid.copy(latitude = -90.1))
    assertInvalid(valid.copy(longitude = 180.1))
    assertInvalid(valid.copy(longitude = -180.1))
  }

  @Test
  fun aGameSystemIsValidUpToTheMaximumLength() {
    assertTrue(
        valid.copy(gameSystem = "g".repeat(PlannedSession.MAX_TEXT_LENGTH)).validate().isSuccess
    )
    assertInvalid(valid.copy(gameSystem = "g".repeat(PlannedSession.MAX_TEXT_LENGTH + 1)))
  }

  @Test
  fun aPlaceNameIsValidUpToTheMaximumLength() {
    assertTrue(
        valid.copy(placeName = "p".repeat(PlannedSession.MAX_PLACE_LENGTH)).validate().isSuccess
    )
    assertInvalid(valid.copy(placeName = "p".repeat(PlannedSession.MAX_PLACE_LENGTH + 1)))
  }

  @Test
  fun coordinatesOnTheEdgesAreValid() {
    assertTrue(valid.copy(latitude = 90.0, longitude = -180.0).validate().isSuccess)
  }
}
