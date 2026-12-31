// 보안 필터가 최종 응답을 정한 뒤 요청별 상태와 처리 시간을 한 번 기록한다.
package com.zeroonetwo.backend.common.internal

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Profile
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import org.springframework.web.servlet.HandlerMapping
import java.util.concurrent.TimeUnit

@Component
@Profile("monitoring")
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
internal class RequestSummary : OncePerRequestFilter() {
    private val log = LoggerFactory.getLogger(javaClass)
    private val startKey = "${javaClass.name}.start"

    override fun shouldNotFilterAsyncDispatch() = false

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        val start = request.getAttribute(startKey) as? Long ?: System.nanoTime()
        request.setAttribute(startKey, start)
        var failed = true
        try {
            filterChain.doFilter(request, response)
            failed = false
        } finally {
            if (!isAsyncStarted(request)) {
                val route = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE) ?: "unknown"
                val status = if (failed && !response.isCommitted && response.status < 400) 500 else response.status
                log
                    .atInfo()
                    .addKeyValue("method", request.method)
                    .addKeyValue("route", route.toString())
                    .addKeyValue("status", status)
                    .addKeyValue("durationMs", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start))
                    .log("http.request")
            }
        }
    }
}
