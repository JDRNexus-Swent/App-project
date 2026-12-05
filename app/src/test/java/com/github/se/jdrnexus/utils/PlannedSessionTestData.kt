// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import com.github.se.jdrnexus.model.plannedSession.PlannedSession
import java.time.LocalDateTime

/** A valid session of [groupId]; tests change only the fields they care about. */
fun plannedSession(
    groupId: String,
    dateTime: LocalDateTime = LocalDateTime.of(2026, 12, 5, 20, 0),
    placeName: String = "Lausanne",
) =
    PlannedSession(
        groupId = groupId,
        dateTime = dateTime,
        placeName = placeName,
        latitude = 46.52,
        longitude = 6.63,
        gameSystem = "D&D 5e",
        freeSeats = 2,
        showOnMap = false,
    )
