// 서버가 기동되고 API 문서와 인증 규칙이 정상적으로 동작하는지 검증한다.
package com.zeroonetwo.backend;

import com.zeroonetwo.backend.common.ApiResponse;
import com.zeroonetwo.backend.common.BusinessException;
import com.zeroonetwo.backend.common.ErrorCode;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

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
				.andExpect(jsonPath("$.openapi").exists())
				.andExpect(jsonPath("$.paths['/api/private'].post.responses['401'].content['application/json'].schema['$ref']")
						.value("#/components/schemas/ApiFailure"))
				.andExpect(jsonPath("$.components.schemas.ApiFailure.properties.error.properties.code.type")
						.value("integer"))
				.andExpect(jsonPath("$.components.schemas.ApiFailure.properties.data.type").value("null"))
				.andExpect(jsonPath("$.components.schemas.ApiResponseItem.properties.data['$ref']").value("#/components/schemas/Item"))
				.andExpect(jsonPath("$.components.schemas.ApiResponseItem.properties.data.type").doesNotExist())
				.andExpect(jsonPath("$.components.schemas.ApiResponseItem.properties.error.type").value("null"))
				.andExpect(jsonPath("$.components.schemas.ApiResponseVoid.properties.data.type").value("null"));
	}

	@Test
	void otherRequestsRequireAuthentication() throws Exception {
		mvc.perform(get("/api/private")).andExpect(status().isUnauthorized())
				.andExpect(header().exists("WWW-Authenticate"))
				.andExpect(failure(40101));
	}

	@ParameterizedTest
	@EnumSource(value = RequestMethod.class, names = {"POST", "PUT", "DELETE"})
	void authenticatedWriteSucceedsWithoutCsrfToken(RequestMethod method) throws Exception {
		mvc.perform(request(method.asHttpMethod(), "/api/private").with(httpBasic("test-user", "test-password")))
				.andExpect(status().isOk())
				.andExpect(content().json("""
						{"success":true,"data":null,"error":null}
						""", JsonCompareMode.STRICT));
	}

	@Test
	void postRequiresValidCredentials() throws Exception {
		mvc.perform(post("/api/private")).andExpect(status().isUnauthorized())
				.andExpect(header().exists("WWW-Authenticate"))
				.andExpect(failure(40101));
		mvc.perform(post("/api/private").with(httpBasic("test-user", "wrong")))
				.andExpect(status().isUnauthorized())
				.andExpect(header().exists("WWW-Authenticate"))
				.andExpect(failure(40101));
	}

	@Test
	void onlyErrorDispatchCanReachErrorHandlerAnonymously() throws Exception {
		mvc.perform(get("/error")).andExpect(status().isUnauthorized())
				.andExpect(header().exists("WWW-Authenticate"))
				.andExpect(failure(40101));
		mvc.perform(get("/error").with(request -> {
			request.setDispatcherType(DispatcherType.ERROR);
			return request;
		}).requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 403))
				.andExpect(status().isForbidden())
				.andExpect(failure(40301));
	}

	private static ResultMatcher failure(int code) {
		return result -> {
			jsonPath("$.success").value(false).match(result);
			jsonPath("$.data").hasJsonPath().match(result);
			jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()).match(result);
			jsonPath("$.error.code").isNumber().match(result);
			jsonPath("$.error.code").value(code).match(result);
			jsonPath("$.error.message").isNotEmpty().match(result);
		};
	}

	@Test
	@WithMockUser
	void objectAndArrayRetainNullError() throws Exception {
		mvc.perform(post("/api/items").contentType(MediaType.APPLICATION_JSON).content("""
				{"name":"test"}
				""")).andExpect(status().isOk()).andExpect(content().json("""
				{"success":true,"data":{"name":"test"},"error":null}
				""", JsonCompareMode.STRICT));
		mvc.perform(get("/api/items").param("limit", "1")).andExpect(status().isOk())
				.andExpect(content().json("""
						{"success":true,"data":[],"error":null}
						""", JsonCompareMode.STRICT));
	}

	@Test
	@WithMockUser
	void invalidRequestsHaveDistinctCodes() throws Exception {
		mvc.perform(post("/api/items").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest()).andExpect(failure(40001));
		mvc.perform(post("/api/items").contentType(MediaType.APPLICATION_JSON).content("{"))
				.andExpect(status().isBadRequest()).andExpect(failure(40002));
		mvc.perform(get("/api/items")).andExpect(status().isBadRequest()).andExpect(failure(40003));
		mvc.perform(get("/api/items").param("limit", "x"))
				.andExpect(status().isBadRequest()).andExpect(failure(40001));
		mvc.perform(get("/api/missing")).andExpect(status().isNotFound()).andExpect(failure(40401));
		mvc.perform(get("/api/private")).andExpect(status().isMethodNotAllowed())
				.andExpect(header().exists("Allow")).andExpect(failure(40501));
	}

	@Test
	@WithMockUser
	void unsupportedMediaTypesKeepHttpStatus() throws Exception {
		mvc.perform(post("/api/items").contentType(MediaType.TEXT_PLAIN).content("test"))
				.andExpect(status().isUnsupportedMediaType()).andExpect(failure(41501));
		mvc.perform(get("/api/items").param("limit", "1").accept(MediaType.IMAGE_PNG))
				.andExpect(status().isNotAcceptable()).andExpect(failure(40601));
	}

	@Test
	@WithMockUser
	void exceptionsPreserveDomainCodesAndHideInternalDetails() throws Exception {
		mvc.perform(get("/api/conflict")).andExpect(status().isConflict())
				.andExpect(content().json("""
						{"success":false,"data":null,"error":{"code":71001,"message":"이미 등록된 항목입니다."}}
						""", JsonCompareMode.STRICT));
		mvc.perform(get("/api/denied")).andExpect(status().isForbidden()).andExpect(failure(40301));
		mvc.perform(get("/api/unexpected")).andExpect(status().isInternalServerError())
				.andExpect(content().json("""
						{"success":false,"data":null,"error":{"code":50001,"message":"서버 내부 오류가 발생했습니다."}}
						""", JsonCompareMode.STRICT));
	}

	@Test
	@WithMockUser
	void annotatedExceptionPreservesStatusWithoutExposingReason() throws Exception {
		mvc.perform(get("/api/not-found")).andExpect(status().isNotFound())
				.andExpect(failure(40401))
				.andExpect(jsonPath("$.error.message").value("요청한 리소스를 찾을 수 없습니다."));
	}

	@ParameterizedTest
	@CsvSource({"400,40000", "418,40000", "429,42901", "503,50301", "504,50001"})
	@WithMockUser
	void statusErrorsKeepHttpStatusAndUseExplicitDefaults(int httpStatus, int code) throws Exception {
		mvc.perform(get("/api/status").param("status", String.valueOf(httpStatus)))
				.andExpect(status().is(httpStatus)).andExpect(failure(code));
	}

	@Test
	void documentedFailuresKeepDescriptionsAndExplicitSchemas() throws Exception {
		String responses = "$.paths['/api/conflict'].get.responses";
		mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
				.andExpect(jsonPath(responses + "['400'].description").value("항목 입력 오류"))
				.andExpect(jsonPath(responses + "['400'].content['application/json'].schema['$ref']")
						.value("#/components/schemas/ApiFailure"))
				.andExpect(jsonPath(responses + "['400'].content['*/*']").doesNotExist())
				.andExpect(jsonPath(responses + "['409'].content['application/json'].schema['$ref']")
						.value("#/components/schemas/ApiFailure"))
				.andExpect(jsonPath(responses + "['422'].content['application/json'].schema['$ref']")
						.value("#/components/schemas/ApiResponseItemFailure"));
	}

	@ResponseStatus(value = HttpStatus.NOT_FOUND, reason = "internal reason")
	static class ItemNotFoundException extends RuntimeException {
	}

	@Schema(name = "ApiResponseItemFailure")
	record ItemFailure(String detail) {
	}

	record Item(@NotBlank String name) {
	}

	record ItemError(HttpStatus status, int code, String message) implements ErrorCode {
        public int getCode() { return code; }
        public HttpStatus getStatus() { return status; }
        public String getMessage() { return message; }
	}

	@RestController
	static class TestController {

		@RequestMapping(path = "/api/private", method = {RequestMethod.POST, RequestMethod.PUT, RequestMethod.DELETE})
		ApiResponse<Void> write() {
			return ApiResponse.Companion.empty();
		}

		@PostMapping("/api/items")
		ApiResponse<Item> create(@Valid @RequestBody Item item) {
			return ApiResponse.Companion.success(item);
		}

		@GetMapping("/api/items")
		ApiResponse<List<Item>> list(@RequestParam int limit) {
			return ApiResponse.Companion.success(List.of());
		}

		@GetMapping("/api/not-found")
		ApiResponse<Void> notFound() {
			throw new ItemNotFoundException();
		}

		@GetMapping("/api/status")
		ApiResponse<Void> status(@RequestParam int status) {
			throw new ResponseStatusException(HttpStatus.valueOf(status));
		}

		@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "항목 입력 오류")
		@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "이미 등록된 항목")
		@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "422", description = "항목 오류",
				content = @Content(mediaType = "application/json", schema = @Schema(implementation = ItemFailure.class)))
		@GetMapping("/api/conflict")
		ApiResponse<Void> conflict() {
			throw new BusinessException(new ItemError(HttpStatus.CONFLICT, 71001, "이미 등록된 항목입니다."));
		}

		@GetMapping("/api/denied")
		ApiResponse<Void> denied() {
			throw new AccessDeniedException("denied");
		}

		@GetMapping("/api/unexpected")
		ApiResponse<Void> unexpected() {
			throw new IllegalStateException("internal details");
		}
	}
}
