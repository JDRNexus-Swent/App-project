// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import android.net.Uri
import com.github.se.jdrnexus.model.profile.ProfileRepository
import com.github.se.jdrnexus.model.profile.ProfileRepositoryFirestore.Companion.BLANK_USER_ID_MESSAGE
import com.github.se.jdrnexus.model.profile.ProfileStats
import com.github.se.jdrnexus.model.profile.UserProfile
import kotlinx.coroutines.CompletableDeferred

/**
 * Fake [ProfileRepository] for ViewModel and navigation tests. Returns the configured results,
 * starting from [savedProfile], [stats] and [pictureUrl], and records every request; a non-null
 * [gate] holds the operation until completed. [getProfiles] answers from [savedProfiles] like the
 * real repository: only the requested users who have a saved profile (a non-blank username) and are
 * not in [unreadableProfileIds]; a failure when one id is blank, when every requested profile is
 * unreadable, or with [profilesError] when set.
 */
internal class FakeProfileRepository(
    savedProfile: UserProfile = LOADED_PROFILE,
    stats: ProfileStats = LOADED_PROFILE_STATE.stats,
    pictureUrl: String = "https://example.com/profile.png",
) : ProfileRepository {
  var profileResult: Result<UserProfile> = Result.success(savedProfile)
  var statsResult: Result<ProfileStats> = Result.success(stats)
  var updateResult: Result<Unit> = Result.success(Unit)
  var uploadResult: Result<String> = Result.success(pictureUrl)
  var gate: CompletableDeferred<Unit>? = null
  /** The saved profiles of other users, keyed by user id, that [getProfiles] can return. */
  var savedProfiles: Map<String, UserProfile> = emptyMap()
  /** When set, no profile can be read: [getProfiles] fails with it for any non-empty request. */
  var profilesError: Exception? = null
  /** The user ids whose profile cannot be read: [getProfiles] leaves them out. */
  var unreadableProfileIds: Set<String> = emptySet()

  val profileRequests = mutableListOf<String>()
  /** The user id of each [getProfileStats] call; only the Profile screen reads the stats. */
  val statsRequests = mutableListOf<String>()
  /** The user ids of each [getProfiles] call, in call order. */
  val getProfilesRequests = mutableListOf<List<String>>()
  val updates = mutableListOf<Triple<String, String, String>>()
  val uploads = mutableListOf<Pair<String, Uri>>()

  override suspend fun getProfile(userId: String): Result<UserProfile> {
    profileRequests.add(userId)
    gate?.await()
    return profileResult
  }

  override suspend fun getProfiles(userIds: List<String>): Result<Map<String, UserProfile>> {
    getProfilesRequests.add(userIds)
    gate?.await()
    // Same failures and filtering as ProfileRepositoryFirestore.getProfiles.
    if (userIds.any { it.isBlank() }) {
      return Result.failure(IllegalArgumentException(BLANK_USER_ID_MESSAGE))
    }
    val readable = userIds.filter { it !in unreadableProfileIds }
    // Like the real repository, an empty request reads nothing, so it cannot fail.
    if (userIds.isNotEmpty() && (profilesError != null || readable.isEmpty())) {
      return Result.failure(profilesError ?: IllegalStateException(UNREADABLE_PROFILES_MESSAGE))
    }
    return Result.success(
        savedProfiles.filter { (userId, profile) ->
          userId in readable && profile.username.isNotBlank()
        }
    )
  }

  override suspend fun updateProfile(
      userId: String,
      username: String,
      bio: String,
  ): Result<Unit> {
    updates.add(Triple(userId, username, bio))
    gate?.await()
    return updateResult
  }

  override suspend fun uploadProfilePicture(userId: String, image: Uri): Result<String> {
    uploads.add(userId to image)
    gate?.await()
    return uploadResult
  }

  override suspend fun getProfileStats(userId: String): Result<ProfileStats> {
    statsRequests.add(userId)
    return statsResult
  }

  private companion object {
    const val UNREADABLE_PROFILES_MESSAGE = "No profile could be read."
  }
}
