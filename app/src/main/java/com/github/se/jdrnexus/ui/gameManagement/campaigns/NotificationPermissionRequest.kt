// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.gameManagement.campaigns

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

/**
 * Asks for the POST_NOTIFICATIONS permission the first time [hasPlannedSession] is true, at most
 * once per launch of the app: the session reminders need it from Android 13. A refusal only skips
 * the phone notification. Below Android 13, nothing is asked; once granted, Android answers at once
 * without a dialog.
 */
@Composable
fun RequestNotificationPermissionForReminders(hasPlannedSession: Boolean) {
  // The result is not needed: the reminder checks the permission itself when it is due.
  val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
  LaunchedEffect(hasPlannedSession) {
    if (
        hasPlannedSession &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationPermissionRequest.asked
    ) {
      NotificationPermissionRequest.asked = true
      launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }
}

/**
 * Whether the permission was already asked for during this launch. Kept in memory, outside the
 * screen: leaving Campaigns and coming back must not ask again, but the next launch may.
 */
internal object NotificationPermissionRequest {
  var asked = false
}
