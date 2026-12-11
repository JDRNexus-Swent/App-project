// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <noreply@openai.com>
package com.github.se.jdrnexus.ui.game.player

import com.github.se.jdrnexus.model.sheet.CharacterFile
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.ui.game.ActivityItem
import kotlinx.coroutines.flow.StateFlow

/**
 * The player's character sheet in the session.
 *
 * [hasUnsavedChanges] is true while local edits have not been saved with
 * [GamePlayerInterfaceVM.saveCharacter].
 */
data class SessionCharacter(
    val file: JDRFile,
    val character: CharacterFile,
    val hasUnsavedChanges: Boolean = false,
)

sealed interface GamePlayerDestination {
  data object Back : GamePlayerDestination

  data class Workspace(val groupId: String) : GamePlayerDestination

  data class Dice(val modifier: Int) : GamePlayerDestination

  data class Tab(val name: String) : GamePlayerDestination
}

sealed interface GamePlayerNavigation {
  data class Saving(val destination: GamePlayerDestination) : GamePlayerNavigation

  data class SaveFailed(
      val destination: GamePlayerDestination,
      val saveBeforeLeavingError: GamePlayerError,
  ) : GamePlayerNavigation

  data class Ready(val destination: GamePlayerDestination) : GamePlayerNavigation
}

/** Observable data needed to render the player's game screen. */
data class GamePlayerUiState(
    /** The group whose session is loaded, or null before [GamePlayerInterfaceVM.loadSession]. */
    val groupId: String? = null,
    /** The player's own character sheet in the group, or null when they have none. */
    val character: SessionCharacter? = null,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    /** Displayable repository or validation error, cleared by the next valid action. */
    val error: GamePlayerError? = null,
    /** Displayable reason why the last HP update was rejected, cleared by the next valid one. */
    val hpError: GamePlayerError? = null,
    val navigation: GamePlayerNavigation? = null,
    /** The active round when it is the displayed character's turn, or null otherwise. */
    val yourTurnRound: Int? = null,
    /**
     * The group's activities, newest first, updated live while the session is loaded; null until
     * the feed's first snapshot arrives.
     */
    val activityFeed: List<ActivityItem>? = null,
    /** Whether the activity feed could not be loaded; the character sheet is not affected. */
    val activityFeedFailed: Boolean = false,
    /** The observed campaign name, or null when the session is not available. */
    val groupName: String? = null,
)

/**
 * UI-facing contract for the player's game screen (GameScreenPlayer).
 *
 * Changes saved by other participants are reflected in [uiState] while the session is loaded. Edit
 * functions modify the player's character locally and report invalid input through
 * [GamePlayerUiState.error] instead of throwing.
 */
interface GamePlayerInterfaceVM {
  /** StateFlow containing the player's character, turn round, and operation status. */
  val uiState: StateFlow<GamePlayerUiState>

  /**
   * Starts observing the files, combat and activity feed of [groupId], replacing any previous
   * session. Calling it again for the same group while that session is live, or while
   * [requestNavigation] is saving, does nothing, so unsaved edits survive; after a failed load, it
   * starts again.
   */
  fun loadSession(groupId: String)

  /**
   * Updates the player's character's [current] HP. Rejects a negative value or one above max HP by
   * setting [GamePlayerUiState.hpError] instead of throwing.
   */
  fun updateCharacterHp(current: Int)

  /** Persists the player's character so that the other participants receive the change. */
  fun saveCharacter()

  /** Saves pending edits before making [destination] available to the screen. */
  fun requestNavigation(destination: GamePlayerDestination)

  fun stayOnScreen()

  fun leaveAnyway()

  /** Returns and clears a destination that is ready to open. */
  fun consumeNavigation(): GamePlayerDestination?

  /** Clears [GamePlayerUiState.error] after the screen has displayed it. */
  fun dismissError()
}
