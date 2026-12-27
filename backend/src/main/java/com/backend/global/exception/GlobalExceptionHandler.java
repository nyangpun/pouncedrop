package com.backend.global.exception;

import java.util.stream.Collectors;

import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.backend.global.response.ApiResponse;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

	@ExceptionHandler(BusinessException.class)
	public ResponseEntity<ApiResponse<Void>> handleBusiness(BusinessException e) {
		return toResponse(e.getErrorCode());
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException e) {
		String message = e.getBindingResult().getFieldErrors().stream()
			.map(error -> error.getField() + ": " + error.getDefaultMessage())
			.sorted()
			.collect(Collectors.joining(", "));
		return ResponseEntity.badRequest().body(ApiResponse.error(ErrorCode.INVALID_INPUT.name(), message));
	}

	@ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
	public ResponseEntity<ApiResponse<Void>> handleBadRequest(Exception e) {
		return toResponse(ErrorCode.INVALID_INPUT);
	}

	@ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
	public ResponseEntity<ApiResponse<Void>> handleNotFound(Exception e) {
		return toResponse(ErrorCode.NOT_FOUND);
	}

	@ExceptionHandler(ObjectOptimisticLockingFailureException.class)
	public ResponseEntity<ApiResponse<Void>> handleOptimisticLock(ObjectOptimisticLockingFailureException e) {
		return toResponse(ErrorCode.STOCK_CONFLICT);
	}

	/** Redis나 DB에 연결하지 못하거나 응답이 늦은 경우 */
	@ExceptionHandler({DataAccessResourceFailureException.class, QueryTimeoutException.class,
		RedisSystemException.class, CannotCreateTransactionException.class})
	public ResponseEntity<ApiResponse<Void>> handleUnavailable(Exception e) {
		log.error("저장소에 연결하지 못했습니다", e);
		return toResponse(ErrorCode.SERVICE_UNAVAILABLE);
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception e) throws Exception {
		// 인증/인가 예외는 Security 필터가 처리한다
		if (e instanceof AccessDeniedException || e instanceof AuthenticationException) {
			throw e;
		}
		// 지원하지 않는 메서드, 누락된 헤더처럼 Spring이 상태 코드를 정해 둔 예외
		if (e instanceof ErrorResponse response && response.getStatusCode().is4xxClientError()) {
			return ResponseEntity.status(response.getStatusCode())
				.body(ApiResponse.error(ErrorCode.INVALID_INPUT.name(), response.getBody().getDetail()));
		}
		log.error("처리하지 못한 예외", e);
		return toResponse(ErrorCode.INTERNAL_ERROR);
	}

	private ResponseEntity<ApiResponse<Void>> toResponse(ErrorCode code) {
		return ResponseEntity.status(code.getStatus()).body(ApiResponse.error(code.name(), code.getMessage()));
	}
}
