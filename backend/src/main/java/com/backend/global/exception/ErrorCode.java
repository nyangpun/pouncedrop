package com.backend.global.exception;

import org.springframework.http.HttpStatus;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

	INVALID_INPUT(HttpStatus.BAD_REQUEST, "입력값이 올바르지 않습니다."),
	LOGIN_REQUIRED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
	LOGIN_FAILED(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다."),
	ACCESS_DENIED(HttpStatus.FORBIDDEN, "권한이 없습니다."),
	NOT_FOUND(HttpStatus.NOT_FOUND, "요청한 주소를 찾을 수 없습니다."),
	INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 오류가 발생했습니다."),

	SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "잠시 후 다시 시도해 주세요."),

	EMAIL_DUPLICATED(HttpStatus.CONFLICT, "이미 가입된 이메일입니다."),
	USER_NOT_FOUND(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다."),

	PRODUCT_NOT_FOUND(HttpStatus.NOT_FOUND, "상품을 찾을 수 없습니다."),
	PRODUCT_HAS_ORDERS(HttpStatus.CONFLICT, "주문이 있는 상품은 삭제할 수 없습니다."),
	STOCK_BELOW_SOLD(HttpStatus.CONFLICT, "이미 팔린 수량보다 총 재고를 적게 정할 수 없습니다."),
	STOCK_CONFLICT(HttpStatus.CONFLICT, "재고가 동시에 변경되었습니다. 다시 시도해 주세요."),
	OUT_OF_STOCK(HttpStatus.CONFLICT, "재고가 부족합니다."),

	QUEUE_ENTRY_REQUIRED(HttpStatus.FORBIDDEN, "대기열을 통과한 뒤 주문할 수 있습니다."),

	PRODUCT_NOT_OPEN(HttpStatus.FORBIDDEN, "아직 판매가 시작되지 않았습니다."),
	QUANTITY_EXCEEDED(HttpStatus.BAD_REQUEST, "한 번에 주문할 수 있는 수량을 넘었습니다."),
	PURCHASE_LIMIT_EXCEEDED(HttpStatus.CONFLICT, "한 사람이 살 수 있는 수량을 넘었습니다."),
	ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "주문을 찾을 수 없습니다."),
	IDEMPOTENCY_KEY_REUSED(HttpStatus.CONFLICT, "이미 다른 요청에 사용한 멱등키입니다."),
	PAYMENT_IN_PROGRESS(HttpStatus.CONFLICT, "처리 중인 결제가 있습니다. 잠시 후 확인해 주세요."),
	REFUND_IN_PROGRESS(HttpStatus.CONFLICT, "환불이 진행 중인 주문입니다."),
	PAYMENT_DEADLINE_PASSED(HttpStatus.CONFLICT, "결제 기한이 지난 주문입니다."),
	INVALID_ORDER_STATUS(HttpStatus.CONFLICT, "지금 주문 상태에서는 할 수 없는 요청입니다.");

	private final HttpStatus status;
	private final String message;
}
