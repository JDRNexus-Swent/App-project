// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.se.jdrnexus.ui.gameManagement.campaigns

import com.github.se.jdrnexus.ui.help.HelpUiState
import org.junit.Assert.assertEquals
import org.junit.Test

class CampaignCardFocusTest {

  @Test
  fun noHighlightBeforeTheFirstVisitCheckAnswers() {
    val help = HelpUiState(showHelp = false, initialCheckComplete = false)

    assertEquals(false, allowsFocusHighlight(help))
  }

  @Test
  fun noHighlightWhileTheHelpIsOpen() {
    val help = HelpUiState(showHelp = true, initialCheckComplete = true)

    assertEquals(false, allowsFocusHighlight(help))
  }

  @Test
  fun highlightOnceTheCheckAnsweredAndTheHelpIsClosed() {
    val help = HelpUiState(showHelp = false, initialCheckComplete = true)

    assertEquals(true, allowsFocusHighlight(help))
  }
}
