// Sentry 자동 필터가 이벤트를 큐에 넣은 뒤 해당 디스패치에서 한 번만 전송을 기다린다.
package com.zeroonetwo.backend.common.internal

import io.sentry.Sentry
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.context.annotation.Profile
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import org.springframework.web.servlet.HandlerMapping

@Component
@Profile("monitoring")
@Order(Ordered.HIGHEST_PRECEDENCE)
internal class SentryDelivery : OncePerRequestFilter() {
    override fun shouldNotFilterAsyncDispatch() = false

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        current.set(request)
        try {
            filterChain.doFilter(request, response)
        } finally {
            current.remove()
            if (request.getAttribute(PENDING) == true) {
                request.removeAttribute(PENDING)
                Sentry.flush(500L)
            }
        }
    }

    companion object {
        private const val PENDING = "com.zeroonetwo.backend.sentryPending"
        private val current = ThreadLocal<HttpServletRequest>()

        fun markPending() {
            current.get()?.setAttribute(PENDING, true)
        }

        fun acceptRoute(name: String?): Boolean {
            val request = current.get() ?: return false
            val route = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE) ?: return false
            if (name != "${request.method} $route") return false
            markPending()
            return true
        }
    }
}
