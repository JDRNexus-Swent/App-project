// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.dice

// import androidx.compose.ui.tooling.preview.Preview
// import com.github.se.jdrnexus.ui.theme.SampleAppTheme
import android.content.Context
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.dice.DiceRollResult
import com.github.se.jdrnexus.model.dice.DiceType
import com.github.se.jdrnexus.model.dice.MAX_DICE_COUNT
import com.github.se.jdrnexus.model.dice.MIN_DICE_COUNT
import com.github.se.jdrnexus.model.dice.RollMode
import com.github.se.jdrnexus.model.dice.totalRange
import com.github.se.jdrnexus.model.sensor.AccelerometerShakeDetector
import com.github.se.jdrnexus.model.sensor.ShakeDetector
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.AppTopBar
import com.github.se.jdrnexus.ui.components.DivideWithDiamonds
import com.github.se.jdrnexus.ui.components.MAX_LANDSCAPE_CONTENT_WIDTH
import com.github.se.jdrnexus.ui.components.OfflineBanner
import com.github.se.jdrnexus.ui.components.useLandscapeLayout
import com.github.se.jdrnexus.ui.theme.LocalAppUiColors
import dev.romainguy.kotlin.math.Quaternion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private data class DiceThemeColors(
    val backgroundColor: Color,
    val cardColor: Color,
    val cardBorder: Color,
    val panelColor: Color,
    val panelBorder: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val accentColor: Color,
    val dieText: Color,
    val selectedDiceBackground: Color,
    val rollGradient: List<Color>,
    val rollBorder: Color,
    val rollText: Color,
    val errorBackground: Color,
    val errorText: Color,
    val fumbleGlow: Color,
)

/** Maps the roles used by this screen onto the app's [MaterialTheme] color scheme. */
@Composable
private fun diceThemeColors(): DiceThemeColors {
  val scheme = MaterialTheme.colorScheme
  return DiceThemeColors(
      backgroundColor = scheme.background,
      cardColor = scheme.surface,
      cardBorder = scheme.outline,
      panelColor = scheme.background,
      panelBorder = scheme.outline,
      primaryText = scheme.onSecondary,
      secondaryText = scheme.tertiary,
      accentColor = scheme.primary,
      dieText = LocalAppUiColors.current.dieText,
      selectedDiceBackground = scheme.primary.copy(alpha = 0.15f),
      rollGradient = listOf(scheme.primary, lerp(scheme.primary, scheme.secondary, 0.5f)),
      rollBorder = scheme.secondary,
      rollText = scheme.onPrimary,
      errorBackground = scheme.errorContainer,
      errorText = scheme.onErrorContainer,
      fumbleGlow = scheme.error,
  )
}

/**
 * How long the die tumbles before revealing the result. Internal so tests wait for the same
 * duration as the screen.
 */
internal const val ROLL_ANIMATION_MILLIS = 1400L

/** How long the landed die bounces and glows once the result is shown. Purely decorative. */
internal const val LANDING_ANIMATION_MILLIS = 450

/**
 * Offline dice roller: lets the user pick a die, adjust the modifier and roll, without saving the
 * result anywhere. All the dice logic lives in [diceViewModel]; without a group id it keeps every
 * roll local and never touches the repository. This screen only renders its state and forwards user
 * intents.
 *
 * Shaking the phone rolls too, through [shakeDetector], unless the user turns "Shake to roll" off.
 * The toggle is hidden on devices without an accelerometer, where only the Roll button remains.
 *
 * @param diceViewModel The ViewModel handling dice selection, modifiers and rolls.
 * @param shakeDetector Source of shakes; the real accelerometer by default, a fake in tests.
 * @param onClose Called when the user closes the dice roller.
 * @param dieView Draws the die; the 3D die by default ([LocalDieView]), a flat one in tests.
 */
@Composable
fun DiceOfflineScreen(
    diceViewModel: DiceViewModel,
    shakeDetector: ShakeDetector = rememberAccelerometerShakeDetector(),
    onClose: () -> Unit = {},
    dieView: DieView = LocalDieView.current,
) {
  val uiState by diceViewModel.uiState.collectAsState()
  var shakeEnabled by rememberSaveable { mutableStateOf(true) }
  if (shakeDetector.isAvailable && shakeEnabled) {
    RollOnShake(shakeDetector = shakeDetector, diceViewModel = diceViewModel)
  }
  DiceOfflineContent(
      uiState = uiState,
      diceViewModel = diceViewModel,
      onClose = onClose,
      shakeToggle =
          if (shakeDetector.isAvailable) {
            ShakeToggleState(
                shakeEnabled = shakeEnabled,
                onShakeEnabledChange = { shakeEnabled = it },
            )
          } else {
            null
          },
      dieView = dieView,
  )
}

/** The real accelerometer detector, kept across recompositions. */
@Composable
private fun rememberAccelerometerShakeDetector(): ShakeDetector {
  val context = LocalContext.current.applicationContext
  return remember(context) { AccelerometerShakeDetector(context) }
}

/**
 * Forwards every shake from [shakeDetector] to [DiceInterfaceVM.rollDice], exactly as the Roll
 * button does; the ViewModel ignores it while a roll is animating. It only listens while the screen
 * is resumed: pausing the app or leaving the screen stops the collection, which unregisters the
 * sensor.
 */
@Composable
private fun RollOnShake(shakeDetector: ShakeDetector, diceViewModel: DiceInterfaceVM) {
  val lifecycleOwner = LocalLifecycleOwner.current
  LaunchedEffect(shakeDetector, diceViewModel, lifecycleOwner) {
    lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      shakeDetector.shakes.collect { diceViewModel.rollDice() }
    }
  }
}

/** State of the "Shake to roll" toggle; a null one in [DiceOfflineContent] hides it. */
internal class ShakeToggleState(
    val shakeEnabled: Boolean,
    val onShakeEnabledChange: (Boolean) -> Unit,
)

/**
 * Stateless body of [DiceOfflineScreen], split out so previews and tests can render it with a fixed
 * [uiState] and no Firebase.
 *
 * [firstRollSeed] picks how the die tumbles on its first roll, each later roll using the next seed.
 * Random by default, so every session looks different; tests pass a fixed one. [dieView] draws the
 * die: the 3D one by default, a flat one in tests, where 3D cannot render.
 */
@Composable
internal fun DiceOfflineContent(
    uiState: DiceUiState,
    diceViewModel: DiceInterfaceVM,
    onClose: () -> Unit,
    shakeToggle: ShakeToggleState? = null,
    firstRollSeed: Int = remember { Random.nextInt() },
    dieView: DieView = ThreeDDieView,
) {
  val colors = diceThemeColors()

  BoxWithConstraints(
      modifier =
          Modifier.fillMaxSize()
              .background(colors.backgroundColor)
              // Keep controls clear of system navigation while the background draws edge-to-edge.
              .windowInsetsPadding(WindowInsets.navigationBars)
              .testTag(C.Tag.dice_offline_screen),
  ) {
    val dimens = DiceDimens(screenHeight = maxHeight)
    val isLandscape = useLandscapeLayout(maxWidth, maxHeight)
    Surface(
        modifier =
            Modifier.fillMaxSize()
                .padding(horizontal = dimens.scaled(16.dp), vertical = dimens.scaled(24.dp)),
        shape = RoundedCornerShape(24.dp),
        color = colors.cardColor,
        border = BorderStroke(1.dp, colors.cardBorder),
    ) {
      if (isLandscape) {
        // Landscape has no AppTopBar, so the offline banner sits at the top of the card instead.
        Column {
          OfflineBanner()
          DiceLandscapeBody(
              uiState = uiState,
              diceViewModel = diceViewModel,
              colors = colors,
              dimens = dimens,
              onClose = onClose,
              shakeToggle = shakeToggle,
              firstRollSeed = firstRollSeed,
              dieView = dieView,
          )
        }
      } else {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
          val contentPadding = dimens.scaled(16.dp)
          DieFillingColumn(
              viewportHeight = maxHeight - contentPadding * 2,
              modifier =
                  Modifier.fillMaxSize()
                      .verticalScroll(rememberScrollState())
                      .padding(contentPadding),
              top = {
                DiceHeader(uiState = uiState, colors = colors, onClose = onClose)
                Spacer(Modifier.height(dimens.scaled(16.dp)))
              },
              die = {
                DieImage(
                    uiState = uiState,
                    colors = colors,
                    firstRollSeed = firstRollSeed,
                    dieView = dieView,
                    onRollAnimationFinished = diceViewModel::onRollAnimationFinished,
                )
              },
          ) {
            DieResultText(uiState = uiState, colors = colors)

            Spacer(Modifier.height(dimens.scaled(24.dp)))
            DiceControls(
                uiState = uiState,
                diceViewModel = diceViewModel,
                colors = colors,
                dimens = dimens,
                shakeToggle = shakeToggle,
            )
          }
        }
      }
    }
  }
}

/** Share of the landscape card's content width given to the die panel. */
private const val LANDSCAPE_DIE_WIDTH_FRACTION = 1f / 3f

/** Space between the die panel and the controls panel, as a share of the card's content width. */
private const val LANDSCAPE_PANEL_GAP_FRACTION = 0.03f

/**
 * Landscape body of the dice card: the die and its result in the left third, and on the right the
 * title, close button, dice count, modifier, dice selector, roll mode and roll button, so a short,
 * wide screen keeps a big die and every control without scrolling.
 */
@Composable
private fun DiceLandscapeBody(
    uiState: DiceUiState,
    diceViewModel: DiceInterfaceVM,
    colors: DiceThemeColors,
    dimens: DiceDimens,
    onClose: () -> Unit,
    shakeToggle: ShakeToggleState?,
    firstRollSeed: Int,
    dieView: DieView,
) {
  // Panel widths and the gap are fractions of the card rather than fixed dp, so the die keeps the
  // same share of the screen on every phone. The gap comes out of the controls panel, so the die
  // panel is exactly a third. Past MAX_LANDSCAPE_CONTENT_WIDTH (tablets) the panels stop growing
  // and are centered, so the controls are not stretched.
  Box(
      modifier = Modifier.fillMaxSize().padding(dimens.scaled(16.dp)),
      contentAlignment = Alignment.Center,
  ) {
    BoxWithConstraints(
        modifier = Modifier.widthIn(max = MAX_LANDSCAPE_CONTENT_WIDTH).fillMaxSize()
    ) {
      val diePanelWidth = maxWidth * LANDSCAPE_DIE_WIDTH_FRACTION
      Row(
          modifier = Modifier.fillMaxSize(),
          horizontalArrangement = Arrangement.spacedBy(maxWidth * LANDSCAPE_PANEL_GAP_FRACTION),
      ) {
        // The result sits under the die, which takes the rest of the panel: square, so it is as big
        // as the panel allows in both directions.
        Column(
            modifier = Modifier.width(diePanelWidth).fillMaxHeight(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Box(Modifier.weight(1f, fill = false).aspectRatio(1f)) {
            DieImage(
                uiState = uiState,
                colors = colors,
                firstRollSeed = firstRollSeed,
                dieView = dieView,
                onRollAnimationFinished = diceViewModel::onRollAnimationFinished,
            )
          }
          DieResultText(uiState = uiState, colors = colors)
        }

        DiceLandscapeControlsPanel(
            uiState = uiState,
            diceViewModel = diceViewModel,
            colors = colors,
            dimens = dimens,
            onClose = onClose,
            shakeToggle = shakeToggle,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
      }
    }
  }
}

/**
 * Right panel of [DiceLandscapeBody]: title, close button and [DiceControls], centered vertically.
 */
@Composable
private fun DiceLandscapeControlsPanel(
    uiState: DiceUiState,
    diceViewModel: DiceInterfaceVM,
    colors: DiceThemeColors,
    dimens: DiceDimens,
    onClose: () -> Unit,
    shakeToggle: ShakeToggleState?,
    modifier: Modifier,
) {
  BoxWithConstraints(modifier = modifier) {
    // At least as tall as the panel so the content is centered in it; it only scrolls when it
    // cannot fit, e.g. with a very large system font.
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier =
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
    ) {
      Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        // Same width as the close button, so the title stays centered over the controls.
        Spacer(Modifier.width(MIN_TOUCH_TARGET))
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
              text = stringResource(R.string.dice_title),
              color = colors.primaryText,
              fontFamily = FontFamily.Serif,
              fontWeight = FontWeight.SemiBold,
              fontSize = 30.sp,
          )
          Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            SelectedDieText(uiState = uiState, colors = colors)
            RangePill(uiState = uiState, colors = colors)
          }
        }
        IconButton(onClick = onClose, modifier = Modifier.testTag(C.Tag.dice_offline_close)) {
          Icon(
              Icons.Filled.Close,
              contentDescription = stringResource(R.string.common_close),
              tint = colors.secondaryText,
          )
        }
      }

      Spacer(Modifier.height(dimens.scaled(20.dp)))
      DiceControls(
          uiState = uiState,
          diceViewModel = diceViewModel,
          colors = colors,
          dimens = dimens,
          shakeToggle = shakeToggle,
          compact = true,
      )
    }
  }
}

/**
 * Dice count and modifier, dice selector, roll mode, error banner, "Shake to roll" toggle and roll
 * button, shared by both orientations. They are disabled while a roll is in progress, and the dice
 * count also with advantage or disadvantage, which roll a single die. A null [shakeToggle] hides
 * the toggle. [compact] saves height in landscape: the six dice stay on one row and the roll modes
 * lose their padding.
 */
@Composable
private fun DiceControls(
    uiState: DiceUiState,
    diceViewModel: DiceInterfaceVM,
    colors: DiceThemeColors,
    dimens: DiceDimens,
    shakeToggle: ShakeToggleState?,
    compact: Boolean = false,
) {
  val controlsEnabled = !uiState.isRolling
  val countEnabled = controlsEnabled && uiState.rollMode == RollMode.NORMAL
  // Side by side when the width allows it, one above the other on narrow screens.
  FlowRow(
      horizontalArrangement =
          Arrangement.spacedBy(dimens.scaled(24.dp), Alignment.CenterHorizontally),
      verticalArrangement = Arrangement.spacedBy(dimens.scaled(12.dp)),
      modifier = Modifier.fillMaxWidth(),
  ) {
    StepperControl(
        valueText = uiState.diceCount.toString(),
        label = stringResource(R.string.dice_count_label),
        canDecrease = countEnabled && uiState.diceCount > MIN_DICE_COUNT,
        canIncrease = countEnabled && uiState.diceCount < MAX_DICE_COUNT,
        colors = colors,
        tags =
            StepperTags(
                value = C.Tag.dice_offline_count_value,
                decrease = C.Tag.dice_offline_count_decrease,
                increase = C.Tag.dice_offline_count_increase,
            ),
        decreaseDescription = stringResource(R.string.dice_count_decrease),
        increaseDescription = stringResource(R.string.dice_count_increase),
        onChange = diceViewModel::increaseDiceCount,
    )
    StepperControl(
        valueText = formatModifier(uiState.modifier),
        label = stringResource(R.string.dice_modifier_label),
        canDecrease = controlsEnabled,
        canIncrease = controlsEnabled,
        colors = colors,
        tags =
            StepperTags(
                value = C.Tag.dice_offline_modifier_value,
                decrease = C.Tag.dice_offline_modifier_decrease,
                increase = C.Tag.dice_offline_modifier_increase,
            ),
        decreaseDescription = stringResource(R.string.dice_modifier_decrease),
        increaseDescription = stringResource(R.string.dice_modifier_increase),
        onChange = diceViewModel::increaseModifier,
    )
  }

  Spacer(Modifier.height(dimens.scaled(20.dp)))
  DiceSelector(
      selected = uiState.selectedDice,
      enabled = controlsEnabled,
      colors = colors,
      dimens = dimens,
      oneRow = compact,
      onSelect = diceViewModel::selectDice,
  )

  Spacer(Modifier.height(dimens.scaled(if (compact) 8.dp else 12.dp)))
  RollModeSelector(
      selected = uiState.rollMode,
      enabled = controlsEnabled,
      colors = colors,
      padding = if (compact) 0.dp else dimens.scaled(6.dp),
      gap = dimens.scaled(8.dp),
      onSelect = diceViewModel::selectRollMode,
  )

  uiState.syncError?.let { message ->
    Spacer(Modifier.height(dimens.scaled(16.dp)))
    ErrorBanner(message = message.text(), colors = colors, onDismiss = diceViewModel::dismissError)
  }

  shakeToggle?.let {
    Spacer(Modifier.height(dimens.scaled(12.dp)))
    ShakeToRollToggle(state = it, colors = colors)
  }

  Spacer(Modifier.height(dimens.scaled(20.dp)))
  RollButton(
      label = rollButtonLabel(uiState),
      enabled = controlsEnabled,
      colors = colors,
      dimens = dimens,
      onClick = diceViewModel::rollDice,
  )
}

/** Height of the phone the screen was designed on; its spacing is defined for this height. */
private val REFERENCE_SCREEN_HEIGHT = 917.dp

/** Smallest fraction of the designed spacing kept on short screens. */
private const val MIN_SCALE = 0.5f

/** Material's minimum size for anything the user taps. */
private val MIN_TOUCH_TARGET = 48.dp

/**
 * Spacing of the dice screen, scaled from the reference design to the [screenHeight] so short
 * phones keep every control on screen. Text stays in sp so it follows the user's font size, and
 * touch targets never shrink below [MIN_TOUCH_TARGET].
 */
private class DiceDimens(screenHeight: Dp) {
  private val scale = (screenHeight / REFERENCE_SCREEN_HEIGHT).coerceIn(MIN_SCALE, 1f)

  /** [designed] spacing as it should be on this screen. */
  fun scaled(designed: Dp): Dp = designed * scale

  /** [designed] size of a tappable element, never below [MIN_TOUCH_TARGET]. */
  fun touchTarget(designed: Dp): Dp = scaled(designed).coerceAtLeast(MIN_TOUCH_TARGET)
}

/**
 * Stacks [top], the die and [bottom] vertically, all centered horizontally. The die gets whatever
 * height the [viewportHeight] has left once [top] and [bottom] are laid out, so the controls stay
 * on screen on short phones. It never gets narrower than [MIN_DIE_HEIGHT_FRACTION] of the viewport
 * nor wider than [MAX_DIE_WIDTH_FRACTION] of the screen; if the controls still do not fit, the
 * caller's scroll takes over.
 */
@Composable
private fun DieFillingColumn(
    viewportHeight: Dp,
    modifier: Modifier = Modifier,
    top: @Composable ColumnScope.() -> Unit,
    die: @Composable () -> Unit,
    bottom: @Composable ColumnScope.() -> Unit,
) {
  Layout(
      content = {
        Column(horizontalAlignment = Alignment.CenterHorizontally, content = top)
        Box { die() }
        Column(horizontalAlignment = Alignment.CenterHorizontally, content = bottom)
      },
      modifier = modifier,
  ) { measurables, constraints ->
    val width = constraints.maxWidth
    val loose = Constraints(maxWidth = width)
    val topPlaceable = measurables[0].measure(loose)
    val bottomPlaceable = measurables[2].measure(loose)
    val viewport = viewportHeight.roundToPx()
    val maxDieSize = (width * MAX_DIE_WIDTH_FRACTION).roundToInt()
    val minDieSize = min((viewport * MIN_DIE_HEIGHT_FRACTION).roundToInt(), maxDieSize)
    val dieSize =
        (viewport - topPlaceable.height - bottomPlaceable.height).coerceIn(minDieSize, maxDieSize)
    val diePlaceable = measurables[1].measure(Constraints.fixed(dieSize, dieSize))

    val height = topPlaceable.height + dieSize + bottomPlaceable.height
    layout(width, height) {
      var y = 0
      listOf(topPlaceable, diePlaceable, bottomPlaceable).forEach {
        it.place((width - it.width) / 2, y)
        y += it.height
      }
    }
  }
}

/** Shared top bar with the back action, decorative divider, and the selected die with its range. */
@Composable
private fun DiceHeader(uiState: DiceUiState, colors: DiceThemeColors, onClose: () -> Unit) {
  AppTopBar(
      title = stringResource(R.string.dice_title),
      onBack = onClose,
      backTestTag = C.Tag.dice_offline_close,
  )

  DivideWithDiamonds(color = colors.accentColor)
  Spacer(Modifier.height(12.dp))
  SelectedDieText(uiState = uiState, colors = colors)

  Spacer(Modifier.height(8.dp))
  RangePill(uiState = uiState, colors = colors)
}

/** Name of the selected die, e.g. "D20". */
@Composable
private fun SelectedDieText(uiState: DiceUiState, colors: DiceThemeColors) {
  Text(
      text = uiState.selectedDice.name,
      color = colors.accentColor,
      fontFamily = FontFamily.Serif,
      fontSize = 18.sp,
      modifier = Modifier.testTag(C.Tag.dice_offline_selected_type),
  )
}

/** Lowest and highest possible totals of the selected dice with the current modifier. */
@Composable
private fun RangePill(uiState: DiceUiState, colors: DiceThemeColors) {
  val range = uiState.selectedDice.totalRange(uiState.diceCount, uiState.modifier)
  Surface(
      shape = RoundedCornerShape(6.dp),
      color = colors.panelColor,
      border = BorderStroke(1.dp, colors.panelBorder),
  ) {
    Text(
        text = stringResource(R.string.dice_range, range.first, range.last),
        color = colors.primaryText,
        fontSize = 12.sp,
        modifier =
            Modifier.padding(horizontal = 10.dp, vertical = 4.dp).testTag(C.Tag.dice_offline_range),
    )
  }
}

/** The die never takes more than this fraction of the content width. */
private const val MAX_DIE_WIDTH_FRACTION = 0.78f

/** The die never shrinks below this fraction of the viewport height. */
private const val MIN_DIE_HEIGHT_FRACTION = 0.15f

/**
 * Where the blank front face sits in a die image, as fractions of the image size, and how tall the
 * number engraved on it should be.
 */
private data class DieFace(
    @param:DrawableRes val image: Int,
    val centerX: Float,
    val centerY: Float,
    val textHeight: Float,
)

private fun dieFace(diceType: DiceType): DieFace =
    when (diceType) {
      DiceType.D4 -> DieFace(R.drawable.dice_d4, 0.50f, 0.63f, 0.22f)
      DiceType.D6 -> DieFace(R.drawable.dice_d6, 0.45f, 0.55f, 0.30f)
      DiceType.D8 -> DieFace(R.drawable.dice_d8, 0.50f, 0.43f, 0.20f)
      DiceType.D10 -> DieFace(R.drawable.dice_d10, 0.50f, 0.55f, 0.20f)
      DiceType.D12 -> DieFace(R.drawable.dice_d12, 0.48f, 0.48f, 0.22f)
      DiceType.D20 -> DieFace(R.drawable.dice_d20, 0.50f, 0.50f, 0.18f)
    }

/** Result of the current roll if it was made with the selected die, null otherwise. */
private fun DiceUiState.displayedResult(): DiceRollResult? = currentResult?.takeIf {
  it.diceType == selectedDice
}

/** Opacity of the glow behind a landed die at its brightest, for an ordinary roll. */
private const val LANDING_GLOW_ALPHA = 0.35f

/** Opacity of the glow behind a landed die at its brightest, for the highest or lowest face. */
private const val CRITICAL_GLOW_ALPHA = 0.8f

/** Radius of the landing glow when it appears and when it has faded, as fractions of the die. */
private const val GLOW_START_RADIUS = 0.35f
private const val GLOW_END_RADIUS = 0.7f

/** Value of the system "animator duration scale" when the user turned animations off. */
private const val ANIMATIONS_OFF_SCALE = 0f

/** Animator duration scale assumed when the setting has never been written. */
private const val DEFAULT_ANIMATOR_SCALE = 1f

/** Whether the user turned off animations in the system settings ("Remove animations"). */
private fun animationsDisabled(context: Context): Boolean =
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        DEFAULT_ANIMATOR_SCALE,
    ) == ANIMATIONS_OFF_SCALE

/**
 * The die at one moment, as a [DieView] draws it. [rotation] and [lift] (a height, as a fraction of
 * the die's size) change on every frame of a roll: reading them while drawing, rather than while
 * composing, keeps the screen from recomposing at every frame.
 */
class DieViewState
internal constructor(
    val diceType: DiceType,
    /** Whether the die is tumbling: its value must not show yet. */
    val isRolling: Boolean,
    /** Value the die shows once landed, or null before its first roll. */
    val shownValue: Int?,
    val rotation: () -> Quaternion,
    val lift: () -> Float,
)

/**
 * Draws the die. The app uses [ThreeDDieView]; tests use [FlatDieView]. Public because
 * [DiceOfflineScreen], which is public, takes one.
 */
typealias DieView = @Composable (DieViewState) -> Unit

/** The 3D die, tumbling and landing on its result. */
internal val ThreeDDieView: DieView = { state ->
  Die3D(
      diceType = state.diceType,
      rotation = state.rotation,
      lift = state.lift,
      modifier = Modifier.fillMaxSize(),
  )
}

/**
 * A still picture of the die with its value written on its front face. Tests use it because the 3D
 * engine cannot render under Robolectric; it follows the same roll timing as the 3D die.
 */
internal val FlatDieView: DieView = { state -> FlatDie(state) }

/**
 * The [DieView] a [DiceOfflineScreen] uses when none is passed: the 3D die. Tests that reach the
 * screen through the whole app, and so cannot pass one, provide [FlatDieView] here instead.
 */
internal val LocalDieView = staticCompositionLocalOf { ThreeDDieView }

/**
 * The big die, filling the size it is given, drawn by [dieView]; with several dice it shows the
 * first one, with advantage or disadvantage the kept one. When a roll starts
 * ([DiceUiState.isRolling]), the die tumbles for [ROLL_ANIMATION_MILLIS] from where it rests to the
 * rolled value; only then is [onRollAnimationFinished] called and the result shown, with a short
 * bounce and glow. With system animations off, it turns to the result at once.
 *
 * [firstRollSeed] picks the tumble of the first roll, each later roll using the next seed.
 */
@Composable
private fun DieImage(
    uiState: DiceUiState,
    colors: DiceThemeColors,
    firstRollSeed: Int,
    dieView: DieView,
    onRollAnimationFinished: () -> Unit,
) {
  val diceType = uiState.selectedDice
  val result = uiState.displayedResult()
  val context = LocalContext.current
  // How the die rests between rolls: on its last result, or on its highest face before any roll.
  var restingRotation by
      remember(diceType) {
        mutableStateOf(landingRotation(diceType, result?.featuredDieValue ?: diceType.maxValue))
      }
  // The tumble being played, or null when the die rests.
  var motion by remember { mutableStateOf<RollMotion?>(null) }
  val progress = remember { Animatable(0f) }
  // Moves the tumble's seed on at every roll, so two rolls never tumble the same way.
  var landedRolls by remember { mutableIntStateOf(0) }
  // Counts animated landings: each one plays the bounce, and none plays it when the die is merely
  // shown, e.g. after a rotation of the screen.
  var bounces by remember { mutableIntStateOf(0) }
  val landing = remember { Animatable(1f) }

  LaunchedEffect(uiState.isRolling) {
    if (!uiState.isRolling) return@LaunchedEffect
    val target = result?.let { landingRotation(diceType, it.featuredDieValue) } ?: restingRotation
    // Read at every roll, so changing the setting applies to the next roll.
    val animated = !animationsDisabled(context)
    if (animated) {
      motion = RollMotion(from = restingRotation, to = target, seed = firstRollSeed + landedRolls)
      progress.snapTo(0f)
      // Linear here: RollMotion applies the die's deceleration itself.
      progress.animateTo(1f, tween(ROLL_ANIMATION_MILLIS.toInt(), easing = LinearEasing))
    }
    restingRotation = target
    motion = null
    landedRolls++
    if (animated) bounces++
    onRollAnimationFinished()
  }
  // Separate from the roll, which is cancelled as soon as the roll ends and would cut the bounce.
  LaunchedEffect(bounces) {
    if (bounces == 0) return@LaunchedEffect
    landing.snapTo(0f)
    landing.animateTo(1f, tween(LANDING_ANIMATION_MILLIS))
  }

  val dieDescription = stringResource(R.string.dice_die_description, diceType.name)
  val glow = result?.takeUnless { uiState.isRolling }?.let { landingGlow(it, colors) }
  Box(
      modifier =
          Modifier.fillMaxSize()
              .testTag(C.Tag.dice_offline_die)
              .semantics { contentDescription = dieDescription }
              .drawBehind {
                val fade = landing.value
                if (glow != null && fade < 1f) {
                  val radiusFraction =
                      GLOW_START_RADIUS + (GLOW_END_RADIUS - GLOW_START_RADIUS) * fade
                  val radius = size.minDimension * radiusFraction
                  val fadingGlow = glow.copy(alpha = glow.alpha * (1f - fade))
                  drawCircle(
                      brush =
                          Brush.radialGradient(
                              colors = listOf(fadingGlow, Color.Transparent),
                              center = center,
                              radius = radius,
                          ),
                      radius = radius,
                  )
                }
              }
              .graphicsLayer {
                val scale = landingScale(landing.value)
                scaleX = scale
                scaleY = scale
              },
  ) {
    dieView(
        DieViewState(
            diceType = diceType,
            isRolling = uiState.isRolling,
            shownValue = result?.featuredDieValue,
            rotation = { motion?.rotation(progress.value) ?: restingRotation },
            lift = { motion?.lift(progress.value) ?: 0f },
        )
    )
  }
}

/**
 * The die's picture with its value engraved on its front face: "?" before the first roll, nothing
 * while it rolls.
 */
@Composable
private fun FlatDie(state: DieViewState) {
  val colors = diceThemeColors()
  val face = dieFace(state.diceType)
  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    Image(
        painter = painterResource(face.image),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize(),
    )
    if (!state.isRolling) {
      // Sized in dp so the number always fits its face, whatever the user's font scale.
      // textHeight is an empirical value found by the agent to fit the number in the die and
      // make it look nice
      Text(
          text = state.shownValue?.toString() ?: "?",
          style =
              TextStyle(
                  color = colors.dieText,
                  fontFamily = FontFamily.Serif,
                  fontWeight = FontWeight.Bold,
                  fontSize = with(LocalDensity.current) { (maxWidth * face.textHeight).toSp() },
                  shadow = Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 3f), 4f),
              ),
          modifier =
              Modifier.centeredAt(face.centerX, face.centerY).testTag(C.Tag.dice_offline_result),
      )
    }
  }
}

/**
 * Color and peak opacity of the glow behind a landed [result]: brighter on a critical face, which
 * only exists when a single die decides the roll.
 */
private fun landingGlow(result: DiceRollResult, colors: DiceThemeColors): Color =
    when {
      !result.isDecidedByOneDie -> colors.accentColor.copy(alpha = LANDING_GLOW_ALPHA)
      result.featuredDieValue == result.diceType.maxValue ->
          colors.accentColor.copy(alpha = CRITICAL_GLOW_ALPHA)
      result.featuredDieValue == 1 -> colors.fumbleGlow.copy(alpha = CRITICAL_GLOW_ALPHA)
      else -> colors.accentColor.copy(alpha = LANDING_GLOW_ALPHA)
    }

/**
 * The computation of the current roll including the modifier, a hint before the first roll, or a
 * placeholder while rolling, so the total never shows before the die lands. A roll of several dice
 * also lists the value of each die above it.
 */
@Composable
private fun DieResultText(uiState: DiceUiState, colors: DiceThemeColors) {
  val result = uiState.displayedResult()
  val totalLabel = stringResource(R.string.dice_total)
  val dice = diceNotation(uiState.diceCount, uiState.selectedDice)

  Spacer(Modifier.height(8.dp))
  if (!uiState.isRolling && result != null && result.dieValues.size > 1) {
    Text(
        text = dieValuesText(result),
        color = colors.primaryText,
        fontSize = 15.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.testTag(C.Tag.dice_offline_die_values),
    )
  }
  Text(
      text =
          if (uiState.isRolling) {
            AnnotatedString(stringResource(R.string.dice_rolling, dice))
          } else if (result == null) {
            AnnotatedString(stringResource(R.string.dice_tap_to_roll, dice))
          } else {
            buildAnnotatedString {
              append(totalLabel)
              if (result.modifier != 0) {
                val sign = if (result.modifier > 0) "+" else "−"
                append("${result.rawValue} $sign ${abs(result.modifier)} = ")
              }
              withStyle(SpanStyle(color = colors.accentColor, fontWeight = FontWeight.Bold)) {
                append(result.totalValue.toString())
              }
            }
          },
      color = colors.secondaryText,
      fontSize = 15.sp,
      textAlign = TextAlign.Center,
      modifier = Modifier.testTag(C.Tag.dice_offline_result_detail),
  )
}

/** Each die of a roll of several: "Dice: 3, 5, 2", or both dice and the kept one. */
@Composable
private fun dieValuesText(result: DiceRollResult): String {
  val values = result.dieValues
  return when (result.rollMode) {
    RollMode.NORMAL -> stringResource(R.string.dice_values, values.joinToString(", "))
    RollMode.ADVANTAGE ->
        stringResource(R.string.dice_values_advantage, values[0], values[1], result.rawValue)
    RollMode.DISADVANTAGE ->
        stringResource(R.string.dice_values_disadvantage, values[0], values[1], result.rawValue)
  }
}

/**
 * Places the element so that its center lands at ([fractionX], [fractionY]) of the parent's
 * available space.
 */
private fun Modifier.centeredAt(fractionX: Float, fractionY: Float): Modifier =
    layout { measurable, constraints ->
      val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
      layout(constraints.maxWidth, constraints.maxHeight) {
        placeable.place(
            (constraints.maxWidth * fractionX - placeable.width / 2f).roundToInt(),
            (constraints.maxHeight * fractionY - placeable.height / 2f).roundToInt(),
        )
      }
    }

/** Test tags of the value and buttons of a [StepperControl]. */
private class StepperTags(val value: String, val decrease: String, val increase: String)

/** Width of the value of a [StepperControl], so the buttons do not move as the value changes. */
private val STEPPER_VALUE_WIDTH = 64.dp

/**
 * Minus/plus buttons around [valueText], with its [label] below: used for the dice count and the
 * modifier (a bonus added to every roll). [onChange] receives -1 or +1.
 */
@Composable
private fun StepperControl(
    valueText: String,
    label: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    colors: DiceThemeColors,
    tags: StepperTags,
    decreaseDescription: String,
    increaseDescription: String,
    onChange: (Int) -> Unit,
) {
  Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    SquareIconButton(
        onClick = { onChange(-1) },
        enabled = canDecrease,
        colors = colors,
        tag = tags.decrease,
    ) {
      Icon(Icons.Filled.Remove, contentDescription = decreaseDescription, tint = colors.primaryText)
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(STEPPER_VALUE_WIDTH),
    ) {
      Text(
          text = valueText,
          color = colors.primaryText,
          fontWeight = FontWeight.Bold,
          fontSize = 22.sp,
          modifier = Modifier.testTag(tags.value),
      )
      Text(text = label, color = colors.secondaryText, fontSize = 12.sp, maxLines = 1)
    }
    SquareIconButton(
        onClick = { onChange(1) },
        enabled = canIncrease,
        colors = colors,
        tag = tags.increase,
    ) {
      Icon(Icons.Filled.Add, contentDescription = increaseDescription, tint = colors.primaryText)
    }
  }
}

@Composable
private fun SquareIconButton(
    onClick: () -> Unit,
    enabled: Boolean,
    colors: DiceThemeColors,
    tag: String,
    content: @Composable () -> Unit,
) {
  Surface(
      onClick = onClick,
      enabled = enabled,
      shape = RoundedCornerShape(10.dp),
      color = colors.panelColor,
      border = BorderStroke(1.dp, colors.panelBorder),
      modifier = Modifier.size(44.dp).alpha(if (enabled) 1f else 0.5f).testTag(tag),
  ) {
    Box(contentAlignment = Alignment.Center) { content() }
  }
}

/**
 * Below this width, the six dice buttons wrap into two rows of three, unless the caller asks for
 * one row to save height (landscape); even then they wrap below [MIN_TOUCH_TARGET].
 */
private val MIN_ONE_ROW_TILE_WIDTH = 64.dp

/** Size of a die outline relative to its button width. */
private const val DICE_ICON_WIDTH_FRACTION = 0.4f

/** Largest die outline, so the buttons do not grow huge on tablets. */
private val MAX_DICE_ICON_SIZE = 32.dp

/**
 * One selection button per [DiceType]; the selected one is highlighted. The buttons share the
 * available width evenly, on one row when it is wide enough (or when [oneRow] asks for it and each
 * button stays a usable touch target) and on two rows of three otherwise.
 */
@Composable
private fun DiceSelector(
    selected: DiceType,
    enabled: Boolean,
    colors: DiceThemeColors,
    dimens: DiceDimens,
    oneRow: Boolean = false,
    onSelect: (DiceType) -> Unit,
) {
  val padding = dimens.scaled(8.dp)
  val gap = dimens.scaled(8.dp)
  BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
    val rowWidth = maxWidth - padding * 2
    val diceCount = DiceType.entries.size
    val oneRowTileWidth = (rowWidth - gap * (diceCount - 1)) / diceCount
    val fitsOneRow =
        oneRowTileWidth >= MIN_ONE_ROW_TILE_WIDTH || (oneRow && oneRowTileWidth >= MIN_TOUCH_TARGET)
    val perRow = if (fitsOneRow) diceCount else diceCount / 2
    val tileWidth = (rowWidth - gap * (perRow - 1)) / perRow
    val iconSize = (tileWidth * DICE_ICON_WIDTH_FRACTION).coerceAtMost(MAX_DICE_ICON_SIZE)

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(gap),
        maxItemsInEachRow = perRow,
        modifier =
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.panelColor)
                .border(1.dp, colors.panelBorder, RoundedCornerShape(12.dp))
                .padding(padding),
    ) {
      DiceType.entries.forEach { type ->
        val isSelected = type == selected
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            // Weight rather than a computed width: the row splits its exact pixel width, so
            // rounding can never push the last die onto a new row.
            modifier =
                Modifier.weight(1f)
                    .selectableTile(isSelected, enabled, colors) { onSelect(type) }
                    .padding(vertical = dimens.scaled(10.dp))
                    .testTag(C.Tag.diceOfflineSelect(type.name)),
        ) {
          DiceShape(
              diceType = type,
              fill = Color.Transparent,
              outline = if (isSelected) colors.accentColor else colors.secondaryText,
              strokeWidth = 2f,
              modifier = Modifier.size(iconSize),
          )
          Spacer(Modifier.height(dimens.scaled(4.dp)))
          Text(
              text = type.name,
              color = if (isSelected) colors.accentColor else colors.primaryText,
              fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
              fontSize = 12.sp,
          )
        }
      }
    }
  }
}

/** A tile of a selector, as a tab: highlighted when [isSelected], [onClick] when tapped. */
private fun Modifier.selectableTile(
    isSelected: Boolean,
    enabled: Boolean,
    colors: DiceThemeColors,
    onClick: () -> Unit,
): Modifier =
    clip(RoundedCornerShape(8.dp))
        .then(
            if (isSelected)
                Modifier.background(colors.selectedDiceBackground)
                    .border(1.dp, colors.accentColor, RoundedCornerShape(8.dp))
            else Modifier
        )
        .clickable(enabled = enabled, role = Role.Tab, onClick = onClick)
        .semantics { this.selected = isSelected }

/** Label of each [RollMode] in the [RollModeSelector]. */
private fun RollMode.labelRes(): Int =
    when (this) {
      RollMode.NORMAL -> R.string.dice_mode_normal
      RollMode.ADVANTAGE -> R.string.dice_mode_advantage
      RollMode.DISADVANTAGE -> R.string.dice_mode_disadvantage
    }

/**
 * One tab per [RollMode], styled as the [DiceSelector]; the selected one is highlighted. [padding]
 * surrounds the tabs inside their panel and [gap] separates them.
 */
@Composable
private fun RollModeSelector(
    selected: RollMode,
    enabled: Boolean,
    colors: DiceThemeColors,
    padding: Dp,
    gap: Dp,
    onSelect: (RollMode) -> Unit,
) {
  Row(
      horizontalArrangement = Arrangement.spacedBy(gap),
      modifier =
          Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(colors.panelColor)
              .border(1.dp, colors.panelBorder, RoundedCornerShape(12.dp))
              .padding(padding),
  ) {
    RollMode.entries.forEach { mode ->
      val isSelected = mode == selected
      Box(
          contentAlignment = Alignment.Center,
          modifier =
              Modifier.weight(1f)
                  .heightIn(min = MIN_TOUCH_TARGET)
                  .selectableTile(isSelected, enabled, colors) { onSelect(mode) }
                  .testTag(C.Tag.diceOfflineMode(mode.name)),
      ) {
        Text(
            text = stringResource(mode.labelRes()),
            color = if (isSelected) colors.accentColor else colors.primaryText,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            fontSize = 12.sp,
            maxLines = 1,
        )
      }
    }
  }
}

@Composable
private fun ErrorBanner(message: String, colors: DiceThemeColors, onDismiss: () -> Unit) {
  Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier =
          Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(colors.errorBackground)
              .padding(start = 12.dp)
              .testTag(C.Tag.dice_offline_error),
  ) {
    Text(text = message, color = colors.errorText, fontSize = 13.sp, modifier = Modifier.weight(1f))
    TextButton(onClick = onDismiss, modifier = Modifier.testTag(C.Tag.dice_offline_error_dismiss)) {
      Text(
          stringResource(R.string.common_dismiss),
          color = colors.errorText,
          fontWeight = FontWeight.Bold,
      )
    }
  }
}

/** "Shake to roll" switch; the whole row is one toggleable target, for accessibility. */
@Composable
private fun ShakeToRollToggle(state: ShakeToggleState, colors: DiceThemeColors) {
  Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier =
          Modifier.fillMaxWidth()
              .heightIn(min = MIN_TOUCH_TARGET)
              .clip(RoundedCornerShape(10.dp))
              .background(colors.panelColor)
              .border(1.dp, colors.panelBorder, RoundedCornerShape(10.dp))
              .toggleable(
                  value = state.shakeEnabled,
                  role = Role.Switch,
                  onValueChange = state.onShakeEnabledChange,
              )
              .padding(horizontal = 12.dp, vertical = 4.dp)
              .testTag(C.Tag.dice_offline_shake_toggle),
  ) {
    Text(
        text = stringResource(R.string.dice_shake_to_roll),
        color = colors.primaryText,
        fontSize = 15.sp,
        modifier = Modifier.weight(1f),
    )
    Switch(
        checked = state.shakeEnabled,
        onCheckedChange = null, // Handled by the row, so the label is tappable too.
        colors =
            SwitchDefaults.colors(
                checkedThumbColor = colors.rollText,
                checkedTrackColor = colors.accentColor,
                checkedBorderColor = colors.accentColor,
                uncheckedThumbColor = colors.secondaryText,
                uncheckedTrackColor = colors.panelColor,
                uncheckedBorderColor = colors.panelBorder,
            ),
    )
  }
}

/** Text of the roll button for the next roll, e.g. "ROLL 2D6+3" or "ROLL 1D20 ADV.". */
@Composable
private fun rollButtonLabel(uiState: DiceUiState): String {
  val formula = rollFormula(uiState.diceCount, uiState.selectedDice, uiState.modifier)
  return stringResource(
      when (uiState.rollMode) {
        RollMode.NORMAL -> R.string.dice_roll_formula
        RollMode.ADVANTAGE -> R.string.dice_roll_formula_advantage
        RollMode.DISADVANTAGE -> R.string.dice_roll_formula_disadvantage
      },
      formula,
  )
}

/** [label] when [enabled]; "ROLLING…" while a roll is in progress. */
@Composable
private fun RollButton(
    label: String,
    enabled: Boolean,
    colors: DiceThemeColors,
    dimens: DiceDimens,
    onClick: () -> Unit,
) {
  Surface(
      onClick = onClick,
      enabled = enabled,
      shape = RoundedCornerShape(10.dp),
      color = Color.Transparent,
      border = BorderStroke(1.dp, colors.rollBorder),
      modifier =
          Modifier.fillMaxWidth()
              .height(dimens.touchTarget(58.dp))
              .testTag(C.Tag.dice_offline_roll)
              .alpha(if (enabled) 1f else 0.6f),
  ) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(colors.rollGradient)),
    ) {
      Text(
          text = if (enabled) label else stringResource(R.string.dice_rolling_button),
          maxLines = 1,
          color = colors.rollText,
          fontFamily = FontFamily.Serif,
          fontWeight = FontWeight.SemiBold,
          fontSize = 20.sp,
          letterSpacing = 1.sp,
      )
    }
  }
}

/** Draws a flat silhouette of [diceType], used both for the big die and the selection icons. */
@Composable
private fun DiceShape(
    diceType: DiceType,
    fill: Color,
    outline: Color,
    strokeWidth: Float,
    modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    val path = dicePath(diceType, size)
    drawPath(path = path, color = fill)
    drawPath(path = path, color = outline, style = Stroke(width = strokeWidth * density))
  }
}

private fun dicePath(diceType: DiceType, size: Size): Path {
  val center = Offset(size.width / 2, size.height / 2)
  val radius = min(size.width, size.height) / 2 * 0.95f
  return when (diceType) {
    DiceType.D4 -> regularPolygon(center, radius, sides = 3, startDegrees = -90.0)
    DiceType.D6 -> regularPolygon(center, radius, sides = 4, startDegrees = -45.0)
    DiceType.D8 -> regularPolygon(center, radius, sides = 4, startDegrees = -90.0)
    DiceType.D10 ->
        Path().apply {
          moveTo(center.x, center.y - radius)
          lineTo(center.x + radius * 0.85f, center.y + radius * 0.1f)
          lineTo(center.x, center.y + radius)
          lineTo(center.x - radius * 0.85f, center.y + radius * 0.1f)
          close()
        }
    DiceType.D12 -> regularPolygon(center, radius, sides = 5, startDegrees = -90.0)
    DiceType.D20 -> regularPolygon(center, radius, sides = 6, startDegrees = -90.0)
  }
}

private fun regularPolygon(center: Offset, radius: Float, sides: Int, startDegrees: Double): Path =
    Path().apply {
      for (i in 0 until sides) {
        val angle = (startDegrees + 360.0 * i / sides) * PI / 180.0
        val x = center.x + radius * cos(angle).toFloat()
        val y = center.y + radius * sin(angle).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
      }
      close()
    }

/** Formats a modifier with an explicit sign, e.g. "+4", "-2" or "+0". */
internal fun formatModifier(modifier: Int): String =
    if (modifier >= 0) "+$modifier" else modifier.toString()

/** The dice of a roll, e.g. "D20" for one die and "2D6" for several. */
internal fun diceNotation(diceCount: Int, diceType: DiceType): String =
    if (diceCount == 1) diceType.name else "$diceCount${diceType.name}"

/** A whole roll in dice notation, the modifier left out when it is 0: "1D20", "2D6+3", "3D8-1". */
internal fun rollFormula(diceCount: Int, diceType: DiceType, modifier: Int): String =
    "$diceCount${diceType.name}" + if (modifier == 0) "" else formatModifier(modifier)

// /** No-op ViewModel so the previews can render without real dice logic. */
// private object PreviewDiceViewModel : DiceInterfaceVM {
//   override fun selectDice(diceType: DiceType) = Unit
//
//   override fun setModifier(modifier: Int) = Unit
//
//   override fun increaseModifier(modifier: Int) = Unit
//
//   override fun increaseDiceCount(delta: Int) = Unit
//
//   override fun selectRollMode(rollMode: RollMode) = Unit
//
//   override fun rollDice() = Unit
//
//   override fun onRollAnimationFinished() = Unit
//
//   override fun dismissError() = Unit
// }
//
// /** Preview state for [diceType] showing a roll of [rawValue] with a +4 modifier. */
// private fun previewState(diceType: DiceType, rawValue: Int) =
//     DiceUiState(
//         selectedDice = diceType,
//         modifier = 4,
//         currentResult =
//             DiceRollResult(diceType, rawValue = rawValue, modifier = 4, totalValue = rawValue +
// 4),
//     )
//
// @Preview(name = "Dice offline · Dark · D4", widthDp = 412, heightDp = 917)
// @Composable
// private fun DiceOfflineScreenDarkPreview() {
//   SampleAppTheme(darkTheme = true) {
//     DiceOfflineContent(
//         uiState = previewState(DiceType.D4, rawValue = 3),
//         diceViewModel = PreviewDiceViewModel,
//         onClose = {},
//     )
//   }
// }
//
// @Preview(name = "Dice offline · Light · D6", widthDp = 412, heightDp = 917)
// @Composable
// private fun DiceOfflineScreenLightPreview() {
//   SampleAppTheme(darkTheme = false) {
//     DiceOfflineContent(
//         uiState = previewState(DiceType.D6, rawValue = 5),
//         diceViewModel = PreviewDiceViewModel,
//         onClose = {},
//     )
//   }
// }
//
// @Preview(name = "Dice offline · Small phone · D10", widthDp = 320, heightDp = 640)
// @Composable
// private fun DiceOfflineScreenSmallPhonePreview() {
//   SampleAppTheme(darkTheme = true) {
//     DiceOfflineContent(
//         uiState = DiceUiState(selectedDice = DiceType.D10),
//         diceViewModel = PreviewDiceViewModel,
//         onClose = {},
//     )
//   }
// }
//
// @Preview(name = "Dice offline · Rolling with error · D12", widthDp = 412, heightDp = 917)
// @Composable
// private fun DiceOfflineScreenRollingPreview() {
//   SampleAppTheme(darkTheme = false) {
//     DiceOfflineContent(
//         uiState =
//             previewState(DiceType.D12, rawValue = 9)
//                 .copy(isRolling = true, syncError = "Couldn't roll, please retry."),
//         diceViewModel = PreviewDiceViewModel,
//         onClose = {},
//     )
//   }
// }

@Composable
internal fun DiceSyncError.text(): String =
    stringResource(
        when (this) {
          DiceSyncError.SYNC_FAILED -> R.string.dice_error_sync_failed
          DiceSyncError.OFFLINE -> R.string.dice_error_offline
          DiceSyncError.SIGNED_OUT -> R.string.dice_error_signed_out
        }
    )
