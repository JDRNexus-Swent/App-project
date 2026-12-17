// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.sessions

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TimePickerDialogDefaults
import androidx.compose.material3.TimePickerDisplayMode
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.map.MapLocation
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.AppTopBar
import com.github.se.jdrnexus.ui.components.DiscardChangesDialog
import com.github.se.jdrnexus.ui.components.DiscardDialogTags
import com.github.se.jdrnexus.ui.components.NeedsConnectionHint
import com.github.se.jdrnexus.ui.components.ScreenBottomBar
import com.github.se.jdrnexus.ui.components.hasLocationPermission
import com.github.se.jdrnexus.ui.map.GamePin
import com.github.se.jdrnexus.ui.map.rememberMapProperties
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.rememberCameraPositionState
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.abs

// ============ Screen entry ============

/**
 * Screen where a group's Game Master plans, edits or cancels its next session.
 *
 * It renders [PlanSessionVM.uiState] and forwards every action to [viewModel]; the form, the open
 * dialog and the errors all live in [viewModel], so they survive a rotation. System back, the top
 * bar's back button and the tabs call [PlanSessionVM.requestLeave], which asks before dropping
 * changes and does nothing while a save or a cancel runs, so the form is not lost mid-request. Once
 * [PlanSessionUiState.isDone] is set, [onDone] closes the screen; once
 * [PlanSessionUiState.isDiscarded] is set, the screen leaves as soon as it is resumed.
 *
 * @param onBack called to leave without a tab.
 * @param onTabSelected receives the tab the Game Master leaves to; the Campaigns tab is selected.
 */
@Composable
fun PlanSessionScreen(
    viewModel: PlanSessionVM,
    onBack: () -> Unit,
    onDone: () -> Unit,
    onTabSelected: (String) -> Unit,
) {
  val state by viewModel.uiState.collectAsState()
  val isOnline by viewModel.isOnline.collectAsState()
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  LaunchedEffect(state.isDone) { if (state.isDone) onDone() }
  // The navigation ignores a request made during a transition: leave once the screen is resumed.
  LaunchedEffect(lifecycle, state.isDiscarded) {
    if (!state.isDiscarded) return@LaunchedEffect
    val tab = state.leaveTab
    lifecycle.withResumed { if (tab == null) onBack() else onTabSelected(tab) }
  }
  BackHandler { viewModel.requestLeave() }

  Scaffold(
      topBar = {
        val title =
            if (state.hasExistingSession) R.string.plan_session_title_edit
            else R.string.plan_session_title_plan
        AppTopBar(stringResource(title), onBack = { viewModel.requestLeave() })
      },
      bottomBar = {
        // Like back, the tabs wait for the request: Home and Campaigns would pop this screen.
        ScreenBottomBar(
            selectedTab = "Campaigns",
            onTabSelected = { viewModel.requestLeave(it) },
            enabled = !state.isSaving,
        )
      },
  ) { padding ->
    Box(Modifier.fillMaxSize().padding(padding)) {
      when {
        state.isLoading ->
            CircularProgressIndicator(
                Modifier.align(Alignment.Center).testTag(C.Tag.plan_session_loading)
            )
        state.requestError == PlanSessionRequestError.LOAD_FAILED ->
            LoadError(onRetry = viewModel::retryLoad, modifier = Modifier.align(Alignment.Center))
        else -> PlanSessionForm(state = state, isOnline = isOnline, viewModel = viewModel)
      }
    }
  }
  PlanSessionDialogs(state = state, viewModel = viewModel)
}

// ============ Content ============

/**
 * The form: date and time, place, free seats and the "Show on the map" switch, each with its field
 * error, then the request error, Save and, for a planned session, "Cancel session". Every control
 * is disabled while a request runs; "Pick on map", Save and Cancel also need [isOnline].
 */
@Composable
private fun PlanSessionForm(
    state: PlanSessionUiState,
    isOnline: Boolean,
    viewModel: PlanSessionVM,
) {
  val enabled = !state.isSaving
  val canSend = enabled && isOnline
  Column(
      modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    val dateError =
        state.fieldErrors.firstOrNull {
          it == PlanSessionFieldError.DATE_MISSING || it == PlanSessionFieldError.DATE_IN_PAST
        }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      PickerField(
          label = stringResource(R.string.plan_session_date_label),
          value =
              state.date?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)).orEmpty(),
          error = dateError,
          enabled = enabled,
          onClick = { viewModel.openDialog(PlanSessionDialog.DATE) },
          modifier = Modifier.weight(1f).testTag(C.Tag.plan_session_date),
      )
      PickerField(
          label = stringResource(R.string.plan_session_time_label),
          value =
              state.time?.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)).orEmpty(),
          error = PlanSessionFieldError.TIME_MISSING.takeIf { it in state.fieldErrors },
          enabled = enabled,
          onClick = { viewModel.openDialog(PlanSessionDialog.TIME) },
          modifier = Modifier.weight(1f).testTag(C.Tag.plan_session_time),
      )
    }
    FormTextField(
        label = stringResource(R.string.plan_session_place_label),
        value = state.placeName,
        onValueChange = viewModel::onPlaceNameChange,
        error =
            state.fieldErrors.firstOrNull {
              it == PlanSessionFieldError.PLACE_BLANK ||
                  it == PlanSessionFieldError.PLACE_NOT_FOUND ||
                  it == PlanSessionFieldError.PLACE_SEARCH_UNAVAILABLE
            },
        enabled = enabled,
        tag = C.Tag.plan_session_place,
    )
    PlaceOnMapRow(
        isPicked = state.pickedLocation != null,
        hasName = state.placeName.isNotBlank(),
        enabled = canSend,
        onPick = { viewModel.openLocationPicker(it) },
    )
    FormTextField(
        label = stringResource(R.string.plan_session_seats_label),
        value = state.freeSeats?.toString().orEmpty(),
        onValueChange = viewModel::onFreeSeatsChange,
        error = PlanSessionFieldError.SEATS_MISSING.takeIf { it in state.fieldErrors },
        enabled = enabled,
        tag = C.Tag.plan_session_seats,
        keyboardType = KeyboardType.Number,
    )
    // The whole row is the switch, so TalkBack reads the label with it and the label reacts to a
    // tap.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier.toggleable(
                    value = state.showOnMap,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = viewModel::onShowOnMapChange,
                )
                .testTag(C.Tag.plan_session_show_on_map),
    ) {
      Column(Modifier.weight(1f)) {
        Text(
            stringResource(R.string.plan_session_show_on_map),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            stringResource(R.string.plan_session_show_on_map_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Switch(checked = state.showOnMap, onCheckedChange = null, enabled = enabled)
    }
    // Offline, the hint under the buttons already says the connection is missing.
    state.requestError
        ?.takeUnless { it == PlanSessionRequestError.NEEDS_CONNECTION && !isOnline }
        ?.let { error ->
          Text(
              stringResource(error.messageId()),
              color = MaterialTheme.colorScheme.error,
              modifier = Modifier.testTag(C.Tag.plan_session_error),
          )
        }
    Button(
        onClick = viewModel::save,
        enabled = canSend,
        modifier = Modifier.fillMaxWidth().testTag(C.Tag.plan_session_save),
    ) {
      if (state.isSaving) {
        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
      } else {
        Text(stringResource(R.string.plan_session_save))
      }
    }
    if (state.hasExistingSession) {
      OutlinedButton(
          onClick = { viewModel.openDialog(PlanSessionDialog.CANCEL_CONFIRMATION) },
          enabled = canSend,
          colors =
              ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.fillMaxWidth().testTag(C.Tag.plan_session_cancel),
      ) {
        Text(stringResource(R.string.plan_session_cancel))
      }
    }
    NeedsConnectionHint(isOnline = isOnline, tag = C.Tag.plan_session_needs_connection)
  }
}

/**
 * "Placed on the map" when the session's place has a point ([isPicked]), and the button that opens
 * the map picker: [onPick] gets whether the location permission is already granted. Without a place
 * name ([hasName]) the button is disabled and a hint asks for the name first.
 */
@Composable
private fun PlaceOnMapRow(
    isPicked: Boolean,
    hasName: Boolean,
    enabled: Boolean,
    onPick: (Boolean) -> Unit,
) {
  val context = LocalContext.current
  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.weight(1f),
    ) {
      if (isPicked) {
        Icon(
            Icons.Default.LocationOn,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            stringResource(R.string.plan_session_place_picked),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag(C.Tag.plan_session_place_picked),
        )
      } else if (!hasName) {
        Text(
            stringResource(R.string.plan_session_pick_needs_name),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag(C.Tag.plan_session_pick_needs_name),
        )
      }
    }
    TextButton(
        onClick = { onPick(context.hasLocationPermission()) },
        enabled = enabled && hasName,
        modifier = Modifier.testTag(C.Tag.plan_session_pick_on_map),
    ) {
      Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(18.dp))
      Text(
          stringResource(
              if (isPicked) R.string.plan_session_change_on_map
              else R.string.plan_session_pick_on_map
          ),
          modifier = Modifier.padding(start = 8.dp),
      )
    }
  }
}

/**
 * A read-only field showing a picked [value], which opens its picker when tapped. A read-only text
 * field keeps its text readable by accessibility services, but its own click action only takes
 * focus: a touch is read from its [MutableInteractionSource], and TalkBack's click, which sends no
 * touch, gets its own click action.
 */
@Composable
private fun PickerField(
    label: String,
    value: String,
    error: PlanSessionFieldError?,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val interactions = remember { MutableInteractionSource() }
  val currentOnClick by rememberUpdatedState(onClick)
  LaunchedEffect(interactions) {
    interactions.interactions.collect { if (it is PressInteraction.Release) currentOnClick() }
  }
  OutlinedTextField(
      value = value,
      onValueChange = {},
      readOnly = true,
      enabled = enabled,
      singleLine = true,
      label = { Text(label) },
      isError = error != null,
      supportingText = error?.let { { Text(stringResource(it.messageId())) } },
      interactionSource = interactions,
      modifier =
          modifier.semantics {
            onClick {
              if (enabled) currentOnClick()
              enabled
            }
          },
  )
}

/** A single-line text field of the form, with its field [error] shown under it. */
@Composable
private fun FormTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    error: PlanSessionFieldError?,
    enabled: Boolean,
    tag: String,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
  OutlinedTextField(
      value = value,
      onValueChange = onValueChange,
      enabled = enabled,
      singleLine = true,
      label = { Text(label) },
      isError = error != null,
      supportingText = error?.let { { Text(stringResource(it.messageId())) } },
      // Compose applies the capitalization to text keyboards only, not to the number one.
      keyboardOptions =
          KeyboardOptions(
              capitalization = KeyboardCapitalization.Sentences,
              keyboardType = keyboardType,
          ),
      modifier = Modifier.fillMaxWidth().testTag(tag),
  )
}

/** Shown instead of the form when the group's session could not be read. */
@Composable
private fun LoadError(onRetry: () -> Unit, modifier: Modifier = Modifier) {
  Column(
      modifier = modifier.padding(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
        stringResource(R.string.plan_session_error_load_failed),
        color = MaterialTheme.colorScheme.error,
    )
    Button(onClick = onRetry, modifier = Modifier.testTag(C.Tag.plan_session_retry)) {
      Text(stringResource(R.string.plan_session_retry))
    }
  }
}

// ============ Dialogs ============

/**
 * The dialog named by [PlanSessionUiState.openDialog]: the date picker, the time picker, the cancel
 * confirmation or the discard confirmation. Dismissing any of them calls
 * [PlanSessionVM.closeDialog].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlanSessionDialogs(state: PlanSessionUiState, viewModel: PlanSessionVM) {
  when (state.openDialog) {
    PlanSessionDialog.DATE -> {
      // The picker works in UTC milliseconds at midnight, whatever the phone's time zone.
      val today = LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
      val pickerState =
          rememberDatePickerState(
              initialSelectedDateMillis =
                  state.date?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
              selectableDates =
                  object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= today
                  },
          )
      DatePickerDialog(
          onDismissRequest = viewModel::closeDialog,
          confirmButton = {
            TextButton(
                onClick = {
                  val millis = pickerState.selectedDateMillis
                  if (millis == null) viewModel.closeDialog()
                  else
                      viewModel.onDateChange(
                          Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                      )
                }
            ) {
              Text(stringResource(R.string.plan_session_dialog_ok))
            }
          },
          dismissButton = {
            TextButton(onClick = viewModel::closeDialog) {
              Text(stringResource(R.string.plan_session_dialog_dismiss))
            }
          },
      ) {
        DatePicker(state = pickerState)
      }
    }
    PlanSessionDialog.TIME -> {
      val initial = state.time ?: DEFAULT_TIME
      val pickerState =
          rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute)
      TimePickerDialog(
          onDismissRequest = viewModel::closeDialog,
          title = { TimePickerDialogDefaults.Title(displayMode = TimePickerDisplayMode.Picker) },
          confirmButton = {
            TextButton(
                onClick = {
                  viewModel.onTimeChange(LocalTime.of(pickerState.hour, pickerState.minute))
                }
            ) {
              Text(stringResource(R.string.plan_session_dialog_ok))
            }
          },
          dismissButton = {
            TextButton(onClick = viewModel::closeDialog) {
              Text(stringResource(R.string.plan_session_dialog_dismiss))
            }
          },
      ) {
        TimePicker(state = pickerState)
      }
    }
    PlanSessionDialog.LOCATION -> PlaceOnMapPicker(state = state, viewModel = viewModel)
    PlanSessionDialog.CANCEL_CONFIRMATION ->
        AlertDialog(
            onDismissRequest = viewModel::closeDialog,
            title = { Text(stringResource(R.string.plan_session_cancel_title)) },
            text = { Text(stringResource(R.string.plan_session_cancel_body)) },
            confirmButton = {
              TextButton(
                  onClick = viewModel::cancelSession,
                  modifier = Modifier.testTag(C.Tag.plan_session_confirm_cancel),
              ) {
                Text(
                    stringResource(R.string.plan_session_cancel_confirm),
                    color = MaterialTheme.colorScheme.error,
                )
              }
            },
            dismissButton = {
              TextButton(onClick = viewModel::closeDialog) {
                Text(stringResource(R.string.plan_session_cancel_keep))
              }
            },
        )
    PlanSessionDialog.DISCARD_CHANGES ->
        DiscardChangesDialog(
            body = stringResource(R.string.plan_session_discard_body),
            tags =
                DiscardDialogTags(
                    dialog = C.Tag.plan_session_discard_dialog,
                    confirm = C.Tag.plan_session_discard_confirm,
                    cancel = C.Tag.plan_session_discard_cancel,
                ),
            onConfirm = viewModel::discard,
            onDismiss = viewModel::closeDialog,
        )
    null -> Unit
  }
}

/** The time the time picker starts on when none is picked yet. */
private val DEFAULT_TIME: LocalTime = LocalTime.of(20, 0)

// ============ Map picker ============

/** Switzerland as a whole: where the picker opens with no point and no device location. */
private val PICKER_DEFAULT_CAMERA = CameraPosition.fromLatLngZoom(LatLng(46.8, 8.2), 7f)

/** Zoom of the picker on a known point: close enough to place the pin on a street. */
private const val PICKER_PLACE_ZOOM = 15f

/**
 * Whether the picker still shows [PICKER_DEFAULT_CAMERA]. Loosely compared: once the map has
 * loaded, Google writes its own camera position back, which can differ by a rounding error. A map
 * the Game Master moved is further away. Internal for the tests: Robolectric never moves the map.
 */
internal fun CameraPosition.isOnTheDefaultView(): Boolean =
    abs(zoom - PICKER_DEFAULT_CAMERA.zoom) < 0.1f &&
        abs(target.latitude - PICKER_DEFAULT_CAMERA.target.latitude) < 0.01 &&
        abs(target.longitude - PICKER_DEFAULT_CAMERA.target.longitude) < 0.01

/**
 * Full-screen map with a pin fixed at its centre: the Game Master drags the map (or taps a point to
 * move there) until the pin is on the place, then "Use this place" calls
 * [PlanSessionVM.onLocationPicked] with the centre. Cancel, the back arrow and system back call
 * [PlanSessionVM.closeDialog] and keep the previous place.
 *
 * Opens on [PlanSessionUiState.pickedLocation], else on Switzerland; when
 * [PlanSessionUiState.deviceLocation] arrives and the map is still on Switzerland (the Game Master
 * has not moved it, also after a rotation), it moves there once.
 */
@Composable
private fun PlaceOnMapPicker(state: PlanSessionUiState, viewModel: PlanSessionVM) {
  val cameraPositionState = rememberCameraPositionState {
    position =
        state.pickedLocation?.let {
          CameraPosition.fromLatLngZoom(LatLng(it.latitude, it.longitude), PICKER_PLACE_ZOOM)
        } ?: PICKER_DEFAULT_CAMERA
  }
  LaunchedEffect(state.deviceLocation) {
    val device = state.deviceLocation ?: return@LaunchedEffect
    if (cameraPositionState.position.isOnTheDefaultView()) {
      cameraPositionState.position =
          CameraPosition.fromLatLngZoom(
              LatLng(device.latitude, device.longitude),
              PICKER_PLACE_ZOOM,
          )
    }
  }
  Dialog(
      onDismissRequest = { viewModel.closeDialog() },
      properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Scaffold(
        modifier = Modifier.testTag(C.Tag.plan_session_picker),
        topBar = {
          AppTopBar(
              stringResource(R.string.plan_session_picker_title),
              onBack = viewModel::closeDialog,
          )
        },
        bottomBar = {
          Row(
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
          ) {
            OutlinedButton(
                onClick = viewModel::closeDialog,
                modifier = Modifier.weight(1f).testTag(C.Tag.plan_session_picker_cancel),
            ) {
              Text(stringResource(R.string.plan_session_dialog_dismiss))
            }
            Button(
                onClick = {
                  val centre = cameraPositionState.position.target
                  viewModel.onLocationPicked(MapLocation(centre.latitude, centre.longitude))
                },
                modifier = Modifier.weight(1f).testTag(C.Tag.plan_session_picker_confirm),
            ) {
              Text(stringResource(R.string.plan_session_picker_confirm))
            }
          }
        },
    ) { padding ->
      Box(Modifier.fillMaxSize().padding(padding)) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            properties = rememberMapProperties(),
            uiSettings = MapUiSettings(zoomControlsEnabled = false),
            onMapClick = {
              cameraPositionState.position =
                  CameraPosition.fromLatLngZoom(it, cameraPositionState.position.zoom)
            },
        )
        Box(Modifier.align(Alignment.Center).testTag(C.Tag.plan_session_picker_pin)) {
          GamePin(selected = true)
        }
        Text(
            stringResource(R.string.plan_session_picker_hint),
            style = MaterialTheme.typography.bodyMedium,
            modifier =
                Modifier.align(Alignment.TopCenter)
                    .padding(16.dp)
                    .background(
                        MaterialTheme.colorScheme.surfaceContainerLowest,
                        RoundedCornerShape(12.dp),
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
        )
      }
    }
  }
}

/** The text shown under the field with this error. */
private fun PlanSessionFieldError.messageId(): Int =
    when (this) {
      PlanSessionFieldError.DATE_MISSING -> R.string.plan_session_error_date_missing
      PlanSessionFieldError.TIME_MISSING -> R.string.plan_session_error_time_missing
      PlanSessionFieldError.DATE_IN_PAST -> R.string.plan_session_error_date_in_past
      PlanSessionFieldError.PLACE_BLANK -> R.string.plan_session_error_place_blank
      PlanSessionFieldError.PLACE_NOT_FOUND -> R.string.plan_session_error_place_not_found
      PlanSessionFieldError.PLACE_SEARCH_UNAVAILABLE ->
          R.string.plan_session_error_place_search_unavailable
      PlanSessionFieldError.SEATS_MISSING -> R.string.plan_session_error_seats_missing
    }

/** The text shown above Save for this error. */
private fun PlanSessionRequestError.messageId(): Int =
    when (this) {
      PlanSessionRequestError.LOAD_FAILED -> R.string.plan_session_error_load_failed
      PlanSessionRequestError.PLACE_SEARCH_FAILED -> R.string.plan_session_error_place_search_failed
      PlanSessionRequestError.PERMISSION_DENIED -> R.string.plan_session_error_permission_denied
      PlanSessionRequestError.NEEDS_CONNECTION -> R.string.plan_session_error_needs_connection
      PlanSessionRequestError.SAVE_FAILED -> R.string.plan_session_error_save_failed
      PlanSessionRequestError.CANCEL_FAILED -> R.string.plan_session_error_cancel_failed
    }
