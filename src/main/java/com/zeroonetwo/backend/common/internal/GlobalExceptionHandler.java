// MVC 예외와 도메인 오류를 공통 JSON 응답으로 변환한다.
package com.zeroonetwo.backend.common.internal;

import com.zeroonetwo.backend.common.ApiResponse;
import com.zeroonetwo.backend.common.BusinessException;
import com.zeroonetwo.backend.common.CommonErrorCode;
import io.swagger.v3.oas.annotations.Hidden;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@Hidden
@RestControllerAdvice
class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	@ExceptionHandler(BusinessException.class)
	ResponseEntity<ApiResponse<Void>> handleBusiness(BusinessException exception) {
		var error = exception.errorCode();
		return ResponseEntity.status(error.status()).contentType(MediaType.APPLICATION_JSON)
				.body(ApiResponse.failure(error));
	}

	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
			HttpStatusCode status, WebRequest request) {
		if (status.is5xxServerError()) {
			log.error("MVC 요청 처리 실패", ex);
		}
		var error = status.value() == HttpStatus.BAD_REQUEST.value()
				? badRequestCode(ex) : CommonErrorCode.forStatus(status.value());
		var responseHeaders = new HttpHeaders();
		responseHeaders.putAll(headers);
		responseHeaders.setContentType(MediaType.APPLICATION_JSON);
		return super.handleExceptionInternal(ex, ApiResponse.failure(error), responseHeaders, status, request);
	}

	private CommonErrorCode badRequestCode(Exception ex) {
		return switch (ex) {
			case MethodArgumentNotValidException ignored -> CommonErrorCode.INVALID_INPUT;
			case HandlerMethodValidationException ignored -> CommonErrorCode.INVALID_INPUT;
			case TypeMismatchException ignored -> CommonErrorCode.INVALID_INPUT;
			case HttpMessageNotReadableException ignored -> CommonErrorCode.INVALID_BODY;
			case MissingServletRequestParameterException ignored -> CommonErrorCode.MISSING_PARAMETER;
			default -> CommonErrorCode.BAD_REQUEST;
		};
	}

	@ExceptionHandler(Exception.class)
	ResponseEntity<Object> handleUnexpected(Exception ex, WebRequest request) throws Exception {
		if (ex instanceof AccessDeniedException || ex instanceof AuthenticationException) {
			throw ex;
		}
		var annotation = AnnotatedElementUtils.findMergedAnnotation(ex.getClass(), ResponseStatus.class);
		var status = annotation == null ? HttpStatus.INTERNAL_SERVER_ERROR : annotation.code();
		return handleExceptionInternal(ex, null, new HttpHeaders(), status, request);
	}
}
