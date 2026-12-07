// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import androidx.compose.runtime.Composable

/**
 * Popup with the details of a campaign game: its [title], the [placeLine] when known, and what the
 * Game Master wrote about the adventure ([description]). Shared by the Map ("View game details")
 * and the Campaigns card's info button.
 *
 * @param title the popup's title.
 * @param description the group's description; a blank one says the Game Master hasn't written one.
 * @param placeLine the place and the distance to it, or null to show no place line.
 * @param isMember whether the signed-in user belongs to the group, which a line then says.
 * @param onDismiss called by the close button, back and a tap outside.
 */
@Composable
fun GameDetailsDialog(
    title: String,
    description: String,
    placeLine: String?,
    isMember: Boolean,
    onDismiss: () -> Unit,
) {}
