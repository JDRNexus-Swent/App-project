// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.ui.components.GameDetailsDialog
import com.github.se.jdrnexus.ui.help.HelpPage
import java.time.LocalDate

/**
 * Share of the window height the Map help pictures take: a quarter, as in the Campaigns help. The
 * same for every page, so the pictures keep one scale while the user swipes.
 */
private const val MAP_HELP_ILLUSTRATION_HEIGHT_FRACTION = 0.25f

/** Identifies the Map screen's help in a [com.github.se.jdrnexus.model.help.HelpSeenRepository]. */
internal const val MAP_HELP_TOPIC = "map"

/**
 * Pages of the Map screen's help, in the order [MapScreen] shows them: the pins, the search panel,
 * the selected game's card, then joining a group from the game's details.
 *
 * Each illustration is drawn with the Map's own composables filled with an example game, so the
 * help shows exactly what the user sees. The "Group joined" popup opens its own window, so its page
 * only describes it.
 */
fun mapHelpPages(): List<HelpPage> =
    listOf(
        HelpPage(
            title = R.string.map_help_pins_title,
            body = R.string.map_help_pins_body,
            illustration = { ExamplePins() },
            illustrationMaxHeightFraction = MAP_HELP_ILLUSTRATION_HEIGHT_FRACTION,
        ),
        HelpPage(
            title = R.string.map_help_search_title,
            body = R.string.map_help_search_body,
            illustration = { ExampleSearchBar() },
            illustrationMaxHeightFraction = MAP_HELP_ILLUSTRATION_HEIGHT_FRACTION,
        ),
        HelpPage(
            title = R.string.map_help_card_title,
            body = R.string.map_help_card_body,
            illustration = {
              SelectedGameCard(
                  exampleGame(),
                  searchedCity = null,
                  onViewDetails = {},
                  onDismiss = {},
              )
            },
            illustrationMaxHeightFraction = MAP_HELP_ILLUSTRATION_HEIGHT_FRACTION,
        ),
        HelpPage(
            title = R.string.map_help_join_title,
            body = R.string.map_help_join_body,
            illustration = { ExampleJoinDetails() },
            illustrationMaxHeightFraction = MAP_HELP_ILLUSTRATION_HEIGHT_FRACTION,
        ),
    )

/** A public listing's pin, one of the user's groups' pins, a selected pin and the "You" dot. */
@Composable
private fun ExamplePins() {
  Row(
      horizontalArrangement = Arrangement.spacedBy(16.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    GamePin(selected = false)
    GamePin(selected = false, isOwnGroup = true)
    GamePin(selected = true)
    UserLocationPin()
  }
}

/**
 * The search panel with an example city typed in, its filters open and the open-seats switch on.
 */
@Composable
private fun ExampleSearchBar() {
  MapSearchBar(
      query = stringResource(R.string.map_help_example_city),
      filters = MapFilters(onlyGamesWithAvailableSeats = true),
      onQueryChange = {},
      onSearch = {},
      onFiltersChange = {},
      filtersExpanded = true,
      onToggleFilters = {},
      onHelpClick = {},
  )
}

/** The details popup of the example game, drawn in place, with its Join button. */
@Composable
private fun ExampleJoinDetails() {
  val game = exampleGame()
  GameDetailsDialog(
      title = game.title,
      description = game.description,
      placeLine = null,
      isMember = false,
      onDismiss = {},
      actions = {
        JoinSection(
            game = game,
            join = MapJoinUiState(),
            canJoin = true,
            isOnline = true,
            onJoin = {},
        )
      },
      renderAsWindow = false,
  )
}

/** Open seats of the example game, so its card reads "2 seats open". */
private const val EXAMPLE_AVAILABLE_SEATS = 2

/** Distance to the example game, in kilometres. */
private const val EXAMPLE_DISTANCE_KM = 3.5

/** Hour of the example session: an evening game. */
private const val EXAMPLE_SESSION_HOUR = 19

/**
 * A public game a week from today, so the pictures never show a past date. The callbacks of the
 * composables showing it do nothing: the help draws them as inert pictures.
 */
@Composable
private fun exampleGame() =
    MapGameUiModel(
        id = "example-game",
        coordinates = MapCoordinates(latitude = 46.5197, longitude = 6.6323),
        title = stringResource(R.string.campaign_help_example_name),
        gameMasterName = stringResource(R.string.map_help_example_game_master),
        dateTime = LocalDate.now().plusWeeks(1).atTime(EXAMPLE_SESSION_HOUR, 0),
        availableSeats = EXAMPLE_AVAILABLE_SEATS,
        distanceKm = EXAMPLE_DISTANCE_KM,
        description = stringResource(R.string.map_help_example_description),
    )
