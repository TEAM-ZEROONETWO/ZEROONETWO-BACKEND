// 공통 오류의 HTTP 상태와 외부에 공개할 코드 및 메시지를 정의한다.
package com.zeroonetwo.backend.common;

import org.springframework.http.HttpStatus;

public enum CommonErrorCode implements ErrorCode {

	BAD_REQUEST(HttpStatus.BAD_REQUEST, 40000, "요청을 처리할 수 없습니다."),
	INVALID_INPUT(HttpStatus.BAD_REQUEST, 40001, "입력값이 올바르지 않습니다."),
	INVALID_BODY(HttpStatus.BAD_REQUEST, 40002, "요청 본문 형식이 올바르지 않습니다."),
	MISSING_PARAMETER(HttpStatus.BAD_REQUEST, 40003, "필수 요청 파라미터가 누락되었습니다."),
	UNAUTHORIZED(HttpStatus.UNAUTHORIZED, 40101, "인증이 필요합니다."),
	FORBIDDEN(HttpStatus.FORBIDDEN, 40301, "접근 권한이 없습니다."),
	NOT_FOUND(HttpStatus.NOT_FOUND, 40401, "요청한 리소스를 찾을 수 없습니다."),
	METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, 40501, "지원하지 않는 HTTP 메서드입니다."),
	NOT_ACCEPTABLE(HttpStatus.NOT_ACCEPTABLE, 40601, "지원하지 않는 응답 형식입니다."),
	CONFLICT(HttpStatus.CONFLICT, 40901, "요청이 현재 상태와 충돌합니다."),
	PAYLOAD_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, 41301, "요청 크기가 너무 큽니다."),
	UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, 41501, "지원하지 않는 요청 형식입니다."),
	TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS, 42901, "요청이 너무 많습니다. 잠시 후 다시 시도해 주세요."),
	INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, 50001, "서버 내부 오류가 발생했습니다."),
	SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, 50301, "현재 서비스를 이용할 수 없습니다.");

	private final HttpStatus status;
	private final int code;
	private final String message;

	CommonErrorCode(HttpStatus status, int code, String message) {
		this.status = status;
		this.code = code;
		this.message = message;
	}

	public HttpStatus status() {
		return status;
	}

	public int code() {
		return code;
	}

	public String message() {
		return message;
	}

	public static CommonErrorCode forStatus(int status) {
		return switch (status) {
			case 400 -> BAD_REQUEST;
			case 401 -> UNAUTHORIZED;
			case 403 -> FORBIDDEN;
			case 404 -> NOT_FOUND;
			case 405 -> METHOD_NOT_ALLOWED;
			case 406 -> NOT_ACCEPTABLE;
			case 409 -> CONFLICT;
			case 413 -> PAYLOAD_TOO_LARGE;
			case 415 -> UNSUPPORTED_MEDIA_TYPE;
			case 429 -> TOO_MANY_REQUESTS;
			case 503 -> SERVICE_UNAVAILABLE;
			default -> status >= 500 ? INTERNAL_ERROR : BAD_REQUEST;
		};
	}
}
