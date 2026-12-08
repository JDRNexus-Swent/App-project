// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.game.gm.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.game.gm.CombatSheet
import com.github.se.jdrnexus.ui.game.gm.Combatant

/**
 * Lets the GM pick a character sheet of the group and type its initiative.
 *
 * The players' sheets join as player characters; a sheet already in the combat cannot be picked
 * again. The GM's own sheets join as enemy copies and can be picked any number of times; a sheet
 * that cannot be read cannot be picked. When the group has no sheet, the dialog says where to add
 * some. Only the list of sheets scrolls, in a box at most [SHEET_LIST_MAX_HEIGHT] tall, so the
 * dialog never fills the screen and the initiative field and the actions stay on screen however
 * many sheets the group has. The choice and the typed initiative survive rotation.
 *
 * @param playerSheets The players' sheets of the group.
 * @param enemySheets The GM's own sheets of the group, used as enemy templates.
 * @param playerSheetIdsInCombat Sheets of [playerSheets] already in the combat.
 * @param isOnline Whether the device is online. Adding saves the combat on the server, so Add is
 *   disabled offline, e.g. when the connection drops with the dialog open.
 * @param renderAsWindow Whether the dialog opens in its own window; tests render it inline.
 * @param onDismiss Closes the dialog without adding anyone.
 * @param onAddPlayer Receives the chosen player sheet ID and the typed initiative.
 * @param onAddEnemy Receives the chosen enemy sheet ID and the typed initiative.
 */
@Composable
internal fun AddCombatantDialog(
    playerSheets: List<CombatSheet>,
    enemySheets: List<CombatSheet>,
    playerSheetIdsInCombat: Set<String>,
    isOnline: Boolean,
    renderAsWindow: Boolean,
    onDismiss: () -> Unit,
    onAddPlayer: (sheetId: String, initiative: Int) -> Unit,
    onAddEnemy: (sheetId: String, initiative: Int) -> Unit,
) {
  // A sheet is either a player's or the GM's, but the kind is kept too so the choice is explicit.
  var selectedSheetId by rememberSaveable { mutableStateOf<String?>(null) }
  var selectedIsEnemy by rememberSaveable { mutableStateOf(false) }
  var initiative by rememberSaveable { mutableStateOf("") }
  val parsedInitiative = parseInitiative(initiative)
  val hasSheets = playerSheets.isNotEmpty() || enemySheets.isNotEmpty()

  CombatDialogFrame(
      title = stringResource(R.string.game_gm_add_combatant),
      tag = C.Tag.game_gm_add_combatant_dialog,
      renderAsWindow = renderAsWindow,
      onDismiss = onDismiss,
      actions = {
        TextButton(onClick = onDismiss) {
          Text(stringResource(if (hasSheets) R.string.game_gm_cancel else R.string.game_gm_close))
        }
        if (hasSheets) {
          Button(
              onClick = {
                val sheetId = selectedSheetId ?: return@Button
                val value = parsedInitiative ?: return@Button
                if (selectedIsEnemy) onAddEnemy(sheetId, value) else onAddPlayer(sheetId, value)
              },
              enabled = isOnline && selectedSheetId != null && parsedInitiative != null,
              modifier = Modifier.testTag(C.Tag.game_gm_add_combatant_confirm),
          ) {
            Text(stringResource(R.string.game_gm_add))
          }
        }
      },
  ) {
    if (!hasSheets) {
      Text(
          stringResource(R.string.game_gm_no_sheets),
          modifier = Modifier.testTag(C.Tag.game_gm_no_sheets),
          color = MaterialTheme.colorScheme.tertiary,
      )
      return@CombatDialogFrame
    }
    // Only the sheets scroll, lazily, in a box capped like the workspace share list: the dialog
    // does
    // not fill the screen, and the initiative field and the actions stay on screen however many
    // sheets the group has. In a short window, the box shrinks below its cap.
    LazyColumn(
        modifier =
            Modifier.weight(1f, fill = false)
                .heightIn(max = SHEET_LIST_MAX_HEIGHT)
                .testTag(C.Tag.game_gm_sheet_list),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      sheetGroup(
          key = "player",
          title = R.string.game_gm_player_sheets,
          empty = R.string.game_gm_no_player_sheets,
          sheets = playerSheets,
          selectedSheetId = selectedSheetId.takeUnless { selectedIsEnemy },
          tagOf = C.Tag::gameGmPlayerSheet,
          unavailableReason = { sheet ->
            if (sheet.sheetId in playerSheetIdsInCombat) R.string.game_gm_sheet_in_combat else null
          },
          onSelect = {
            selectedSheetId = it
            selectedIsEnemy = false
          },
      )
      sheetGroup(
          key = "enemy",
          title = R.string.game_gm_enemy_sheets,
          empty = R.string.game_gm_no_enemy_sheets,
          sheets = enemySheets,
          selectedSheetId = selectedSheetId.takeIf { selectedIsEnemy },
          tagOf = C.Tag::gameGmEnemySheet,
          unavailableReason = { sheet ->
            if (sheet.character == null) R.string.game_gm_sheet_unreadable else null
          },
          onSelect = {
            selectedSheetId = it
            selectedIsEnemy = true
          },
      )
    }
    InitiativeField(
        value = initiative,
        isError = initiative.isNotEmpty() && parsedInitiative == null,
        onValueChange = { initiative = it },
    )
  }
}

/**
 * Lets the GM type a new initiative for [combatant], starting from its current one. The typed value
 * survives rotation.
 *
 * @param combatant The combatant whose initiative changes.
 * @param isOnline Whether the device is online. Saving changes the combat on the server, so Save is
 *   disabled offline, e.g. when the connection drops with the dialog open.
 * @param renderAsWindow Whether the dialog opens in its own window; tests render it inline.
 * @param onDismiss Closes the dialog without changing anything.
 * @param onSave Receives the new initiative.
 */
@Composable
internal fun InitiativeDialog(
    combatant: Combatant,
    isOnline: Boolean,
    renderAsWindow: Boolean,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit,
) {
  var initiative by
      rememberSaveable(combatant.id) { mutableStateOf(combatant.initiative.toString()) }
  val parsedInitiative = parseInitiative(initiative)

  CombatDialogFrame(
      title = stringResource(R.string.game_gm_change_initiative),
      tag = C.Tag.game_gm_initiative_dialog,
      renderAsWindow = renderAsWindow,
      onDismiss = onDismiss,
      actions = {
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.game_gm_cancel)) }
        Button(
            onClick = { parsedInitiative?.let(onSave) },
            enabled = isOnline && parsedInitiative != null,
            modifier = Modifier.testTag(C.Tag.game_gm_initiative_save),
        ) {
          Text(stringResource(R.string.game_gm_save))
        }
      },
  ) {
    Text(
        combatant.name,
        color = MaterialTheme.colorScheme.onSecondary,
        style = MaterialTheme.typography.titleMedium,
    )
    InitiativeField(
        value = initiative,
        isError = initiative.isNotEmpty() && parsedInitiative == null,
        onValueChange = { initiative = it },
    )
  }
}

/** Tallest the sheet list of the add-combatant dialog grows, as the workspace share list. */
internal val SHEET_LIST_MAX_HEIGHT = 280.dp

/**
 * Reads a typed initiative: a whole number, possibly negative, surrounding spaces ignored.
 *
 * @return The initiative, or null when [text] is not a whole number.
 */
internal fun parseInitiative(text: String): Int? = text.trim().toIntOrNull()

/**
 * The card of a combat dialog: a title, the body and the action buttons under it. The body may
 * shrink to fit the screen, so a scrollable list in it keeps the actions visible in landscape.
 */
@Composable
private fun CombatDialogFrame(
    title: String,
    tag: String,
    renderAsWindow: Boolean,
    onDismiss: () -> Unit,
    actions: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
  val card: @Composable () -> Unit = {
    Card(modifier = Modifier.testTag(tag), shape = RoundedCornerShape(20.dp)) {
      Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Column(
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
          actions()
        }
      }
    }
  }
  // Text fields inside a Dialog window opened after the first frame never let Robolectric go idle.
  if (renderAsWindow) Dialog(onDismissRequest = onDismiss) { card() } else card()
}

/**
 * Adds a titled group of selectable sheets to the list, or [empty] when it has none.
 *
 * @param key Prefix of the group's item keys, unique among the groups of the list.
 * @param selectedSheetId The selected sheet of this group, or null when none of it is selected.
 * @param tagOf Gives the test tag of a sheet's row from its ID.
 * @param unavailableReason Gives why a sheet cannot be picked, or null when it can.
 */
private fun LazyListScope.sheetGroup(
    key: String,
    @StringRes title: Int,
    @StringRes empty: Int,
    sheets: List<CombatSheet>,
    selectedSheetId: String?,
    tagOf: (String) -> String,
    unavailableReason: (CombatSheet) -> Int?,
    onSelect: (String) -> Unit,
) {
  item(key = "$key-title") {
    Text(
        stringResource(title),
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        style = MaterialTheme.typography.labelLarge,
    )
  }
  if (sheets.isEmpty()) {
    item(key = "$key-empty") {
      Text(
          stringResource(empty),
          color = MaterialTheme.colorScheme.tertiary,
          style = MaterialTheme.typography.bodySmall,
      )
    }
  }
  items(sheets, key = { "$key-${it.sheetId}" }) { sheet ->
    SheetOption(
        sheet = sheet,
        selected = sheet.sheetId == selectedSheetId,
        unavailableReason = unavailableReason(sheet),
        testTag = tagOf(sheet.sheetId),
        onSelect = { onSelect(sheet.sheetId) },
    )
  }
}

/** One selectable sheet; it is disabled, with its [unavailableReason] shown, when not null. */
@Composable
private fun SheetOption(
    sheet: CombatSheet,
    selected: Boolean,
    @StringRes unavailableReason: Int?,
    testTag: String,
    onSelect: () -> Unit,
) {
  val enabled = unavailableReason == null
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .heightIn(min = 48.dp)
              .selectable(
                  selected = selected,
                  enabled = enabled,
                  role = Role.RadioButton,
                  onClick = onSelect,
              )
              .testTag(testTag),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    // The row handles the click, so the radio button stays out of the semantics tree on its own.
    RadioButton(selected = selected, onClick = null, enabled = enabled)
    Column(modifier = Modifier.weight(1f).padding(start = 8.dp)) {
      Text(
          sheet.name,
          color =
              if (enabled) MaterialTheme.colorScheme.onSecondary
              else MaterialTheme.colorScheme.tertiary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
      )
      unavailableReason?.let {
        Text(
            stringResource(it),
            color = MaterialTheme.colorScheme.tertiary,
            style = MaterialTheme.typography.bodySmall,
        )
      }
    }
  }
}

/** The initiative field: a whole number, with an error line when [isError]. */
@Composable
private fun InitiativeField(value: String, isError: Boolean, onValueChange: (String) -> Unit) {
  OutlinedTextField(
      value = value,
      onValueChange = onValueChange,
      label = { Text(stringResource(R.string.game_gm_initiative)) },
      singleLine = true,
      isError = isError,
      supportingText =
          if (isError) {
            { Text(stringResource(R.string.game_gm_initiative_invalid)) }
          } else null,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
      modifier = Modifier.fillMaxWidth().testTag(C.Tag.game_gm_initiative_field),
  )
}
