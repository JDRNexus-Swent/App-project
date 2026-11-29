// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.session

import com.github.se.jdrnexus.model.profile.ProfileRepository
import com.github.se.jdrnexus.model.repository.AuthRepository
import com.google.firebase.firestore.FirebaseFirestore
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Stub: implemented after the failing tests. */
class PlannedSessionRepositoryFirestore(
    private val firestore: FirebaseFirestore,
    private val authRepository: AuthRepository,
    private val profileRepository: ProfileRepository,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
    private val now: () -> Instant = Instant::now,
) : PlannedSessionRepository {

  override fun observeNextSession(groupId: String): Flow<PlannedSession?> = flowOf(null)

  override fun observeNextSessions(groupIds: List<String>): Flow<List<PlannedSession>> =
      flowOf(emptyList())

  override suspend fun saveNextSession(session: PlannedSession): Result<Unit> = Result.success(Unit)

  override suspend fun cancelNextSession(groupId: String): Result<Unit> = Result.success(Unit)
}
