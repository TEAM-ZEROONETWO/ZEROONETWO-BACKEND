// 서버가 기동되고 API 문서와 인증 규칙이 정상적으로 동작하는지 검증한다.
package com.zeroonetwo.backend;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
		"spring.jpa.hibernate.ddl-auto=create-drop",
		"spring.security.user.name=test-user",
		"spring.security.user.password=test-password"
})
@Import(BackendApplicationTests.TestController.class)
@AutoConfigureMockMvc
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class BackendApplicationTests {

	@Autowired
	MockMvc mvc;

	@Test
	void apiDocumentationIsPublic() throws Exception {
		mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
		mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
				.andExpect(jsonPath("$.openapi").exists());
	}

	@Test
	void otherRequestsRequireAuthentication() throws Exception {
		mvc.perform(get("/api/private")).andExpect(status().isUnauthorized());
	}

	@ParameterizedTest
	@EnumSource(value = RequestMethod.class, names = {"POST", "PUT", "DELETE"})
	void authenticatedWriteSucceedsWithoutCsrfToken(RequestMethod method) throws Exception {
		mvc.perform(request(method.asHttpMethod(), "/api/private").with(httpBasic("test-user", "test-password")))
				.andExpect(status().isOk())
				.andExpect(content().string("ok"));
	}

	@Test
	void postRequiresValidCredentials() throws Exception {
		mvc.perform(post("/api/private")).andExpect(status().isUnauthorized());
		mvc.perform(post("/api/private").with(httpBasic("test-user", "wrong")))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void onlyErrorDispatchCanReachErrorHandlerAnonymously() throws Exception {
		mvc.perform(get("/error")).andExpect(status().isUnauthorized());
		mvc.perform(get("/error").with(request -> {
			request.setDispatcherType(DispatcherType.ERROR);
			return request;
		}).requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 403))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.status").value(403));
	}

	@RestController
	static class TestController {

		@RequestMapping(path = "/api/private", method = {RequestMethod.POST, RequestMethod.PUT, RequestMethod.DELETE})
		String write() {
			return "ok";
		}
	}
}
