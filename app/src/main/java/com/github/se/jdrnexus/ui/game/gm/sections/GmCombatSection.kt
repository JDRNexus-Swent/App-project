// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.se.jdrnexus.ui.game.gm.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.NeedsConnectionHint
import com.github.se.jdrnexus.ui.game.gm.CombatNPC
import com.github.se.jdrnexus.ui.game.gm.Combatant
import com.github.se.jdrnexus.ui.game.gm.PlayerCombatant

/**
 * Shows the combat round and the combatants in turn order, with the current one highlighted. The
 * available controls depend on whether combat is active. The GM can add, remove or change the
 * initiative of combatants in either state.
 *
 * @param currentRound Round number displayed in the section header.
 * @param isCombatActive Whether to show the controls to advance or end combat.
 * @param combatants Combatants in turn order.
 * @param currentCombatantId The combatant whose turn it is, or null when nobody has the turn.
 * @param isAdvancingTurn Whether the previous turn change is still being saved; Next turn is
 *   disabled meanwhile.
 * @param isOnline Whether the device is online. Every control saves the combat on the server, so
 *   offline they are all disabled and a "Needs a connection" line explains why.
 * @param isChangingCombat Whether the previous start or end of combat is still being saved; Start
 *   combat and End combat are disabled meanwhile.
 * @param canAddCombatant Whether the group's character sheets are loaded; Add combatant is disabled
 *   until then, so the dialog never shows an empty group while they load.
 * @param onDismiss Called when the GM hides the combat section.
 * @param onStartCombat Called when the GM starts combat from the inactive state.
 * @param onNextTurn Called when the GM passes the turn to the next combatant.
 * @param onEndCombat Called when the GM ends active combat.
 * @param onOpenAddCombatant Called when the GM opens the add-combatant dialog.
 * @param onEditInitiative Receives the ID of the combatant whose initiative the GM changes.
 * @param onUpdateEnemyHp Receives the enemy ID and a signed HP change of +1 or -1.
 * @param onRemoveCombatant Receives the ID of the combatant the GM chooses to remove.
 */
@Composable
internal fun GmCombatSection(
    currentRound: Int,
    isCombatActive: Boolean,
    combatants: List<Combatant>,
    currentCombatantId: String?,
    isAdvancingTurn: Boolean,
    isOnline: Boolean,
    isChangingCombat: Boolean,
    canAddCombatant: Boolean,
    onDismiss: () -> Unit,
    onStartCombat: () -> Unit,
    onNextTurn: () -> Unit,
    onEndCombat: () -> Unit,
    onOpenAddCombatant: () -> Unit,
    onEditInitiative: (String) -> Unit,
    onUpdateEnemyHp: (String, Int) -> Unit,
    onRemoveCombatant: (String) -> Unit,
) {
  SectionCard(
      GmSection.COMBAT,
      onDismiss = onDismiss,
      titleTrailing = stringResource(R.string.game_gm_round, currentRound),
  ) {
    Text(
        stringResource(
            if (isCombatActive) R.string.game_gm_combat_active else R.string.game_gm_combat_inactive
        ),
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      if (!isCombatActive) {
        Button(
            onClick = onStartCombat,
            enabled = isOnline,
            enabled = !isChangingCombat,
            modifier = Modifier.testTag(C.Tag.game_gm_start_combat),
        ) {
          Icon(Icons.Filled.PlayArrow, contentDescription = null)
          Spacer(Modifier.width(4.dp))
          Text(stringResource(R.string.game_gm_start_combat))
        }
      } else {
        Button(
            onClick = onNextTurn,
            enabled = isOnline && !isAdvancingTurn && combatants.isNotEmpty(),
            modifier = Modifier.testTag(C.Tag.game_gm_next_turn),
        ) {
          Icon(Icons.Filled.SkipNext, contentDescription = null)
          Spacer(Modifier.width(4.dp))
          Text(stringResource(R.string.game_gm_next_turn))
        }
        CombatIconButton(
            Icons.Filled.Stop,
            stringResource(R.string.game_gm_end_combat_cd),
            C.Tag.game_gm_end_combat,
            onEndCombat,
            enabled = isOnline,
            enabled = !isChangingCombat,
        )
      }
      CombatIconButton(
          Icons.Filled.Add,
          stringResource(R.string.game_gm_add_combatant),
          C.Tag.game_gm_add_combatant,
          onOpenAddCombatant,
          enabled = isOnline && canAddCombatant,
      )
    }
    NeedsConnectionHint(isOnline = isOnline, tag = C.Tag.game_gm_combat_needs_connection)
    if (combatants.isEmpty()) {
      Text(
          stringResource(R.string.game_gm_empty_combat),
          modifier = Modifier.testTag(C.Tag.game_gm_empty_combat),
          color = MaterialTheme.colorScheme.tertiary,
      )
    } else {
      combatants.forEach { combatant ->
        CombatantRow(
            combatant = combatant,
            isCurrent = combatant.id == currentCombatantId,
            enabled = isOnline,
            onEditInitiative = { onEditInitiative(combatant.id) },
            onUpdateHp = { change -> onUpdateEnemyHp(combatant.id, change) },
            onRemove = { onRemoveCombatant(combatant.id) },
        )
      }
    }
  }
}

/**
 * Round outlined encounter control showing only [icon], announced as [label]; it ignores clicks
 * when not [enabled].
 */
@Composable
private fun CombatIconButton(
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
  OutlinedButton(
      onClick = onClick,
      enabled = enabled,
      modifier = Modifier.testTag(testTag),
      shape = CircleShape,
      contentPadding = PaddingValues(horizontal = 14.dp),
  ) {
    Icon(icon, contentDescription = label)
  }
}

/**
 * One combatant of the turn order: its initiative, its name and the controls to change its
 * initiative or remove it. Enemies also show their HP and the controls to change it; player
 * characters show their name and initiative only.
 *
 * The current combatant is highlighted and marked as selected for accessibility services.
 *
 * @param combatant Combatant shown in this row.
 * @param isCurrent Whether it is this combatant's turn.
 * @param enabled Whether the controls accept clicks; false while the device is offline.
 * @param onEditInitiative Opens the dialog that changes this combatant's initiative.
 * @param onUpdateHp Receives a signed HP change of +1 or -1 for an enemy.
 * @param onRemove Removes this combatant from the combat.
 */
@Composable
private fun CombatantRow(
    combatant: Combatant,
    isCurrent: Boolean,
    enabled: Boolean,
    onEditInitiative: () -> Unit,
    onUpdateHp: (Int) -> Unit,
    onRemove: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val shape = RoundedCornerShape(10.dp)
  Column(
      modifier =
          Modifier.fillMaxWidth()
              .testTag(C.Tag.gameGmCombatant(combatant.id))
              .semantics { selected = isCurrent }
              .then(
                  if (isCurrent)
                      Modifier.clip(shape)
                          .background(colors.primaryContainer)
                          .border(1.5.dp, colors.primary, shape)
                  else Modifier
              )
              .padding(horizontal = 8.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      InitiativeBadge(combatant, isCurrent)
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = combatant.name,
            color = colors.onSecondary,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text =
                stringResource(
                    when {
                      isCurrent -> R.string.game_gm_current_turn
                      combatant is PlayerCombatant -> R.string.game_gm_player_character
                      else -> R.string.game_gm_enemy
                    }
                ),
            color = if (isCurrent) colors.primary else colors.tertiary,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
        )
      }
      IconButton(
          onClick = onEditInitiative,
          enabled = enabled,
          modifier = Modifier.testTag(C.Tag.gameGmCombatantEditInitiative(combatant.id)),
      ) {
        Icon(
            imageVector = Icons.Filled.Edit,
            contentDescription =
                stringResource(R.string.game_gm_change_initiative_cd, combatant.name),
            tint = if (enabled) colors.onSecondary else colors.tertiary,
        )
      }
      IconButton(
          onClick = onRemove,
          enabled = enabled,
          modifier = Modifier.testTag(C.Tag.gameGmCombatantRemove(combatant.id)),
      ) {
        Icon(
            imageVector = Icons.Filled.Delete,
            contentDescription =
                stringResource(R.string.game_gm_remove_combatant_cd, combatant.name),
            tint = if (enabled) colors.error else colors.tertiary,
        )
      }
    }
    if (combatant is CombatNPC) EnemyHp(combatant, enabled, onUpdateHp)
  }
}

/** The initiative of [combatant] in a small square, filled for the current combatant. */
@Composable
private fun InitiativeBadge(combatant: Combatant, isCurrent: Boolean) {
  val colors = MaterialTheme.colorScheme
  Box(
      modifier =
          Modifier.size(40.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(if (isCurrent) colors.primary else colors.background),
      contentAlignment = Alignment.Center,
  ) {
    Text(
        text = combatant.initiative.toString(),
        modifier = Modifier.testTag(C.Tag.gameGmCombatantInitiative(combatant.id)),
        color = if (isCurrent) colors.onPrimary else colors.onSecondary,
        fontWeight = FontWeight.Bold,
    )
  }
}

/**
 * The HP of an enemy copy, with its controls and an HP bar. The controls that would go below zero
 * or above the maximum are disabled, and both are while not [enabled].
 */
@Composable
private fun EnemyHp(enemy: CombatNPC, enabled: Boolean, onUpdateHp: (Int) -> Unit) {
  val hpRatio = (enemy.hp.toFloat() / enemy.maxHp.coerceAtLeast(1)).coerceIn(0f, 1f)
  val hpColor =
      when {
        hpRatio >= 0.65f -> MaterialTheme.colorScheme.onSecondary
        hpRatio >= 0.35f -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.error
      }
  Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.End),
  ) {
    LinearProgressIndicator(
        progress = { hpRatio },
        modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(50)),
        color = hpColor,
        trackColor = MaterialTheme.colorScheme.background,
    )
    HpControlButton(
        "−",
        enabled && enemy.hp > 0,
        { onUpdateHp(-1) },
        C.Tag.gameGmEnemyDecrease(enemy.id),
    )
    Box(
        modifier =
            Modifier.width(42.dp)
                .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
                .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
      Text(
          text = enemy.hp.toString(),
          color = MaterialTheme.colorScheme.onSecondary,
          fontWeight = FontWeight.SemiBold,
      )
    }
    Text(
        text = stringResource(R.string.game_gm_max_hp, enemy.maxHp),
        color = MaterialTheme.colorScheme.tertiary,
        style = MaterialTheme.typography.bodySmall,
        maxLines = 1,
    )
    HpControlButton(
        "+",
        enabled && enemy.hp < enemy.maxHp,
        { onUpdateHp(1) },
        C.Tag.gameGmEnemyIncrease(enemy.id),
    )
  }
}

/**
 * Renders a compact enabled or disabled control for changing an enemy's hit points.
 *
 * @param symbol Displayed control symbol, such as "+" or "−".
 * @param enabled Whether the control accepts clicks.
 * @param onClick Called when the enabled control is clicked.
 * @param testTag Test tag of the control.
 */
@Composable
private fun HpControlButton(
    symbol: String,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
  Box(
      modifier =
          Modifier.testTag(testTag)
              .size(42.dp)
              .clip(RoundedCornerShape(8.dp))
              .clickable(enabled = enabled, onClick = onClick),
      contentAlignment = Alignment.Center,
  ) {
    Text(
        text = symbol,
        color =
            if (enabled) MaterialTheme.colorScheme.onSecondary
            else MaterialTheme.colorScheme.tertiary,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
    )
  }
}
