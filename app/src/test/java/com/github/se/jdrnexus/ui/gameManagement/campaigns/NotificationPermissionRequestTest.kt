// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.campaigns

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * When the Campaigns screen asks for the notification permission. Robolectric cannot click the
 * system dialog: it records the request instead, read back with [lastRequest].
 */
@RunWith(AndroidJUnit4::class)
class NotificationPermissionRequestTest {

  private companion object {
    /** Android 12, the last version without the POST_NOTIFICATIONS permission. */
    const val ANDROID_12 = 32
  }

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  @Before
  fun setUp() {
    // The flag lives as long as the process, which Robolectric shares between tests.
    NotificationPermissionRequest.asked = false
  }

  private fun show(hasPlannedSession: Boolean) {
    composeTestRule.setContent { RequestNotificationPermissionForReminders(hasPlannedSession) }
    composeTestRule.waitForIdle()
  }

  /** The permissions of the last request, or null when nothing was asked. */
  private fun lastRequest(): Array<String>? =
      shadowOf(composeTestRule.activity).lastRequestedPermission?.requestedPermissions

  @Test
  fun asksWhenAGroupHasAPlannedSession() {
    show(hasPlannedSession = true)

    assertArrayEquals(arrayOf(Manifest.permission.POST_NOTIFICATIONS), lastRequest())
  }

  @Test
  fun doesNotAskWithoutAPlannedSession() {
    show(hasPlannedSession = false)

    assertNull(lastRequest())
  }

  @Test
  fun asksWhenTheFirstSessionAppears() {
    val hasPlannedSession = mutableStateOf(false)
    composeTestRule.setContent {
      RequestNotificationPermissionForReminders(hasPlannedSession.value)
    }
    composeTestRule.waitForIdle()

    hasPlannedSession.value = true
    composeTestRule.waitForIdle()

    assertArrayEquals(arrayOf(Manifest.permission.POST_NOTIFICATIONS), lastRequest())
  }

  @Test
  fun doesNotAskTwiceInALaunch() {
    NotificationPermissionRequest.asked = true

    show(hasPlannedSession = true)

    assertNull(lastRequest())
  }

  @Test
  @Config(sdk = [ANDROID_12])
  fun doesNotAskBeforeAndroid13() {
    show(hasPlannedSession = true)

    assertNull(lastRequest())
  }
}
