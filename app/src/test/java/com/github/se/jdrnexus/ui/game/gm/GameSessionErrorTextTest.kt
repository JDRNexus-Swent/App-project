// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.game.gm

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.game.GameSessionError
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GameSessionErrorTextTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun everyGameSessionErrorShowsItsOwnSentence() {
    val shown = mutableMapOf<GameSessionError, String>()

    composeTestRule.setContent { GameSessionError.entries.forEach { shown[it] = it.text() } }
    composeTestRule.waitForIdle()

    assertEquals(SENTENCE_OF_EACH_ERROR, shown)
  }

  private companion object {
    /** The exact sentence the Game Master screen shows for each [GameSessionError]. */
    val SENTENCE_OF_EACH_ERROR =
        mapOf(
            GameSessionError.SESSION_LOAD to "Failed to load the campaign session.",
            GameSessionError.SESSION_SAVE to "Failed to save the campaign session.",
            GameSessionError.ACTIVITY_LOAD to "Failed to load the activity feed.",
            GameSessionError.ACTIVITY_SYNC to "Failed to synchronize the activity feed.",
            GameSessionError.SHEETS_LOAD to "Failed to load the group's character sheets.",
            GameSessionError.GROUP_NOT_FOUND to "This group no longer exists.",
            GameSessionError.PLAYER_SHEET_NOT_FOUND to "This player character is not in the group.",
            GameSessionError.ENEMY_SHEET_NOT_FOUND to "This enemy sheet is not in the group.",
            GameSessionError.PLAYER_ALREADY_IN_COMBAT to
                "This player character is already in the combat.",
            GameSessionError.UNREADABLE_SHEET to "This character sheet cannot be read.",
            GameSessionError.OFFLINE to "The connection was lost. Try again.",
            GameSessionError.SESSION_NOT_LOADED to "Campaign session is not loaded.",
            GameSessionError.ENEMY_ID_REQUIRED to "Enemy ID cannot be empty.",
            GameSessionError.ENEMY_NAME_REQUIRED to "Enemy name cannot be empty.",
            GameSessionError.NPC_ID_REQUIRED to "NPC ID cannot be empty.",
            GameSessionError.NPC_NAME_REQUIRED to "NPC name cannot be empty.",
            GameSessionError.NPC_EXISTS to "NPC already exists.",
            GameSessionError.NPC_ID_CHANGED to "NPC ID cannot be changed.",
            GameSessionError.NPC_NOT_FOUND to "NPC was not found.",
            GameSessionError.COMBAT_ACTIVE to "Combat is already active.",
            GameSessionError.ROUND_LIMIT to "Combat round cannot be advanced further.",
            GameSessionError.COMBATANT_EXISTS to "Combatant already exists.",
            GameSessionError.COMBATANT_NOT_FOUND to "Combatant was not found.",
            GameSessionError.INVALID_ROUND to "Combat round must be at least one.",
            GameSessionError.DUPLICATE_COMBATANT_IDS to "Combatant IDs must be unique.",
            GameSessionError.INACTIVE_TURN to "Only an active combat has a current turn.",
            GameSessionError.CURRENT_COMBATANT_MISSING to
                "The current combatant is not in the combat.",
            GameSessionError.DUPLICATE_NPC_IDS to "NPC IDs must be unique.",
            GameSessionError.INVALID_NPC to "NPC ID and name are required.",
            GameSessionError.INVALID_PLAYER to
                "Player character ID, sheet, owner and name are required.",
            GameSessionError.INVALID_ENEMY to "Enemy ID and name are required.",
            GameSessionError.INVALID_ENEMY_SHEET to "Enemy source sheet ID cannot be blank.",
            GameSessionError.INVALID_ENEMY_HP to "Enemy HP must be between zero and max HP.",
            GameSessionError.INVALID_ENEMY_AC to "Enemy AC must be finite and non-negative.",
        )
  }
}
