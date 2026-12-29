// API 문서는 공개하고 나머지 요청에는 인증을 요구한다.
package com.zeroonetwo.backend;

import com.zeroonetwo.backend.common.ApiResponse;
import com.zeroonetwo.backend.common.CommonErrorCode;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

@Configuration(proxyBeanMethods = false)
class SecurityConfig {

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectMapper mapper) throws Exception {
		AuthenticationEntryPoint unauthorized = (request, response, exception) -> {
			response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Basic realm=\"Realm\"");
			writeError(response, mapper, CommonErrorCode.UNAUTHORIZED);
		};
		return http
				.csrf(csrf -> csrf.disable())
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(auth -> auth
						.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
						.requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs",
								"/v3/api-docs/**", "/v3/api-docs.yaml").permitAll()
						.anyRequest().authenticated())
				.exceptionHandling(errors -> errors.authenticationEntryPoint(unauthorized)
						.accessDeniedHandler((request, response, exception) ->
								writeError(response, mapper, CommonErrorCode.FORBIDDEN)))
				.httpBasic(basic -> basic.authenticationEntryPoint(unauthorized))
				.build();
	}

	private void writeError(HttpServletResponse response, ObjectMapper mapper, CommonErrorCode error)
			throws IOException {
		response.setStatus(error.status().value());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		mapper.writeValue(response.getOutputStream(), ApiResponse.failure(error));
	}
}
