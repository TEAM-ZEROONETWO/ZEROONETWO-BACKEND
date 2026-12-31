// 환경별 성능 샘플링이 오류 수집률을 바꾸지 않는지 검증한다.
package com.zeroonetwo.backend

import com.zeroonetwo.backend.common.internal.SentryConfiguration
import com.zeroonetwo.backend.common.internal.SentryDelivery
import io.sentry.Hint
import io.sentry.SamplingContext
import io.sentry.SentryEvent
import io.sentry.SentryOptions
import io.sentry.SpanContext
import io.sentry.TransactionContext
import io.sentry.protocol.Request
import io.sentry.protocol.SentryTransaction
import io.sentry.protocol.TransactionInfo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.mock.env.MockEnvironment
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.access.AuthorizationServiceException
import org.springframework.security.authentication.AuthenticationServiceException
import org.springframework.security.authentication.BadCredentialsException
import org.springframework.web.servlet.HandlerMapping

class SentryTracingTests {
    @ParameterizedTest
    @CsvSource(
        "local,local,0",
        "dev,dev,1",
        "prod,prod,0.1",
        "staging,staging,0.1",
        "demo,demo,1",
        "monitoring,prod,0.1",
        "local+dev,local,0",
        "prod+demo,prod,0.1",
    )
    fun `활성 프로필에 따라 성능만 샘플링한다`(
        profiles: String,
        expectedStage: String,
        rate: Double,
    ) {
        val environment = MockEnvironment()
        environment.setActiveProfiles("monitoring", *profiles.split('+').toTypedArray())
        val options = SentryOptions()
        SentryConfiguration().tracing(environment).configure(options)
        val context = SamplingContext(TransactionContext("GET /test", "http.server"), null, 0.5, emptyMap())
        assertEquals(expectedStage, options.environment)
        assertEquals(rate, options.tracesSampler?.sample(context))
        assertNull(options.sampleRate)
    }

    @Test
    fun `매핑 경로만 허용하고 원본 요청과 디스패치 상태를 제거한다`() {
        val options = SentryOptions()
        SentryConfiguration().tracing(MockEnvironment()).configure(options)
        val callback = requireNotNull(options.beforeSendTransaction)
        val request = MockHttpServletRequest("GET", "/users/42")
        request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/users/{id}")

        fun event(name: String) =
            SentryTransaction(name, 1.0, 2.0, mutableListOf(), emptyMap(), TransactionInfo("route")).apply {
                this.request = Request().apply { queryString = "token=secret" }
            }

        val safe = event("GET /users/{id}")
        SentryDelivery().doFilter(request, MockHttpServletResponse()) { _, _ ->
            assertNull(callback.execute(event("GET /users/42"), Hint()))
            assertSame(safe, callback.execute(safe, Hint()))
            assertNull(safe.request)
        }
        assertNull(callback.execute(safe, Hint()))
    }

    @Test
    fun `오류의 추적 식별자는 유지하고 요청과 스팬 부가 정보는 제외한다`() {
        val trace = SpanContext("http.server")
        trace.description = "private"
        trace.setData("token", "secret")
        val event = SentryEvent(IllegalStateException("hidden"))
        event.contexts.setTrace(trace)
        event.request = Request()
        val clean = requireNotNull(SentryConfiguration().sanitizeEvent().execute(event, Hint()))
        val result = requireNotNull(clean.contexts.trace)
        assertEquals(trace.traceId, result.traceId)
        assertEquals(trace.spanId, result.spanId)
        assertNull(clean.request)
        assertNull(result.description)
        assertEquals(0, result.data.size)
    }

    @Test
    fun `권한 거부와 잘못된 인증 정보는 제외하고 인증 서비스 장애는 유지한다`() {
        val callback = SentryConfiguration().sanitizeEvent()
        assertNull(callback.execute(SentryEvent(AccessDeniedException("denied")), Hint()))
        assertNull(callback.execute(SentryEvent(BadCredentialsException("bad")), Hint()))
        val authz = SentryEvent(AuthorizationServiceException("unavailable"))
        assertEquals(authz.eventId, callback.execute(authz, Hint())?.eventId)
        val failure = SentryEvent(AuthenticationServiceException("unavailable"))
        assertEquals(failure.eventId, callback.execute(failure, Hint())?.eventId)
    }
}
