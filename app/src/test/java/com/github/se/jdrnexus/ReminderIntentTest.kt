// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.model.sessionReminder.SessionReminderNotifications
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** Which group an intent of [MainActivity] asks to open. */
@RunWith(AndroidJUnit4::class)
class ReminderIntentTest {

  private companion object {
    const val GROUP_ID = "group-1"
  }

  private val context: Context = ApplicationProvider.getApplicationContext()

  /** The intent a tapped reminder of [GROUP_ID] starts [MainActivity] with. */
  private fun reminderIntent() =
      Intent(context, MainActivity::class.java)
          .putExtra(SessionReminderNotifications.EXTRA_GROUP_ID, GROUP_ID)

  @Test
  fun aTappedReminderOpensItsGroup() {
    assertEquals(GROUP_ID, reminderIntent().groupToOpen())
  }

  @Test
  fun aReminderReplayedFromRecentsOpensNothing() {
    val replayed = reminderIntent().addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)

    assertNull(replayed.groupToOpen())
  }

  @Test
  fun aLaunchFromTheHomeScreenOpensNothing() {
    assertNull(Intent(context, MainActivity::class.java).groupToOpen())
  }
}
