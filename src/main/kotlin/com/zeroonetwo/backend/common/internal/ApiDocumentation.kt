// 공통 실패 스키마를 등록하고 각 API의 개별 응답 명세를 보존한다.
package com.zeroonetwo.backend.common.internal

import com.zeroonetwo.backend.common.ApiResponse
import com.zeroonetwo.backend.common.CommonErrorCode
import io.swagger.v3.oas.models.media.BooleanSchema
import io.swagger.v3.oas.models.media.Content
import io.swagger.v3.oas.models.media.IntegerSchema
import io.swagger.v3.oas.models.media.MediaType
import io.swagger.v3.oas.models.media.ObjectSchema
import io.swagger.v3.oas.models.media.Schema
import io.swagger.v3.oas.models.media.StringSchema
import io.swagger.v3.oas.models.responses.ApiResponses
import org.springdoc.core.customizers.OpenApiCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import io.swagger.v3.oas.models.responses.ApiResponse as SwaggerResponse

@Configuration(proxyBeanMethods = false)
class ApiDocumentation {
    private val failureStatus = Regex("[45]([0-9]{2}|XX)")
    private val defaultErrors =
        listOf(
            CommonErrorCode.BAD_REQUEST,
            CommonErrorCode.UNAUTHORIZED,
            CommonErrorCode.FORBIDDEN,
            CommonErrorCode.INTERNAL_ERROR,
        )

    @Bean
    fun commonResponses() =
        OpenApiCustomizer { api ->
            val error =
                ObjectSchema()
                    .required(listOf("code", "message"))
                    .addProperty("code", IntegerSchema().description("서비스 오류 코드"))
                    .addProperty("message", StringSchema())
            api.schema(
                "ApiFailure",
                ObjectSchema()
                    .required(listOf("success", "data", "error"))
                    .addProperty("success", BooleanSchema()._enum(listOf(false)))
                    .addProperty("data", Schema<Any>().typesItem("null"))
                    .addProperty("error", error),
            )

            // springdoc이 빈 스키마로 생성하는 Void의 실제 응답은 null이다.
            val schemas = api.components.schemas
            schemas["ApiResponseVoid"]?.addProperty("data", Schema<Any>().typesItem("null"))
            val successRefs =
                schemas
                    .filter { (name, schema) ->
                        name.startsWith("ApiResponse") && schema.properties?.keys == setOf("success", "data", "error")
                    }.keys
                    .mapTo(mutableSetOf()) { "#/components/schemas/$it" }
            api.paths?.values?.forEach { path ->
                path.readOperations().forEach { documentFailures(it.responses, successRefs) }
            }
        }

    private fun documentFailures(
        responses: ApiResponses,
        successRefs: Set<String>,
    ) {
        for (code in defaultErrors) {
            responses.computeIfAbsent(code.status.value().toString()) {
                val json = MediaType().schema(failureSchema()).example(ApiResponse.failure(code))
                SwaggerResponse()
                    .description(code.message)
                    .content(Content().addMediaType("application/json", json))
            }
        }

        for ((status, response) in responses) {
            if (!failureStatus.matches(status) || response.`$ref` != null) continue
            val content = response.content
            if (content.isNullOrEmpty()) {
                response.content = Content().addMediaType("application/json", MediaType().schema(failureSchema()))
                continue
            }
            // 설명만 지정하면 springdoc이 오류에도 성공 반환 타입을 추론한다.
            val wildcard = content["*/*"]
            if (wildcard != null && wildcard.needsFailureSchema(successRefs)) {
                content.remove("*/*")
                content.putIfAbsent("application/json", wildcard)
            }
            val json = content["application/json"]
            if (json != null && json.needsFailureSchema(successRefs)) {
                json.schema = failureSchema()
            }
        }
    }

    private fun MediaType.needsFailureSchema(successRefs: Set<String>): Boolean = schema == null || schema.`$ref` in successRefs

    private fun failureSchema() = Schema<Any>().`$ref`("#/components/schemas/ApiFailure")
}
