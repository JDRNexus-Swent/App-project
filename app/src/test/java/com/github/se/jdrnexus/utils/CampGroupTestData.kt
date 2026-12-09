// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import com.github.se.jdrnexus.model.group.CampaignGroup

/** The name of [campGroup] number [number], such as "Camp 07". */
fun campName(number: Int) = "Camp %02d".format(number)

/** Group number [number]: id "g[number]", named [campName], run and joined by "user-1". */
fun campGroup(number: Int) =
    CampaignGroup(
        id = "g$number",
        name = campName(number),
        gameMasterId = "user-1",
        participantIds = listOf("user-1"),
    )

/** Twelve groups, "Camp 01" to "Camp 12", enough to scroll a list. */
val twelveCampGroups = (1..12).map(::campGroup)
