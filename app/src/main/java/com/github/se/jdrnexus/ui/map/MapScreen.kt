// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.se.jdrnexus.ui.map

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.group.MapJoinError
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.DialogFrame
import com.github.se.jdrnexus.ui.components.GameDetailsDialog
import com.github.se.jdrnexus.ui.components.NeedsConnectionHint
import com.github.se.jdrnexus.ui.components.OfflineBanner
import com.github.se.jdrnexus.ui.components.ScreenBottomBar
import com.github.se.jdrnexus.ui.components.appFieldColors
import com.github.se.jdrnexus.ui.help.HelpSheet
import com.github.se.jdrnexus.ui.help.HelpViewModel
import com.github.se.jdrnexus.ui.theme.LocalAppUiColors
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.MarkerComposable
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin

// ============ Screen ============

/** Label of this screen's tab in the shared [ScreenBottomBar]. */
private const val MAP_TAB = "Map"

/** Space between the screen edges and the panels floating over the map. */
private val OverlayInset = 12.dp

/** Part of its height the game card must be dragged down to close when released. */
private const val DISMISS_DRAG_FRACTION = 1f / 3

/** Downward speed, per second, above which a released game card closes however far it moved. */
private val DismissFlingVelocity = 1_000.dp

/** Fine and coarse location, so that the user may grant either precision. */
private val LOCATION_PERMISSIONS =
    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

/**
 * Shows nearby campaign sessions and forwards every map interaction to [mapVM].
 *
 * Loads the games once when first shown. The location-permission request lives here because it
 * needs an Activity result launcher, which a ViewModel cannot hold; its outcome is reported to
 * [MapVM.onLocationPermissionResult].
 *
 * @param helpViewModel decides when the Map help sheet is shown: by itself on the account's first
 *   visit, then when the search panel's help button is tapped.
 * @param onTabSelected receives the label of the bottom-bar tab the user pressed.
 */
@Composable
fun MapScreen(
    mapVM: MapVM,
    helpViewModel: HelpViewModel,
    modifier: Modifier = Modifier,
    onTabSelected: (String) -> Unit = {},
) {
  val uiState by mapVM.uiState.collectAsState()
  val isOnline by mapVM.isOnline.collectAsState()
  val helpState by helpViewModel.uiState.collectAsState()
  // Returns at once, without a dialog, when the permission is already granted. A dismissed dialog
  // returns no result, which counts as a denial.
  val locationPermissionLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
          results ->
        mapVM.onLocationPermissionResult(results.values.any { it })
      }
  val requestLocation = { locationPermissionLauncher.launch(LOCATION_PERMISSIONS) }

  // Height of the bottom overlay, kept clear on the map so Google's logo stays visible above it.
  val density = LocalDensity.current
  var bottomOverlayHeight by remember { mutableStateOf(0.dp) }

  LaunchedEffect(mapVM) { mapVM.loadNearbyGames() }

  Scaffold(
      modifier = modifier.testTag(C.Tag.map_screen),
      // Draws nothing while online, so the map keeps the status-bar inset of an empty top bar.
      topBar = { OfflineBanner(Modifier.statusBarsPadding()) },
      bottomBar = { ScreenBottomBar(selectedTab = MAP_TAB, onTabSelected = onTabSelected) },
  ) { innerPadding ->
    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      MapLayer(
          uiState = uiState,
          onSelectGame = mapVM::selectGame,
          onMapClick = { mapVM.selectGame(null) },
          bottomPadding = bottomOverlayHeight,
      )
      MapSearchBar(
          query = uiState.cityQuery,
          filters = uiState.filters,
          onQueryChange = mapVM::onCityQueryChange,
          onSearch = mapVM::searchCity,
          onFiltersChange = mapVM::onFiltersChange,
          filtersExpanded = uiState.filtersExpanded,
          onToggleFilters = { mapVM.onFiltersExpandedChange(!uiState.filtersExpanded) },
          onHelpClick = helpViewModel::onHelpClicked,
          modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(OverlayInset),
      )
      MapBottomOverlay(
          uiState = uiState,
          onRequestLocation = requestLocation,
          // Repeats the operation that failed, as described on MapStatus.canRetry.
          onRetry = { operation ->
            when (operation) {
              MapOperation.GAMES -> mapVM.loadNearbyGames()
              MapOperation.CITY_SEARCH -> mapVM.searchCity()
              MapOperation.DEVICE_LOCATION -> requestLocation()
            }
          },
          onViewGameDetails = { mapVM.onDetailsOpenChange(true) },
          onCloseGame = { mapVM.selectGame(null) },
          modifier =
              Modifier.align(Alignment.BottomCenter)
                  .fillMaxWidth()
                  .onSizeChanged { bottomOverlayHeight = with(density) { it.height.toDp() } }
                  .padding(OverlayInset),
      )
    }
  }

  uiState.selectedGame
      ?.takeIf { uiState.isDetailsOpen }
      ?.let { game ->
        val distance = game.distanceKm?.let { distanceText(it, uiState.searchedCity) }
        val placeLine =
            when {
              game.placeName.isNotBlank() && distance != null ->
                  stringResource(R.string.game_details_place_and_distance, game.placeName, distance)
              game.placeName.isNotBlank() -> game.placeName
              else -> distance
            }
        GameDetailsDialog(
            title = game.title,
            description = game.description,
            placeLine = placeLine,
            isMember = game.isOwnGroup,
            onDismiss = { mapVM.onDetailsOpenChange(false) },
            dismissEnabled = !uiState.join.isJoining,
            actions = {
              if (!game.isOwnGroup) {
                JoinSection(
                    game = game,
                    join = uiState.join,
                    canJoin = uiState.canJoinSelectedGame,
                    isOnline = isOnline,
                    onJoin = mapVM::joinSelectedGame,
                )
              }
            },
        )
      }

  uiState.join.joinedGame?.let { GroupJoinedDialog(game = it, onDismiss = mapVM::dismissJoined) }

  if (helpState.showHelp) {
    val helpPages = remember { mapHelpPages() }
    HelpSheet(pages = helpPages, onDismiss = helpViewModel::onHelpDismissed)
  }
}

/** Common look of the panels floating over the map: search bar, status banner and game card. */
@Composable
private fun MapPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    borderColor: Color = MaterialTheme.colorScheme.outline,
    content: @Composable () -> Unit,
) {
  Surface(
      modifier = modifier,
      shape = shape,
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
      border = BorderStroke(1.dp, borderColor),
      shadowElevation = 4.dp,
      content = content,
  )
}

// ============ Map layer ============

/** Camera shown before the ViewModel picks a target: the whole world. */
private val INITIAL_CAMERA = CameraPosition.fromLatLngZoom(LatLng(0.0, 0.0), 2f)

/**
 * Google map styled for the current theme, with a pin per game and the user's position, as in the
 * mockups (a searched city only moves the camera). Tapping a game pin selects that game; tapping
 * anywhere else on the map calls [onMapClick].
 *
 * The camera follows [MapUiState.camera]. The ViewModel moves it to a found city, the device
 * location or a selected game; until then, while the Map opens, it points at the visible session
 * that starts first, or stays on the world view when there is none.
 *
 * @param bottomPadding height covered by the bottom overlay: the map keeps Google's logo above it
 *   and centers the camera in the part left visible.
 */
@Composable
private fun MapLayer(
    uiState: MapUiState,
    onSelectGame: (String) -> Unit,
    onMapClick: () -> Unit,
    bottomPadding: Dp,
) {
  val isDarkTheme = LocalAppUiColors.current.isDarkTheme
  val context = LocalContext.current
  val cameraPositionState = rememberCameraPositionState { position = INITIAL_CAMERA }
  val mapProperties =
      remember(isDarkTheme) {
        val style = if (isDarkTheme) R.raw.map_style_dark else R.raw.map_style_light
        MapProperties(mapStyleOptions = MapStyleOptions.loadRawResourceStyle(context, style))
      }

  LaunchedEffect(uiState.camera) {
    uiState.camera?.let { camera ->
      cameraPositionState.position =
          CameraPosition.fromLatLngZoom(camera.target.toLatLng(), camera.zoom)
    }
  }

  GoogleMap(
      modifier = Modifier.fillMaxSize().testTag(C.Tag.map_google_map),
      cameraPositionState = cameraPositionState,
      properties = mapProperties,
      onMapClick = { onMapClick() },
      // The mockups have no zoom buttons; pinch-to-zoom still works.
      uiSettings = MapUiSettings(zoomControlsEnabled = false),
      contentPadding = PaddingValues(bottom = bottomPadding),
  ) {
    val pinPositions = remember(uiState.games) { spreadPins(uiState.games) }
    uiState.games.forEach { game ->
      // One stable marker and marker state per game, even when filters or a reload change the list.
      key(game.id) {
        val selected = game.id == uiState.selectedGameId
        // The pin is drawn once into a bitmap and redrawn only when these keys change.
        MarkerComposable(
            selected,
            game.isOwnGroup,
            isDarkTheme,
            state = rememberMarkerStateAt(pinPositions.getValue(game.id)),
            onClick = {
              onSelectGame(game.id)
              // Handled: the ViewModel moves the camera and the card shows the game, so the SDK's
              // default camera move and info window are skipped.
              true
            },
        ) {
          GamePin(selected = selected, isOwnGroup = game.isOwnGroup)
        }
      }
    }
    uiState.userLocation?.let { location ->
      // Anchored on the dot rather than on the "You" label below it.
      MarkerComposable(state = rememberMarkerStateAt(location), anchor = Offset(0.5f, 0.3f)) {
        UserLocationPin()
      }
    }
  }
}

/** Marker state recreated only when [coordinates] change. */
@Composable
private fun rememberMarkerStateAt(coordinates: MapCoordinates): MarkerState =
    remember(coordinates) { MarkerState(position = coordinates.toLatLng()) }

private fun MapCoordinates.toLatLng() = LatLng(latitude, longitude)

/**
 * Where each game's pin is drawn, by game id. Games saved at the same place (their coordinates
 * match to about a metre, as when several groups typed the same city) would hide each other's pins,
 * so each of them is drawn on a small circle around that place instead, [PIN_GAP_METRES] from its
 * neighbours and in game id order, so that the pins keep their positions across reloads. Every
 * other game keeps its own coordinates. Only the pins move: distances and details use the real
 * coordinates.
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
private const val PIN_GAP_METRES = 50.0

/** Length of one degree of latitude, nearly the same everywhere. */
private const val METRES_PER_DEGREE_LATITUDE = 111_320.0

/**
 * Accent-colored pin for a campaign session: larger and filled, with a halo, when [selected]. A
 * session of one of the user's groups ([isOwnGroup]) uses the secondary color instead of the
 * primary one, so members find it among the public listings.
 *
 * Internal because the Map help draws it too ([mapHelpPages]), and because Robolectric never draws
 * inside the Google map, so tests render it alone.
 */
@Composable
internal fun GamePin(selected: Boolean, isOwnGroup: Boolean = false) {
  val colors = MaterialTheme.colorScheme
  val accent = if (isOwnGroup) colors.secondary else colors.primary
  val onAccent = if (isOwnGroup) colors.onSecondary else colors.onPrimary
  Box(
      modifier =
          Modifier.testTag(if (isOwnGroup) C.Tag.map_own_game_pin else C.Tag.map_game_pin)
              .size(if (selected) 56.dp else 36.dp)
              .background(
                  if (selected) accent.copy(alpha = 0.2f) else Color.Transparent,
                  CircleShape,
              ),
      contentAlignment = Alignment.Center,
  ) {
    Box(
        modifier =
            Modifier.size(if (selected) 40.dp else 32.dp)
                .background(
                    if (selected) accent else colors.surfaceContainerLowest,
                    CircleShape,
                )
                .border(2.dp, accent, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
      Icon(
          Icons.Default.LocationOn,
          contentDescription = null,
          tint = if (selected) onAccent else accent,
          modifier = Modifier.size(if (selected) 22.dp else 18.dp),
      )
    }
  }
}

/**
 * Device-location dot with a translucent halo and a "You" label. Internal for the Map help and the
 * tests, as [GamePin].
 */
@Composable
internal fun UserLocationPin() {
  val colors = MaterialTheme.colorScheme
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Box(
        modifier =
            Modifier.size(48.dp).background(colors.onSurface.copy(alpha = 0.15f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
      Box(
          modifier =
              Modifier.size(16.dp)
                  .background(colors.onSurface, CircleShape)
                  .border(3.dp, colors.surfaceContainerLowest, CircleShape)
      )
    }
    MapPanel(shape = RoundedCornerShape(8.dp)) {
      Text(
          stringResource(R.string.map_you),
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          color = colors.onSurface,
          style = MaterialTheme.typography.labelSmall,
      )
    }
  }
}

// ============ Top overlay: search and filters ============

/**
 * Floating city search field, with a toggle revealing the game filters and the button opening the
 * Map help. Internal because the Map help draws it too ([mapHelpPages]).
 *
 * The search icon and the keyboard action hide the keyboard, so it does not cover the search
 * status, then always forward to [onSearch]: the ViewModel validates the query and reports a blank
 * one in its status. Filter edits go to [onFiltersChange], which applies them at once.
 *
 * @param filtersExpanded whether the filter controls are shown, from [MapUiState.filtersExpanded].
 * @param onToggleFilters shows or hides the filter controls.
 * @param onHelpClick opens the Map help, from [HelpViewModel.onHelpClicked].
 */
@Composable
internal fun MapSearchBar(
    query: String,
    filters: MapFilters,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onFiltersChange: (MapFilters) -> Unit,
    filtersExpanded: Boolean,
    onToggleFilters: () -> Unit,
    onHelpClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val keyboardController = LocalSoftwareKeyboardController.current
  // Hides the keyboard so the search status in MapBottomOverlay is not covered by it.
  val search = {
    keyboardController?.hide()
    onSearch()
  }

  MapPanel(modifier = modifier) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f).testTag(C.Tag.map_city_search_field),
            label = { Text(stringResource(R.string.map_search_city_label)) },
            leadingIcon = {
              IconButton(
                  onClick = search,
                  modifier = Modifier.testTag(C.Tag.map_city_search_button),
              ) {
                Icon(
                    Icons.Default.Search,
                    contentDescription = stringResource(R.string.map_search_city_description),
                    tint = colors.primary,
                )
              }
            },
            singleLine = true,
            keyboardOptions =
                KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Search,
                ),
            keyboardActions = KeyboardActions(onSearch = { search() }),
            colors =
                appFieldColors(
                    container = Color.Transparent,
                    border = Color.Transparent,
                    text = colors.onSurface,
                    cursor = colors.primary,
                    label = colors.onSurfaceVariant,
                ),
        )
        VerticalDivider(modifier = Modifier.height(32.dp), color = colors.outline)
        IconButton(
            onClick = onToggleFilters,
            modifier = Modifier.testTag(C.Tag.map_filters_toggle),
        ) {
          Icon(
              Icons.Default.Tune,
              contentDescription = stringResource(R.string.map_show_filters_description),
              tint = colors.primary,
          )
        }
        IconButton(onClick = onHelpClick, modifier = Modifier.testTag(C.Tag.help_button)) {
          Icon(
              Icons.AutoMirrored.Outlined.HelpOutline,
              contentDescription = stringResource(R.string.help_button_description),
              tint = colors.primary,
          )
        }
      }
      if (filtersExpanded) {
        MapFiltersPanel(
            filters = filters,
            onFiltersChange = onFiltersChange,
        )
      }
    }
  }
}

/** The open-seats switch; each flip applies to the visible games at once. */
@Composable
private fun MapFiltersPanel(
    filters: MapFilters,
    onFiltersChange: (MapFilters) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(stringResource(R.string.map_open_seats_only), color = colors.onSurface)
    Switch(
        checked = filters.onlyGamesWithAvailableSeats,
        onCheckedChange = { onFiltersChange(filters.copy(onlyGamesWithAvailableSeats = it)) },
        modifier = Modifier.testTag(C.Tag.map_available_seats_filter),
        colors =
            SwitchDefaults.colors(
                checkedThumbColor = colors.onPrimary,
                checkedTrackColor = colors.primary,
            ),
    )
  }
}

// ============ Bottom overlay: location, status and selected game ============

/**
 * Bottom of the map, from top to bottom: the device-location button, the loading/status banner when
 * there is one, and the card of the selected game when one is selected.
 *
 * @param onRetry receives the operation of the failed [MapStatus], so that it can be repeated.
 * @param onCloseGame called when the user closes the selected game's card.
 */
@Composable
private fun MapBottomOverlay(
    uiState: MapUiState,
    onRequestLocation: () -> Unit,
    onRetry: (MapOperation) -> Unit,
    onViewGameDetails: () -> Unit,
    onCloseGame: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    MapPanel(modifier = Modifier.align(Alignment.End), shape = CircleShape) {
      IconButton(
          onClick = onRequestLocation,
          modifier = Modifier.testTag(C.Tag.map_location_button),
      ) {
        Icon(
            Icons.Default.MyLocation,
            contentDescription = stringResource(R.string.map_use_device_location_description),
            tint = colors.primary,
        )
      }
    }
    if (uiState.isLoading || uiState.status != null) {
      MapStatusBanner(isLoading = uiState.isLoading, status = uiState.status, onRetry = onRetry)
    }
    uiState.selectedGame?.let { game ->
      // Each game gets its own card, so the closing animation of the previous one can't close it.
      key(game.id) {
        SelectedGameCard(
            game = game,
            searchedCity = uiState.searchedCity,
            onViewDetails = onViewGameDetails,
            onDismiss = onCloseGame,
        )
      }
    }
  }
}

/**
 * The distance [km] to a game, from the [searchedCity] when there is one, otherwise from the user:
 * the ViewModel measures distances from the searched city when there is one.
 */
@Composable
private fun distanceText(km: Double, searchedCity: MapCoordinates?): String =
    if (searchedCity == null) stringResource(R.string.map_distance_from_you, km)
    else
        stringResource(
            R.string.map_distance_from_place,
            km,
            searchedCity.label ?: stringResource(R.string.map_searched_city),
        )

/**
 * Loading indicator and/or status message. Errors and permission denials use the error color, an
 * empty result does not; a retry action is shown when [MapStatus.canRetry].
 */
@Composable
private fun MapStatusBanner(
    isLoading: Boolean,
    status: MapStatus?,
    onRetry: (MapOperation) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  MapPanel(modifier = Modifier.fillMaxWidth()) {
    Row(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      if (isLoading) {
        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = colors.primary)
      }
      status?.let {
        Text(
            stringResource(mapMessageRes(it.message)),
            modifier = Modifier.weight(1f).testTag(C.Tag.map_status_message),
            color =
                if (it.type == MapStatusType.EMPTY) colors.onSurfaceVariant
                else MaterialTheme.colorScheme.error,
        )
        if (it.canRetry) {
          TextButton(
              onClick = { onRetry(it.operation) },
              modifier = Modifier.testTag(C.Tag.map_retry),
          ) {
            Text(stringResource(R.string.map_retry), color = colors.primary)
          }
        }
      }
    }
  }
}

/**
 * Card of the selected [game], laid out as in the mockup: seats, title, game master, distance,
 * date, and a button opening the game's details. Internal because the Map help draws it too
 * ([mapHelpPages]).
 *
 * The card follows the finger when dragged down. Released past [DISMISS_DRAG_FRACTION] of its
 * height, or flung down faster than [DismissFlingVelocity], it slides out and calls [onDismiss];
 * otherwise it springs back. TalkBack users close it with the Dismiss action of its drag handle.
 *
 * @param searchedCity the city the distance is measured from, from [MapUiState.searchedCity]; null
 *   when it is measured from the user.
 * @param onDismiss called when the user closes the card.
 */
@Composable
internal fun SelectedGameCard(
    game: MapGameUiModel,
    searchedCity: MapCoordinates?,
    onViewDetails: () -> Unit,
    onDismiss: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val density = LocalDensity.current
  val dismissLabel = stringResource(R.string.map_close_game_card)
  // How far the card is dragged down, in px.
  var dragOffset by remember { mutableFloatStateOf(0f) }
  var cardHeight by remember { mutableIntStateOf(0) }
  val dragState = rememberDraggableState { delta ->
    dragOffset = (dragOffset + delta).coerceAtLeast(0f)
  }
  MapPanel(
      modifier =
          Modifier.fillMaxWidth()
              .onSizeChanged { cardHeight = it.height }
              .offset { IntOffset(0, dragOffset.roundToInt()) }
              .draggable(
                  state = dragState,
                  orientation = Orientation.Vertical,
                  onDragStopped = { velocity ->
                    val flungDown = velocity > with(density) { DismissFlingVelocity.toPx() }
                    val closing = flungDown || dragOffset > cardHeight * DISMISS_DRAG_FRACTION
                    // Slides the card out of sight, or back in place, as a drag: grabbing the card
                    // again cancels it, and a card caught while sliding out stays open.
                    dragState.drag {
                      animate(dragOffset, if (closing) cardHeight.toFloat() else 0f) { value, _ ->
                        dragBy(value - dragOffset)
                      }
                    }
                    if (closing) onDismiss()
                  },
              )
              .testTag(C.Tag.map_selected_game_card),
      borderColor = colors.primary.copy(alpha = 0.4f),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      // Drag handle: dragging the card down closes it. Its description makes TalkBack focus it,
      // so TalkBack users reach the Dismiss action from its actions menu.
      Box(
          modifier =
              Modifier.align(Alignment.CenterHorizontally)
                  .size(width = 32.dp, height = 4.dp)
                  .background(colors.outline, RoundedCornerShape(4.dp))
                  .semantics {
                    contentDescription = dismissLabel
                    dismiss(label = dismissLabel) {
                      onDismiss()
                      true
                    }
                  }
      )
      Spacer(Modifier.height(12.dp))
      Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
            stringResource(
                if (game.isOwnGroup) R.string.map_your_group else R.string.map_nearby_adventure
            ),
            color = if (game.isOwnGroup) colors.secondary else colors.primary,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier =
                if (game.isOwnGroup) Modifier.testTag(C.Tag.map_selected_game_own) else Modifier,
        )
        Text(
            pluralStringResource(
                R.plurals.map_seats_open,
                count = game.availableSeats,
                game.availableSeats,
            ),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
        )
      }
      // Serif title: intentional branding from the mockup.
      Text(
          text = game.title,
          color = colors.onSurface,
          style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif),
          modifier = Modifier.testTag(C.Tag.map_selected_game_title),
      )
      GameInfo(Icons.Default.Person, stringResource(R.string.map_game_master, game.gameMasterName))
      game.distanceKm?.let { km ->
        GameInfo(
            Icons.Default.LocationOn,
            distanceText(km, searchedCity),
            modifier = Modifier.padding(top = 8.dp).testTag(C.Tag.map_selected_game_distance),
        )
      }
      GameInfo(
          Icons.Default.CalendarToday,
          formatGameDate(game.dateTime),
          modifier = Modifier.padding(top = 8.dp),
      )
      Button(
          onClick = onViewDetails,
          modifier =
              Modifier.fillMaxWidth().padding(top = 12.dp).testTag(C.Tag.map_view_game_details),
          colors =
              ButtonDefaults.buttonColors(
                  containerColor = colors.primary,
                  contentColor = colors.onPrimary,
              ),
          shape = RoundedCornerShape(12.dp),
      ) {
        Text(stringResource(R.string.map_view_game_details))
        Spacer(Modifier.width(8.dp))
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
      }
    }
  }
}

/** One line of game information: a small accent icon followed by [text]. */
@Composable
private fun GameInfo(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
  val colors = MaterialTheme.colorScheme
  Row(
      modifier = modifier,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
    Text(text, color = colors.onSurface, style = MaterialTheme.typography.bodySmall)
  }
}

/** Formats a session date like "Saturday, Oct 10 · 7:00 PM". */
internal fun formatGameDate(dateTime: LocalDateTime, locale: Locale = Locale.getDefault()): String =
    dateTime.format(DateTimeFormatter.ofPattern("EEEE, MMM d · h:mm a", locale))

// ============ Details popups: joining and group joined ============

/**
 * The join part of the details popup of [game], for a group the user is not in: the question, the
 * Join button and, below it, why it is disabled or why the last join failed. The button is enabled
 * when [canJoin] ([MapUiState.canJoinSelectedGame], the cases [MapVM.joinSelectedGame] accepts) and
 * the device is online; without seats it says "No seats left". Internal because the Map help draws
 * it too ([mapHelpPages]).
 */
@Composable
internal fun JoinSection(
    game: MapGameUiModel,
    join: MapJoinUiState,
    canJoin: Boolean,
    isOnline: Boolean,
    onJoin: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val hasSeats = game.availableSeats > 0
  // A small caption just above the button, as in the mockup.
  Text(
      stringResource(R.string.game_details_join_question),
      color = colors.onSurfaceVariant,
      style = MaterialTheme.typography.bodySmall,
  )
  Button(
      onClick = onJoin,
      enabled = canJoin && isOnline,
      modifier = Modifier.fillMaxWidth().testTag(C.Tag.map_join_button),
      colors =
          ButtonDefaults.buttonColors(
              containerColor = colors.primary,
              contentColor = colors.onPrimary,
          ),
      shape = RoundedCornerShape(12.dp),
  ) {
    if (join.isJoining) {
      CircularProgressIndicator(
          modifier = Modifier.size(18.dp).testTag(C.Tag.map_join_progress),
          strokeWidth = 2.dp,
          color = LocalContentColor.current,
      )
      Spacer(Modifier.width(8.dp))
    }
    Text(stringResource(if (hasSeats) R.string.map_join_group else R.string.map_join_no_seats))
  }
  NeedsConnectionHint(isOnline = isOnline, tag = C.Tag.map_join_needs_connection)
  join.error?.let { error ->
    Text(
        stringResource(
            when (error) {
              MapJoinError.FULL -> R.string.map_join_error_full
              MapJoinError.UNAVAILABLE -> R.string.map_join_error_unavailable
              MapJoinError.NOT_SIGNED_IN,
              MapJoinError.NETWORK -> R.string.map_join_error_retry
            }
        ),
        color = colors.error,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.testTag(C.Tag.map_join_error),
    )
  }
}

/**
 * "Group joined" popup, shown after joining [game]'s group from the Map, on the same [DialogFrame]
 * as the other dialogs: it names the group and its Game Master and tells where to find the group.
 * "Back to map", the close button, back and a tap outside all call [onDismiss].
 */
@Composable
private fun GroupJoinedDialog(game: MapGameUiModel, onDismiss: () -> Unit) {
  val colors = MaterialTheme.colorScheme
  DialogFrame(
      title = stringResource(R.string.group_joined_title),
      tag = C.Tag.group_joined_dialog,
      closeTag = C.Tag.group_joined_close,
      renderAsWindow = true,
      onDismiss = onDismiss,
  ) {
    Text(
        stringResource(R.string.group_joined_message, game.title, game.gameMasterName),
        color = colors.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.testTag(C.Tag.group_joined_message),
    )
    Button(
        onClick = onDismiss,
        modifier = Modifier.fillMaxWidth().testTag(C.Tag.group_joined_back),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = colors.primary,
                contentColor = colors.onPrimary,
            ),
        shape = RoundedCornerShape(12.dp),
    ) {
      Text(stringResource(R.string.group_joined_back))
    }
  }
}
