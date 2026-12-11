// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.game.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.sheet.CharacterFile
import com.github.se.jdrnexus.model.sheet.CharacterHealthPoints
import com.github.se.jdrnexus.model.sheet.CharacterStat
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.dice.formatModifier
import com.github.se.jdrnexus.ui.dice.limitDiceModifier
import kotlin.math.floor

/**
 * The modifier a roll of a stat worth [statValue] gets: the value rounded down (13.7 gives 13, -4.5
 * gives -5), brought within the limits of the dice.
 */
internal fun diceModifierOf(statValue: Double): Int = limitDiceModifier(floor(statValue).toInt())

/**
 * Adds the player's character sheet to this lazy list, including HP controls, stat rolls, action
 * descriptions, and save feedback.
 *
 * @param sheet Character data to display.
 * @param statColumns Number of stat tiles per row at the available screen width.
 * @param uiState Session state providing HP validation, save progress, and error messages.
 * @param saveSucceeded Whether to show the save confirmation.
 * @param onHpChanged Called with the proposed current HP after a whole number is entered or a
 *   damage or heal button is pressed.
 * @param onSave Called when the player presses the save button.
 * @param onOpenDice Called with the stat's modifier ([diceModifierOf]) when the player rolls it.
 */
internal fun LazyListScope.playerCharacterSection(
    sheet: CharacterFile,
    statColumns: Int,
    uiState: GamePlayerUiState,
    saveSucceeded: Boolean,
    onHpChanged: (Int) -> Unit,
    onSave: () -> Unit,
    onOpenDice: (Int) -> Unit,
) {
  item {
    Text(
        sheet.name,
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.testTag(C.Tag.game_player_character_name),
    )
  }
  item { PlayerVitality(sheet.hp, uiState.hpError?.text(), onHpChanged) }
  item {
    Text(
        stringResource(R.string.game_player_stats),
        style = MaterialTheme.typography.titleLarge,
    )
  }
  items(sheet.stats.chunked(statColumns), key = { "stats-${it.first().statID}" }) { stats ->
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      stats.forEach { stat -> PlayerStatTile(stat, onOpenDice, Modifier.weight(1f)) }
      repeat(statColumns - stats.size) { Spacer(Modifier.weight(1f)) }
    }
  }
  item {
    Text(
        stringResource(R.string.game_player_actions),
        style = MaterialTheme.typography.titleLarge,
    )
  }
  items(sheet.actions, key = { "action-${it.actionID}" }) { action ->
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
      Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(action.name, style = MaterialTheme.typography.titleSmall)
        Text(
            action.description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
  uiState.error?.let { message ->
    item {
      Text(
          message.text(),
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.testTag(C.Tag.game_player_error),
      )
    }
  }
  if (uiState.isSaving) {
    item {
      Row(
          modifier = Modifier.fillMaxWidth().testTag(C.Tag.game_player_saving),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
      ) {
        CircularProgressIndicator()
        Text(
            stringResource(R.string.game_player_saving),
            modifier = Modifier.padding(start = 12.dp),
        )
      }
    }
  } else {
    item {
      Button(
          onClick = onSave,
          modifier = Modifier.fillMaxWidth().testTag(C.Tag.game_player_save),
      ) {
        Text(stringResource(R.string.game_player_save))
      }
    }
  }
  if (saveSucceeded) {
    item {
      Text(
          stringResource(R.string.game_player_saved),
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.testTag(C.Tag.game_player_save_success),
      )
    }
  }
}

/** Shows committed HP alongside the editable field and requests one-point damage or healing. */
@Composable
private fun PlayerVitality(
    hp: CharacterHealthPoints,
    error: String?,
    onHpChanged: (Int) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
        stringResource(R.string.game_player_vitality),
        style = MaterialTheme.typography.titleLarge,
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      NumericField(
          value = hp.current.toString(),
          error = error,
          modifier = Modifier.weight(1f).testTag(C.Tag.game_player_current_hp),
          onValidValue = onHpChanged,
      )
      Text(
          stringResource(R.string.game_player_max_hp, hp.max.toString()),
          modifier = Modifier.weight(0.6f, fill = false),
          style = MaterialTheme.typography.bodyMedium,
      )
    }
    val progress = if (hp.max > 0) (hp.current.toFloat() / hp.max).coerceIn(0f, 1f) else 0f
    LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier.fillMaxWidth().height(6.dp).testTag(C.Tag.game_player_hp_progress),
        color = colors.onBackground,
        trackColor = colors.surface,
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FilledTonalButton(
          onClick = { onHpChanged(hp.current - 1) },
          enabled = hp.current > 0,
          modifier = Modifier.weight(1f).testTag(C.Tag.game_player_hp_decrease),
          shape = MaterialTheme.shapes.medium,
          colors =
              ButtonDefaults.filledTonalButtonColors(
                  containerColor = colors.errorContainer,
                  contentColor = colors.onErrorContainer,
              ),
      ) {
        Text(stringResource(R.string.game_player_take_damage), textAlign = TextAlign.Center)
      }
      Button(
          onClick = { onHpChanged(hp.current + 1) },
          enabled = hp.current < hp.max,
          modifier = Modifier.weight(1f).testTag(C.Tag.game_player_hp_increase),
          shape = MaterialTheme.shapes.medium,
      ) {
        Text(stringResource(R.string.game_player_heal), textAlign = TextAlign.Center)
      }
    }
  }
}

/** Displays a stat's stored name and value with its existing dice action. */
@Composable
private fun PlayerStatTile(
    stat: CharacterStat,
    onOpenDice: (Int) -> Unit,
    modifier: Modifier,
) {
  val diceModifier = diceModifierOf(stat.value)
  OutlinedCard(modifier = modifier) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
          stat.name,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
      )
      Text(
          stat.value.toString(),
          style = MaterialTheme.typography.titleLarge,
          textAlign = TextAlign.Center,
      )
      TextButton(
          onClick = { onOpenDice(diceModifier) },
          modifier = Modifier.fillMaxWidth().testTag(C.Tag.gamePlayerStatRoll(stat.statID)),
          contentPadding = PaddingValues(horizontal = 4.dp),
          shape = MaterialTheme.shapes.small,
          colors =
              ButtonDefaults.textButtonColors(
                  containerColor = MaterialTheme.colorScheme.background,
              ),
      ) {
        Text(stringResource(R.string.game_player_roll, formatModifier(diceModifier)))
      }
    }
  }
}

/** Keeps the editor's draft while focused and sends only whole numbers for validation. */
@Composable
private fun NumericField(
    value: String,
    error: String?,
    modifier: Modifier,
    onValidValue: (Int) -> Unit,
) {
  var draft by remember { mutableStateOf(value) }
  var isFocused by remember { mutableStateOf(false) }
  var hasInvalidInput by remember { mutableStateOf(false) }
  val displayedError =
      if (hasInvalidInput) stringResource(R.string.game_player_invalid_number) else error
  LaunchedEffect(value, isFocused) {
    if (!isFocused || draft.toIntOrNull() != value.toIntOrNull()) {
      draft = value
      hasInvalidInput = false
    }
  }

  OutlinedTextField(
      value = draft,
      onValueChange = { input ->
        draft = input
        val parsed = input.toIntOrNull()
        hasInvalidInput = parsed == null
        parsed?.let(onValidValue)
      },
      label = { Text(stringResource(R.string.game_player_current_hp)) },
      textStyle = MaterialTheme.typography.headlineSmall,
      singleLine = true,
      isError = displayedError != null,
      supportingText = displayedError?.let { message -> ({ Text(message) }) },
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
      modifier = modifier.onFocusChanged { isFocused = it.isFocused },
  )
}
