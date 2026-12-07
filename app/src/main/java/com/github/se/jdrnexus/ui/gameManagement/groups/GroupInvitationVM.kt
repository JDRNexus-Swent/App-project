// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.groups

/**
 * The invitation actions the game-management screen needs from its ViewModel. These functions
 * return nothing: their results appear in `GameManagementUiState` (`inviteCode`,
 * `inviteCodeGroupId`, `invitationState`, `joinState`), exposed by
 * `GameManagementViewModel.uiState`. The invite state names the group it belongs to.
 */
interface GroupInvitationVM {
  /**
   * Creates or loads the invite code of a group the user manages. A call for another group replaces
   * the running request; a repeated call for the same group while it loads is ignored.
   */
  fun loadInvitation(groupId: String)

  /**
   * Replaces the group's code; the old one stops working. The screen asks for confirmation. Like
   * [loadInvitation], a call for another group replaces the running request.
   */
  fun regenerateInvitation(groupId: String)

  /** Joins the group with [code], as typed. */
  fun joinGroup(code: String)

  /** Clears a previous join result before the join dialog opens again. */
  fun resetJoinState()
}
