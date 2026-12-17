// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.soundboard

import kotlinx.coroutines.CancellationException

/**
 * The [SoundboardError] of a failed [SoundboardRepository] call, or [SoundboardError.UNKNOWN] for
 * any other failure. Rethrows a [CancellationException], so a cancelled call is not reported as a
 * failure.
 */
fun Exception.toSoundboardError(): SoundboardError =
    when (this) {
      is CancellationException -> throw this
      is SoundboardException -> error
      else -> SoundboardError.UNKNOWN
    }
