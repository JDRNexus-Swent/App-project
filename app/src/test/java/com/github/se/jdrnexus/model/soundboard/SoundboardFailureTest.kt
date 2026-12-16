// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.soundboard

import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

/** Tests of [toSoundboardError]. */
class SoundboardFailureTest {
  @Test
  fun soundboardExceptionKeepsItsError() {
    assertEquals(
        SoundboardError.STORAGE_FULL,
        SoundboardException(SoundboardError.STORAGE_FULL).toSoundboardError(),
    )
  }

  @Test
  fun anyOtherFailureIsUnknown() {
    assertEquals(SoundboardError.UNKNOWN, IllegalStateException("boom").toSoundboardError())
  }

  @Test
  fun cancellationIsRethrown() {
    val cancellation = CancellationException("left the screen")

    val thrown =
        assertThrows(CancellationException::class.java) { cancellation.toSoundboardError() }

    assertSame(cancellation, thrown)
  }
}
