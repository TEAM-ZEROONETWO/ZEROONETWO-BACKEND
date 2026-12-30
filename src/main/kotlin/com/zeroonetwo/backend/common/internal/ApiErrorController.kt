// 서블릿 오류 디스패치에서도 원래 HTTP 상태와 공통 응답 형식을 유지한다.
package com.zeroonetwo.backend.common.internal

import com.zeroonetwo.backend.common.ApiResponse
import com.zeroonetwo.backend.common.CommonErrorCode
import io.swagger.v3.oas.annotations.Hidden
import jakarta.servlet.RequestDispatcher
import jakarta.servlet.http.HttpServletRequest
import org.springframework.boot.webmvc.error.ErrorController
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Hidden
@RestController
class ApiErrorController : ErrorController {
    @RequestMapping("/error")
    fun error(request: HttpServletRequest): ResponseEntity<ApiResponse<Void?>> {
        val status = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE) as? Int ?: 404
        return ResponseEntity
            .status(status)
            .contentType(MediaType.APPLICATION_JSON)
            .body(ApiResponse.failure(CommonErrorCode.forStatus(status)))
    }
}
