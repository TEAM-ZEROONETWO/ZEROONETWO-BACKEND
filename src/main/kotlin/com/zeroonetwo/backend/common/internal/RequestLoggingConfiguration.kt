// CloudWatch에서 MVC 처리 시간과 상태를 집계하도록 경로 패턴만 기록한다.
package com.zeroonetwo.backend.common.internal

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Profile
import org.springframework.web.servlet.HandlerInterceptor
import org.springframework.web.servlet.HandlerMapping
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer
import java.util.concurrent.TimeUnit

@Configuration(proxyBeanMethods = false)
@Profile("monitoring")
class RequestLoggingConfiguration : WebMvcConfigurer {
    override fun addInterceptors(registry: InterceptorRegistry) {
        registry.addInterceptor(RequestSummary()).excludePathPatterns("/error")
    }
}

private class RequestSummary : HandlerInterceptor {
    private val log = LoggerFactory.getLogger(javaClass)
    private val startKey = "${javaClass.name}.start"

    override fun preHandle(
        request: HttpServletRequest,
        response: HttpServletResponse,
        handler: Any,
    ): Boolean {
        if (request.getAttribute(startKey) == null) {
            request.setAttribute(startKey, System.nanoTime())
        }
        return true
    }

    override fun afterCompletion(
        request: HttpServletRequest,
        response: HttpServletResponse,
        handler: Any,
        ex: Exception?,
    ) {
        val start = request.getAttribute(startKey) as? Long ?: return
        val route = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE) ?: "unknown"
        log
            .atInfo()
            .addKeyValue("method", request.method)
            .addKeyValue("route", route.toString())
            .addKeyValue("status", response.status)
            .addKeyValue("durationMs", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start))
            .log("http.request")
    }
}
