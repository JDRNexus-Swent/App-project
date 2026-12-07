// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.profile.ProfileRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Holds the profile picture URL of the signed-in user, shown by the profile button in the top bars
 * of Home and Campaigns. `JDRNexusApp` creates one instance shared by both screens.
 *
 * It follows [AuthRepository.authState]: signing out, or signing in with another account, clears
 * [pictureUrl] at once and cancels a read still running for the previous account, so that account's
 * picture is never shown. [refresh] reads the picture again, so a picture changed on the profile
 * screen shows when the user comes back to Home or Campaigns.
 */
class ProfilePictureViewModel(
    private val profileRepository: ProfileRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {
  private val _pictureUrl = MutableStateFlow("")

  /** URL of the signed-in user's profile picture; empty when there is none or it is not known. */
  val pictureUrl: StateFlow<String> = _pictureUrl.asStateFlow()

  private var userId: String? = null
  private var loadJob: Job? = null

  init {
    viewModelScope.launch {
      authRepository.authState
          .map { it?.uid }
          .distinctUntilChanged()
          .collect { uid ->
            userId = uid
            loadJob?.cancel()
            _pictureUrl.value = ""
            if (uid != null) load(uid)
          }
    }
  }

  /** Reads the signed-in user's picture again. Does nothing while nobody is signed in. */
  fun refresh() {
    userId?.let(::load)
  }

  private fun load(uid: String) {
    loadJob?.cancel()
    loadJob = viewModelScope.launch {
      // A failed read (for example offline without cache) keeps the current URL, so the button
      // keeps showing the last known picture rather than going back to the icon.
      profileRepository.getProfile(uid).onSuccess { _pictureUrl.value = it.pictureUrl }
    }
  }
}
