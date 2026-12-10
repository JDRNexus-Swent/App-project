// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.game.gm

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.sheet.CharacterFile
import com.github.se.jdrnexus.model.sheet.LoreFile
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.AppTopBar
import com.github.se.jdrnexus.ui.editor.EditFileSectionHeading
import com.github.se.jdrnexus.ui.game.gm.sections.GroupDocumentsLoadError

/**
 * Shows one group sheet in full screen, read-only: a lore's title and sections, or a character's
 * name, HP, stats and actions. The top bar's back button and the system back call [onClose].
 *
 * When [document] is null, the reader shows the load error with a Retry button when [loadFailed]
 * (checked first, even while [isLoading]), a spinner while [isLoading], and otherwise says the
 * sheet is no longer in the group. A reader restored after the app was killed opens before the
 * sheets have loaded again, so the first two cases are not the sheet leaving the group.
 *
 * @param document The sheet to show, or null when it is not among the loaded sheets.
 * @param isLoading Whether the game screen is still loading its data.
 * @param loadFailed Whether the group's sheets could not be loaded.
 * @param onRetry Loads the group's sheets again after a failure.
 * @param onClose Closes the reader.
 * @param modifier Applied to the root of the reader.
 */
@Composable
internal fun GroupDocumentReader(
    document: GroupDocument?,
    isLoading: Boolean,
    loadFailed: Boolean,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onClose)
  Scaffold(
      // The reader's tag sits on its content, so a tag the caller sets does not replace it.
      modifier = modifier,
      topBar = {
        AppTopBar(
            title = document?.name ?: stringResource(R.string.game_gm_section_documents),
            onBack = onClose,
            backTestTag = C.Tag.game_gm_document_close,
        )
      },
      contentColor = MaterialTheme.colorScheme.onSurface,
  ) { padding ->
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding).testTag(C.Tag.game_gm_document_reader),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      val lore = document?.lore
      val character = document?.character
      when {
        document == null && loadFailed -> item { GroupDocumentsLoadError(onRetry) }
        document == null && isLoading ->
            item {
              Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.testTag(C.Tag.game_gm_document_loading))
              }
            }
        document == null -> message(R.string.game_gm_document_gone, C.Tag.game_gm_document_gone)
        lore != null -> loreContent(lore)
        character != null -> characterContent(character)
        else -> message(R.string.game_gm_document_unreadable, C.Tag.game_gm_document_unreadable)
      }
    }
  }
}

/** Shows the text [text] with the test tag [tag], for a sheet that cannot be shown. */
private fun LazyListScope.message(@StringRes text: Int, tag: String) {
  item {
    Text(
        stringResource(text),
        modifier = Modifier.testTag(tag),
        color = MaterialTheme.colorScheme.tertiary,
    )
  }
}

/** Shows the [lore]'s title, then each section's title and text. */
private fun LazyListScope.loreContent(lore: LoreFile) {
  item { ReaderTitle(lore.title) }
  item {
    EditFileSectionHeading(
        title = stringResource(R.string.edit_lore_sections_title),
        count = lore.sections.size,
        singularCountLabel = stringResource(R.string.edit_lore_section_singular),
        pluralCountLabel = stringResource(R.string.edit_lore_section_plural),
    )
  }
  items(lore.sections, key = { it.sectionID }) { section ->
    TitledText(section.title, section.description)
  }
}

/** Shows the [character]'s name, HP, stats and actions. */
private fun LazyListScope.characterContent(character: CharacterFile) {
  item {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      ReaderTitle(character.name)
      Text(stringResource(R.string.game_gm_document_hp, character.hp.current, character.hp.max))
    }
  }
  item {
    EditFileSectionHeading(
        title = stringResource(R.string.edit_character_stats_title),
        count = character.stats.size,
        singularCountLabel = stringResource(R.string.edit_character_stat_singular),
        pluralCountLabel = stringResource(R.string.edit_character_stat_plural),
    )
  }
  items(character.stats, key = { "stat-${it.statID}" }) { stat ->
    Text(stringResource(R.string.game_gm_document_stat, stat.name, stat.value.toString()))
  }
  item {
    EditFileSectionHeading(
        title = stringResource(R.string.edit_character_actions_title),
        count = character.actions.size,
        singularCountLabel = stringResource(R.string.edit_character_action_singular),
        pluralCountLabel = stringResource(R.string.edit_character_action_plural),
    )
  }
  items(character.actions, key = { "action-${it.actionID}" }) { action ->
    TitledText(action.name, action.description)
  }
}

/** The sheet's own title: a lore's title or a character's name. */
@Composable
private fun ReaderTitle(title: String) {
  Text(
      title,
      color = MaterialTheme.colorScheme.onSecondary,
      style = MaterialTheme.typography.headlineSmall,
      fontFamily = FontFamily.Serif,
  )
}

/** A bold [title] above its [text], for a lore section or a character action. */
@Composable
private fun TitledText(title: String, text: String) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(title, fontWeight = FontWeight.Bold)
    Text(text)
  }
}
