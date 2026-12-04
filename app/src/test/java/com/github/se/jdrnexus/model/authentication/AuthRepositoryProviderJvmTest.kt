// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.authentication

import io.mockk.mockk
import org.junit.After
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * [AuthRepositoryProvider] on a plain JVM, without Android or Firebase: building the Firebase
 * repository fails here, so these tests fail if a replaced provider still builds it.
 */
class AuthRepositoryProviderJvmTest {

  @After
  fun tearDown() {
    AuthRepositoryProvider.resetToFirebase()
  }

  @Test
  fun aReplacedRepositoryIsUsedWithoutBuildingTheFirebaseOne() {
    val fake = mockk<AuthRepository>()

    AuthRepositoryProvider.repository = fake

    assertSame(fake, AuthRepositoryProvider.repository)
  }
}
