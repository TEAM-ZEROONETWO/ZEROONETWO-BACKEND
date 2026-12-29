// 도메인의 예상 가능한 실패를 전역 예외 처리기로 전달한다.
package com.zeroonetwo.backend.common;

public class BusinessException extends RuntimeException {

	private final ErrorCode errorCode;

	public BusinessException(ErrorCode errorCode) {
		super(errorCode.message());
		this.errorCode = errorCode;
	}

	public ErrorCode errorCode() {
		return errorCode;
	}
}
