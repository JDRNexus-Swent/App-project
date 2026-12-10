// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import com.github.se.jdrnexus.model.connectivity.ConnectivityRepository
import kotlinx.coroutines.flow.flowOf

/** Connectivity that is always online, for tests that do not exercise the offline behaviour. */
object AlwaysOnline : ConnectivityRepository {
  override val isOnline = flowOf(true)
}
