// API 성공과 실패에 동일한 세 필드를 반환한다.
package com.zeroonetwo.backend.common

import com.fasterxml.jackson.annotation.JsonInclude
import io.swagger.v3.oas.annotations.media.Schema

@JsonInclude(JsonInclude.Include.ALWAYS)
@Schema(requiredProperties = ["success", "data", "error"])
@ConsistentCopyVisibility
data class ApiResponse<T> private constructor(
    @field:Schema(example = "true") val success: Boolean,
    val data: T,
    @field:Schema(types = ["null"], implementation = Any::class) val error: ErrorResponse?,
) {
    companion object {
        fun <T : Any> success(data: T): ApiResponse<T> = ApiResponse(true, data, null)

        // 빈 성공과 실패의 data는 null이며, Void?를 사용해 기존 OpenAPI의 ApiResponseVoid 스키마 이름을 유지한다.
        fun empty(): ApiResponse<Void?> = ApiResponse(true, null, null)

        fun failure(error: ErrorCode): ApiResponse<Void?> = ApiResponse(false, null, ErrorResponse(error.code, error.message))
    }
}
