package me.globalscore.app.features.auth

import io.github.jan.supabase.auth.status.RefreshFailureCause
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserSession
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class SessionPresentationTest {
    private fun authenticated(token: String = "test") = SessionStatus.Authenticated(
        UserSession(accessToken = token, refreshToken = "test", expiresIn = 3600, tokenType = "bearer"),
    )

    private fun present(vararg events: SessionStatus): List<SessionStatus> =
        events.runningFold<SessionStatus, SessionStatus>(SessionStatus.Initializing, ::retainSessionDuringInitialization)

    @Test
    fun keepsTheSameAuthenticatedScreenAcrossRepeatedBackgroundTransitions() {
        val session = authenticated()
        val statuses = present(session, SessionStatus.Initializing, session, SessionStatus.Initializing)
        statuses.drop(1).forEach { assertSame(session, it) }
    }

    @Test
    fun coldStartStillInitializesUntilAuthenticationCompletes() {
        assertEquals(
            listOf(SessionStatus.Initializing, SessionStatus.Initializing),
            present(SessionStatus.Initializing),
        )
    }

    @Test
    fun signOutClearsTheRetainedSessionEvenIfInitializationFollows() {
        val signedOut = SessionStatus.NotAuthenticated(isSignOut = true)
        val statuses = present(authenticated(), SessionStatus.Initializing, signedOut, SessionStatus.Initializing)
        assertSame(signedOut, statuses[3])
        assertEquals(SessionStatus.Initializing, statuses.last())
    }

    @Test
    fun refreshFailureReplacesTheScreenAndCannotResurrectTheOldSession() {
        val failure = SessionStatus.RefreshFailure(RefreshFailureCause.NetworkError(IllegalStateException("offline")))
        val statuses = present(authenticated(), SessionStatus.Initializing, failure, SessionStatus.Initializing)
        assertSame(failure, statuses[3])
        assertEquals(SessionStatus.Initializing, statuses.last())
    }

    @Test
    fun aNewSessionReplacesTheRetainedAccountAndCredentials() {
        val updated = authenticated("updated")
        val statuses = present(authenticated(), SessionStatus.Initializing, updated, SessionStatus.Initializing)
        assertSame(updated, statuses[3])
        assertSame(updated, statuses.last())
    }
}
