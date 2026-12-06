// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import com.github.se.jdrnexus.model.authentication.AuthError
import com.github.se.jdrnexus.model.authentication.AuthRepository
import com.github.se.jdrnexus.model.authentication.AuthResult
import com.github.se.jdrnexus.model.authentication.AuthUser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * [AuthRepository] whose signed-in user is driven by hand: set [currentUser] to sign a user in, out
 * or switch accounts. Like the Firebase one, [authState] emits the current user first. Signing in
 * and up is not used by the tests that share it and fails.
 */
class FakeAuthRepository(user: AuthUser? = null) : AuthRepository {
  val currentUser = MutableStateFlow(user)

  override val authState: Flow<AuthUser?> = currentUser

  override suspend fun signUpWithEmail(
      email: String,
      password: String,
      username: String,
  ): AuthResult<AuthUser> = AuthResult.Failure(AuthError.UNKNOWN)

  override suspend fun signInWithEmail(email: String, password: String): AuthResult<AuthUser> =
      AuthResult.Failure(AuthError.UNKNOWN)

  override suspend fun signInWithGoogle(idToken: String): AuthResult<AuthUser> =
      AuthResult.Failure(AuthError.UNKNOWN)

  override suspend fun signOut(): AuthResult<Unit> {
    currentUser.value = null
    return AuthResult.Success(Unit)
  }
}
