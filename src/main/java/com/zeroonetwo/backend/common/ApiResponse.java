// API 성공과 실패에 동일한 세 필드를 반환한다.
package com.zeroonetwo.backend.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

@JsonInclude(JsonInclude.Include.ALWAYS)
@Schema(requiredProperties = {"success", "data", "error"})
public record ApiResponse<T>(@Schema(example = "true") boolean success, T data,
		@Schema(types = "null", implementation = Object.class) ErrorResponse error) {

	public static <T> ApiResponse<T> success(T data) {
		return new ApiResponse<>(true, data, null);
	}

	public static ApiResponse<Void> empty() {
		return success(null);
	}

	public static ApiResponse<Void> failure(ErrorCode error) {
		return new ApiResponse<>(false, null, new ErrorResponse(error.code(), error.message()));
	}
}
