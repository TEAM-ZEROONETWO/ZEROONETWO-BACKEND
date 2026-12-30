// 외부 오류 보고에는 요청 정보와 예외 메시지를 제외하고 호출 위치만 남긴다.
package com.zeroonetwo.backend.common.internal

import io.sentry.SentryEvent
import io.sentry.SentryOptions
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Profile

@Configuration(proxyBeanMethods = false)
@Profile("monitoring")
class SentryConfiguration {
    @Bean
    fun sanitizeEvent() =
        SentryOptions.BeforeSendCallback { event, _ ->
            SentryEvent(event.timestamp).apply {
                eventId = event.eventId
                level = event.level
                environment = event.environment
                release = event.release
                exceptions = event.exceptions?.onEach { it.value = null }
            }
        }
}
