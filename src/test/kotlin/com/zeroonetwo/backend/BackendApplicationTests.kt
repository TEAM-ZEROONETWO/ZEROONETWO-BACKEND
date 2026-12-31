// 서버가 기동되고 API 문서와 인증 규칙이 정상적으로 동작하는지 검증한다.
package com.zeroonetwo.backend

import com.zeroonetwo.backend.common.ApiResponse
import com.zeroonetwo.backend.common.BusinessException
import com.zeroonetwo.backend.common.ErrorCode
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.servlet.DispatcherType
import jakarta.servlet.RequestDispatcher
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import kotlinx.coroutines.delay
import org.hamcrest.Matchers.containsInAnyOrder
import org.hamcrest.Matchers.hasItem
import org.hamcrest.Matchers.nullValue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.EnumSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.test.context.support.WithMockUser
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic
import org.springframework.test.json.JsonCompareMode
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.ResultMatcher
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.request
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestMethod
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import io.swagger.v3.oas.annotations.responses.ApiResponse as SwaggerResponse

@SpringBootTest(
    properties = [
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.security.user.name=test-user",
        "spring.security.user.password=test-password",
    ],
)
@Import(BackendApplicationTests.TestController::class)
@AutoConfigureMockMvc
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class BackendApplicationTests
    @Autowired
    constructor(
        private val mvc: MockMvc,
    ) {
        @Test
        fun `API 문서는 인증 없이 조회할 수 있다`() {
            mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk())
            mvc
                .perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").exists())
                .andExpect(
                    jsonPath("$.paths['/api/private'].post.responses['401'].content['application/json'].schema['\$ref']")
                        .value("#/components/schemas/ApiFailure"),
                ).andExpect(
                    jsonPath("$.components.schemas.ApiFailure.properties.error.properties.code.type")
                        .value("integer"),
                ).andExpect(jsonPath("$.components.schemas.ApiFailure.properties.data.type").value("null"))
                .andExpect(jsonPath("$.components.schemas.ApiResponseItem.properties.data['\$ref']").value("#/components/schemas/Item"))
                .andExpect(jsonPath("$.components.schemas.ApiResponseItem.properties.data.type").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.ApiResponseItem.properties.error.type").value("null"))
                .andExpect(jsonPath("$.components.schemas.ApiResponseListItem.properties.data.type").value("array"))
                .andExpect(jsonPath("$.components.schemas.ApiResponseVoid.properties.data.type").value("null"))
        }

        @Test
        fun `일반 요청에는 인증이 필요하다`() {
            mvc
                .perform(get("/api/private"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("WWW-Authenticate"))
                .andExpect(failure(40101))
        }

        @ParameterizedTest
        @EnumSource(value = RequestMethod::class, names = ["POST", "PUT", "DELETE"])
        fun `인증한 쓰기 요청은 CSRF 토큰 없이 성공한다`(method: RequestMethod) {
            mvc
                .perform(request(method.asHttpMethod(), "/api/private").with(httpBasic("test-user", "test-password")))
                .andExpect(status().isOk())
                .andExpect(content().json("""{"success":true,"data":null,"error":null}""", JsonCompareMode.STRICT))
        }

        @Test
        fun `POST 요청은 유효한 인증 정보가 필요하다`() {
            mvc
                .perform(post("/api/private"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("WWW-Authenticate"))
                .andExpect(failure(40101))
            mvc
                .perform(post("/api/private").with(httpBasic("test-user", "wrong")))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("WWW-Authenticate"))
                .andExpect(failure(40101))
        }

        @Test
        fun `오류 디스패치만 익명으로 오류 처리기에 접근한다`() {
            mvc
                .perform(get("/error"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("WWW-Authenticate"))
                .andExpect(failure(40101))
            mvc
                .perform(
                    get(
                        "/error",
                    ).with { it.apply { dispatcherType = DispatcherType.ERROR } }.requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 403),
                ).andExpect(status().isForbidden())
                .andExpect(failure(40301))
        }

        private fun failure(code: Int) =
            ResultMatcher { result ->
                jsonPath("$.success").value(false).match(result)
                jsonPath("$.data").hasJsonPath().match(result)
                jsonPath("$.data").value(nullValue()).match(result)
                jsonPath("$.error.code").isNumber().match(result)
                jsonPath("$.error.code").value(code).match(result)
                jsonPath("$.error.message").isNotEmpty().match(result)
            }

        @Test
        @WithMockUser
        fun `객체와 배열 응답에서 error 필드는 null이다`() {
            mvc
                .perform(
                    post("/api/items").contentType(MediaType.APPLICATION_JSON).content("""{"name":"test"}"""),
                ).andExpect(
                    status().isOk(),
                ).andExpect(content().json("""{"success":true,"data":{"name":"test"},"error":null}""", JsonCompareMode.STRICT))
            mvc
                .perform(get("/api/items").param("limit", "1"))
                .andExpect(status().isOk())
                .andExpect(content().json("""{"success":true,"data":[],"error":null}""", JsonCompareMode.STRICT))
        }

        @Test
        @WithMockUser
        fun `잘못된 요청을 오류 코드로 구분한다`() {
            mvc
                .perform(post("/api/items").contentType(MediaType.APPLICATION_JSON).content("""{"name":null}"""))
                .andExpect(status().isBadRequest())
                .andExpect(failure(40001))
            mvc
                .perform(post("/api/items").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(failure(40001))
            mvc
                .perform(post("/api/items").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(failure(40002))
            mvc.perform(get("/api/items")).andExpect(status().isBadRequest()).andExpect(failure(40003))
            mvc
                .perform(get("/api/items").param("limit", "x"))
                .andExpect(status().isBadRequest())
                .andExpect(failure(40001))
            mvc.perform(get("/api/missing")).andExpect(status().isNotFound()).andExpect(failure(40401))
            mvc
                .perform(get("/api/private"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().exists("Allow"))
                .andExpect(failure(40501))
        }

        @Test
        @WithMockUser
        fun `지원하지 않는 미디어 타입의 HTTP 상태를 유지한다`() {
            mvc
                .perform(post("/api/items").contentType(MediaType.TEXT_PLAIN).content("test"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(failure(41501))
            mvc
                .perform(get("/api/items").param("limit", "1").accept(MediaType.IMAGE_PNG))
                .andExpect(status().isNotAcceptable())
                .andExpect(failure(40601))
        }

        @Test
        @WithMockUser
        fun `도메인 오류 코드를 보존하고 내부 오류 정보는 숨긴다`() {
            mvc
                .perform(get("/api/conflict"))
                .andExpect(status().isConflict())
                .andExpect(
                    content().json(
                        """{"success":false,"data":null,"error":{"code":71001,"message":"이미 등록된 항목입니다."}}""",
                        JsonCompareMode.STRICT,
                    ),
                )
            mvc.perform(get("/api/denied")).andExpect(status().isForbidden()).andExpect(failure(40301))
            mvc
                .perform(get("/api/unexpected"))
                .andExpect(status().isInternalServerError())
                .andExpect(
                    content().json(
                        """{"success":false,"data":null,"error":{"code":50001,"message":"서버 내부 오류가 발생했습니다."}}""",
                        JsonCompareMode.STRICT,
                    ),
                )
        }

        @Test
        @WithMockUser
        fun `예외에 지정한 상태를 유지하고 사유를 숨긴다`() {
            mvc
                .perform(get("/api/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(failure(40401))
                .andExpect(jsonPath("$.error.message").value("요청한 리소스를 찾을 수 없습니다."))
        }

        @ParameterizedTest
        @CsvSource("400,40000", "418,40000", "429,42901", "503,50301", "504,50001")
        @WithMockUser
        fun `HTTP 상태에 맞는 기본 오류 코드를 반환한다`(
            httpStatus: Int,
            code: Int,
        ) {
            mvc
                .perform(get("/api/status").param("status", httpStatus.toString()))
                .andExpect(status().`is`(httpStatus))
                .andExpect(failure(code))
        }

        @Test
        fun `오류 응답의 설명과 명시한 스키마를 유지한다`() {
            val responses = "$.paths['/api/conflict'].get.responses"
            mvc
                .perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$responses['400'].description").value("항목 입력 오류"))
                .andExpect(
                    jsonPath("$responses['400'].content['application/json'].schema['\$ref']")
                        .value("#/components/schemas/ApiFailure"),
                ).andExpect(jsonPath("$responses['400'].content['*/*']").doesNotExist())
                .andExpect(
                    jsonPath("$responses['409'].content['application/json'].schema['\$ref']")
                        .value("#/components/schemas/ApiFailure"),
                ).andExpect(
                    jsonPath("$responses['422'].content['application/json'].schema['\$ref']")
                        .value("#/components/schemas/ApiResponseItemFailure"),
                )
        }

        @Test
        fun `항목 이름은 OpenAPI에서도 null을 허용하지 않는 필수 문자열이다`() {
            mvc
                .perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.schemas.Item.required").value(hasItem("name")))
                .andExpect(jsonPath("$.components.schemas.Item.properties.name.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.Item.properties.name.minLength").value(1))
        }

        @Test
        @WithMockUser
        fun `OpenAPI는 실제 응답의 isDone 이름과 필수 필드를 유지한다`() {
            mvc
                .perform(get("/api/item-status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.isDone").value(true))
                .andExpect(jsonPath("$.data.done").doesNotHaveJsonPath())

            val schema = "$.components.schemas.ItemStatus"
            mvc
                .perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$schema.properties.isDone.type").value("boolean"))
                .andExpect(jsonPath("$schema.properties.done").doesNotExist())
                .andExpect(jsonPath("$schema.required").value(containsInAnyOrder("id", "isDone")))
        }

        @ParameterizedTest
        @WithMockUser
        @ValueSource(
            strings = [
                """{"enabled":false}""",
                """{"count":null,"enabled":false}""",
                """{"count":0}""",
                """{"count":0,"enabled":null}""",
            ],
        )
        fun `필수 숫자와 불리언의 누락과 null은 입력 오류다`(body: String) {
            mvc
                .perform(post("/api/options").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(failure(40001))
        }

        @Test
        @WithMockUser
        fun `숫자와 불리언은 0과 false를 허용하고 잘못된 타입은 본문 오류로 처리한다`() {
            mvc
                .perform(post("/api/options").contentType(MediaType.APPLICATION_JSON).content("""{"count":0,"enabled":false}"""))
                .andExpect(status().isOk())
            mvc
                .perform(post("/api/options").contentType(MediaType.APPLICATION_JSON).content("""{"count":"x","enabled":false}"""))
                .andExpect(status().isBadRequest())
                .andExpect(failure(40002))
        }

        private fun performAsync(path: String): ResultActions {
            val result =
                mvc
                    .perform(get(path).with(httpBasic("test-user", "test-password")))
                    .andExpect(request().asyncStarted())
                    .andReturn()
            return mvc.perform(asyncDispatch(result))
        }

        @Test
        fun `인증한 코루틴 요청은 재개 후 공통 성공 형식을 유지한다`() {
            performAsync("/api/async")
                .andExpect(status().isOk())
                .andExpect(content().json("""{"success":true,"data":{"name":"async"},"error":null}""", JsonCompareMode.STRICT))
        }

        @Test
        fun `코루틴 재개 후 발생한 도메인 오류는 상태와 오류 코드를 보존한다`() {
            performAsync("/api/async/conflict")
                .andExpect(status().isConflict())
                .andExpect(failure(71001))
                .andExpect(jsonPath("$.error.message").value("이미 등록된 항목입니다."))
        }

        @Test
        fun `코루틴 재개 후 예상하지 못한 예외의 내부 정보를 숨긴다`() {
            performAsync("/api/async/unexpected")
                .andExpect(status().isInternalServerError())
                .andExpect(
                    content().json(
                        """{"success":false,"data":null,"error":{"code":50001,"message":"서버 내부 오류가 발생했습니다."}}""",
                        JsonCompareMode.STRICT,
                    ),
                )
        }

        @ResponseStatus(value = HttpStatus.NOT_FOUND, reason = "internal reason")
        class ItemNotFoundException : RuntimeException()

        @Schema(name = "ApiResponseItemFailure")
        data class ItemFailure(
            val detail: String,
        )

        data class Item(
            @field:NotBlank val name: String,
        )

        data class ItemOptions(
            @field:NotNull val count: Int?,
            @field:NotNull val enabled: Boolean?,
        )

        data class ItemStatus(
            val id: Long,
            val memo: String?,
            val isDone: Boolean,
        )

        data class ItemError(
            override val status: HttpStatus,
            override val code: Int,
            override val message: String,
        ) : ErrorCode

        @RestController
        class TestController {
            @RequestMapping(path = ["/api/private"], method = [RequestMethod.POST, RequestMethod.PUT, RequestMethod.DELETE])
            fun write() = ApiResponse.empty()

            @PostMapping("/api/items")
            fun create(
                @Valid @RequestBody item: Item,
            ) = ApiResponse.success(item)

            @PostMapping("/api/options")
            fun options(
                @Valid @RequestBody options: ItemOptions,
            ) = ApiResponse.success(options)

            @GetMapping("/api/item-status")
            fun itemStatus() = ApiResponse.success(ItemStatus(1, null, true))

            @GetMapping("/api/async")
            suspend fun asyncItem(): ApiResponse<Item> {
                delay(30)
                return ApiResponse.success(Item("async"))
            }

            @GetMapping("/api/async/conflict")
            suspend fun asyncConflict(): ApiResponse<Void?> {
                delay(30)
                return conflict()
            }

            @GetMapping("/api/async/unexpected")
            suspend fun asyncUnexpected(): ApiResponse<Void?> {
                delay(30)
                return unexpected()
            }

            @GetMapping("/api/items")
            fun list(
                @RequestParam limit: Int,
            ) = ApiResponse.success(emptyList<Item>())

            @GetMapping("/api/not-found")
            fun notFound(): ApiResponse<Void?> = throw ItemNotFoundException()

            @GetMapping("/api/status")
            fun status(
                @RequestParam status: Int,
            ): ApiResponse<Void?> = throw ResponseStatusException(HttpStatus.valueOf(status))

            @SwaggerResponse(responseCode = "400", description = "항목 입력 오류")
            @SwaggerResponse(responseCode = "409", description = "이미 등록된 항목")
            @SwaggerResponse(
                responseCode = "422",
                description = "항목 오류",
                content = [Content(mediaType = "application/json", schema = Schema(implementation = ItemFailure::class))],
            )
            @GetMapping("/api/conflict")
            fun conflict(): ApiResponse<Void?> = throw BusinessException(ItemError(HttpStatus.CONFLICT, 71001, "이미 등록된 항목입니다."))

            @GetMapping("/api/denied")
            fun denied(): ApiResponse<Void?> = throw AccessDeniedException("denied")

            @GetMapping("/api/unavailable")
            fun unavailable(): ApiResponse<Void?> = throw BusinessException(ItemError(HttpStatus.SERVICE_UNAVAILABLE, 75001, "점검 중"))

            @GetMapping("/api/unexpected")
            fun unexpected(): ApiResponse<Void?> = throw IllegalStateException("internal details", java.sql.SQLException("private query"))
        }
    }
