// 클라이언트가 식별할 수 있는 서비스 오류 번호와 안내 문구를 담는다.
package com.zeroonetwo.backend.common

import io.swagger.v3.oas.annotations.media.Schema

@Schema(requiredProperties = ["code", "message"])
data class ErrorResponse(
    @field:Schema(description = "서비스 오류 코드", example = "40001") val code: Int,
    @field:Schema(example = "입력값이 올바르지 않습니다.") val message: String,
)
