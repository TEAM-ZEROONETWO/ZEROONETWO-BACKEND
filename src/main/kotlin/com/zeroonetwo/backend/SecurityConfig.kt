// API 문서는 공개하고 나머지 요청에는 인증을 요구한다.
package com.zeroonetwo.backend

import com.zeroonetwo.backend.common.ApiResponse
import com.zeroonetwo.backend.common.CommonErrorCode
import jakarta.servlet.DispatcherType
import jakarta.servlet.http.HttpServletResponse
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.AuthenticationEntryPoint
import org.springframework.security.web.SecurityFilterChain
import tools.jackson.databind.ObjectMapper

@Configuration(proxyBeanMethods = false)
class SecurityConfig(
    private val mapper: ObjectMapper,
) {
    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        val unauthorized =
            AuthenticationEntryPoint { _, response, _ ->
                response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Basic realm=\"Realm\"")
                writeError(response, CommonErrorCode.UNAUTHORIZED)
            }
        return http
            .csrf { it.disable() }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .authorizeHttpRequests {
                it
                    .dispatcherTypeMatchers(DispatcherType.ERROR)
                    .permitAll()
                    .requestMatchers(
                        "/swagger-ui.html",
                        "/swagger-ui/**",
                        "/v3/api-docs",
                        "/v3/api-docs/**",
                        "/v3/api-docs.yaml",
                    ).permitAll()
                    .anyRequest()
                    .authenticated()
            }.exceptionHandling {
                it
                    .authenticationEntryPoint(unauthorized)
                    .accessDeniedHandler { _, response, _ -> writeError(response, CommonErrorCode.FORBIDDEN) }
            }.httpBasic { it.authenticationEntryPoint(unauthorized) }
            .build()
    }

    private fun writeError(
        response: HttpServletResponse,
        error: CommonErrorCode,
    ) {
        response.status = error.status.value()
        response.contentType = MediaType.APPLICATION_JSON_VALUE
        mapper.writeValue(response.outputStream, ApiResponse.failure(error))
    }
}
