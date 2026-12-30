// 도메인에서 HTTP 상태와 서비스 오류 코드를 함께 정의하는 계약이다.
package com.zeroonetwo.backend.common

import org.springframework.http.HttpStatus

interface ErrorCode {
    val status: HttpStatus
    val code: Int
    val message: String
}
