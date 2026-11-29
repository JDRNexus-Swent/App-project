// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.filerepresentation

/** Name given to a lore sheet whose title is blank, and to a new lore sheet. */
const val DEFAULT_LORE_NAME = "New lore"

/** Lore data, with sections in display order. */
data class LoreFile(val title: String, val sections: List<LoreSection>)

/** Lore section with a stable ID, title, and description. */
data class LoreSection(val sectionID: String, val title: String, val description: String)
