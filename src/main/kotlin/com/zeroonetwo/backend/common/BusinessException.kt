// 도메인의 예상 가능한 실패를 전역 예외 처리기로 전달한다.
package com.zeroonetwo.backend.common

open class BusinessException(
    val errorCode: ErrorCode,
) : RuntimeException(errorCode.message)
