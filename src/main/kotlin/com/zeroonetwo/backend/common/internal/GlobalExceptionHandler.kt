// MVC 예외와 도메인 오류를 공통 JSON 응답으로 변환한다.
package com.zeroonetwo.backend.common.internal

import com.zeroonetwo.backend.common.ApiResponse
import com.zeroonetwo.backend.common.BusinessException
import com.zeroonetwo.backend.common.CommonErrorCode
import io.swagger.v3.oas.annotations.Hidden
import org.springframework.beans.TypeMismatchException
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.core.AuthenticationException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.MissingServletRequestParameterException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.context.request.WebRequest
import org.springframework.web.method.annotation.HandlerMethodValidationException
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler
import tools.jackson.databind.exc.InvalidNullException
import java.util.Collections
import java.util.IdentityHashMap

@Hidden
@RestControllerAdvice
class GlobalExceptionHandler : ResponseEntityExceptionHandler() {
    @ExceptionHandler(BusinessException::class)
    fun handleBusiness(exception: BusinessException): ResponseEntity<ApiResponse<Void?>> {
        val error = exception.errorCode
        if (error.status.is5xxServerError) reportServerError(exception)
        return ResponseEntity
            .status(error.status)
            .contentType(MediaType.APPLICATION_JSON)
            .body(ApiResponse.failure(error))
    }

    override fun handleExceptionInternal(
        ex: Exception,
        body: Any?,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        if (status.is5xxServerError) reportServerError(ex)
        val error = if (status.value() == 400) badRequestCode(ex) else CommonErrorCode.forStatus(status.value())
        val responseHeaders =
            HttpHeaders().apply {
                putAll(headers)
                contentType = MediaType.APPLICATION_JSON
            }
        return super.handleExceptionInternal(ex, ApiResponse.failure(error), responseHeaders, status, request)
    }

    private fun reportServerError(ex: Exception) {
        val seen = Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
        val chain =
            generateSequence<Throwable>(ex) { it.cause }
                .takeWhile { seen.add(it) }
                .take(10)
                .joinToString("\nCaused by: ") { cause ->
                    val frames = cause.stackTrace.joinToString("\n", limit = 64) { "    at $it" }
                    "${cause.javaClass.name}\n$frames"
                }
        logger.error("MVC 요청 처리 실패: $chain")
        io.sentry.Sentry.captureException(ex)
    }

    private fun badRequestCode(ex: Exception): CommonErrorCode =
        when (ex) {
            is MethodArgumentNotValidException,
            is HandlerMethodValidationException,
            is TypeMismatchException,
            -> CommonErrorCode.INVALID_INPUT
            is HttpMessageNotReadableException ->
                if (ex.cause is InvalidNullException) CommonErrorCode.INVALID_INPUT else CommonErrorCode.INVALID_BODY
            is MissingServletRequestParameterException -> CommonErrorCode.MISSING_PARAMETER
            else -> CommonErrorCode.BAD_REQUEST
        }

    @ExceptionHandler(Exception::class)
    fun handleUnexpected(
        ex: Exception,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        if (ex is AccessDeniedException || ex is AuthenticationException) throw ex
        val annotation = AnnotatedElementUtils.findMergedAnnotation(ex.javaClass, ResponseStatus::class.java)
        val status = annotation?.code ?: HttpStatus.INTERNAL_SERVER_ERROR
        return handleExceptionInternal(ex, null, HttpHeaders(), status, request)
    }
}
