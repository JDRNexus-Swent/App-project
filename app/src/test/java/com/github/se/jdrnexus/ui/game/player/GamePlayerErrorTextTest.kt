// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.game.player

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GamePlayerErrorTextTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun everyGamePlayerErrorShowsItsOwnSentence() {
    val shown = mutableMapOf<GamePlayerError, String>()

    composeTestRule.setContent { GamePlayerError.entries.forEach { shown[it] = it.text() } }
    composeTestRule.waitForIdle()

    assertEquals(SENTENCE_OF_EACH_ERROR, shown)
  }

  private companion object {
    /** The exact sentence the player's game screen shows for each [GamePlayerError]. */
    val SENTENCE_OF_EACH_ERROR =
        mapOf(
            GamePlayerError.CHARACTER_REQUIRED to "You have no character in this session.",
            GamePlayerError.CURRENT_HP to "Current HP must be a non-negative number.",
            GamePlayerError.CURRENT_HP_EXCEEDS_MAX to "Current HP cannot exceed maximum HP.",
            GamePlayerError.GROUP_NOT_FOUND to "This group no longer exists.",
            GamePlayerError.LOAD to "Unable to load this session.",
            GamePlayerError.SAVE to "Unable to save this character.",
            GamePlayerError.SIGNED_OUT to "You must be signed in to join a session.",
            GamePlayerError.OFFLINE to "The connection was lost. Try again.",
        )
  }
}
