// 외부 오류 보고에는 요청 정보와 예외 메시지를 제외하고 호출 위치만 남긴다.
package com.zeroonetwo.backend.common.internal

import io.sentry.Sentry
import io.sentry.SentryEvent
import io.sentry.SentryOptions
import io.sentry.SpanContext
import io.sentry.protocol.SentrySpan
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Profile
import org.springframework.core.env.Environment
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.access.AuthorizationServiceException
import org.springframework.security.authentication.AuthenticationServiceException
import org.springframework.security.core.AuthenticationException

@Configuration(proxyBeanMethods = false)
@Profile("monitoring")
class SentryConfiguration {
    @Bean
    fun tracing(environment: Environment): Sentry.OptionsConfiguration<SentryOptions> {
        val stage = TraceStage.from(environment.activeProfiles.toSet())
        return Sentry.OptionsConfiguration { options ->
            options.environment = stage.name.lowercase()
            options.tracesSampler = SentryOptions.TracesSamplerCallback { stage.rate }
            options.beforeSendTransaction =
                SentryOptions.BeforeSendTransactionCallback { transaction, _ ->
                    if (!SentryDelivery.acceptRoute(transaction.transaction)) return@BeforeSendTransactionCallback null
                    transaction.apply {
                        // 자동 생성된 하위 스팬에는 SQL이나 외부 URL이 포함될 수 있다.
                        spans.replaceAll { span ->
                            SentrySpan(
                                span.startTimestamp,
                                span.timestamp,
                                span.traceId,
                                span.spanId,
                                span.parentSpanId,
                                span.op,
                                null,
                                span.status,
                                span.origin,
                                emptyMap(),
                                emptyMap(),
                                emptyMap(),
                            )
                        }
                        request = null
                        user = null
                        breadcrumbs = null
                        extras = null
                        tags = null
                        val trace = contexts.trace
                        contexts.clear()
                        trace?.let {
                            it.data.clear()
                            it.tags.clear()
                            it.description = null
                            contexts.setTrace(it)
                        }
                    }
                }
        }
    }

    @Bean
    fun sanitizeEvent() =
        SentryOptions.BeforeSendCallback { event, _ ->
            val cause = event.throwable
            val denied = cause is AccessDeniedException && cause !is AuthorizationServiceException
            val unauthenticated = cause is AuthenticationException && cause !is AuthenticationServiceException
            if (denied || unauthenticated) {
                return@BeforeSendCallback null
            }
            SentryDelivery.markPending()
            SentryEvent(event.timestamp).apply {
                eventId = event.eventId
                level = event.level
                environment = event.environment
                release = event.release
                event.contexts.trace?.let { trace ->
                    val ids = SpanContext(trace.traceId, trace.spanId, trace.operation, trace.parentSpanId, null)
                    ids.data.clear()
                    contexts.setTrace(ids)
                }
                exceptions = event.exceptions?.onEach { it.value = null }
            }
        }
}

internal enum class TraceStage(
    val rate: Double,
) {
    LOCAL(0.0),
    DEV(1.0),
    PROD(0.1),
    STAGING(0.1),
    DEMO(1.0),
    ;

    companion object {
        fun from(profiles: Set<String>): TraceStage =
            when {
                "local" in profiles -> LOCAL
                "prod" in profiles -> PROD
                "staging" in profiles -> STAGING
                "demo" in profiles -> DEMO
                "dev" in profiles -> DEV
                else -> PROD
            }
    }
}
