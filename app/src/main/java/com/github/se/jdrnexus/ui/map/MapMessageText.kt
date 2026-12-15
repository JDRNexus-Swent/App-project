// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.map

import androidx.annotation.StringRes
import com.github.se.jdrnexus.R

/** The string resource holding the banner wording of [message]; every [MapMessage] has one. */
@StringRes
internal fun mapMessageRes(message: MapMessage): Int =
    when (message) {
      MapMessage.CITY_NAME_REQUIRED -> R.string.map_message_city_name_required
      MapMessage.CITY_NOT_FOUND -> R.string.map_message_city_not_found
      MapMessage.NO_GAMES -> R.string.map_message_no_games
      MapMessage.NO_GAMES_MATCH_FILTERS -> R.string.map_message_no_games_match_filters
      MapMessage.PERMISSION_DENIED -> R.string.map_message_permission_denied
      MapMessage.CITY_SEARCH_FAILED -> R.string.map_message_city_search_failed
      MapMessage.CITY_SEARCH_UNAVAILABLE -> R.string.map_message_city_search_unavailable
      MapMessage.GAMES_LOAD_FAILED -> R.string.map_message_games_load_failed
      MapMessage.DEVICE_LOCATION_FAILED -> R.string.map_message_device_location_failed
      MapMessage.LOCATION_PROVIDERS_DISABLED -> R.string.map_message_location_providers_disabled
      MapMessage.LOCATION_UNAVAILABLE -> R.string.map_message_location_unavailable
    }
