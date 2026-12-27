package com.backend.domain.payment.gateway;

public class PgTimeoutException extends RuntimeException {

	public PgTimeoutException() {
		super("PG 응답 시간 초과");
	}
}
