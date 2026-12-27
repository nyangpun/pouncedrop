package com.backend.domain.payment.gateway;

public sealed interface PgResult {

	record Approved(String transactionId) implements PgResult {
	}

	record Declined(String reason) implements PgResult {
	}

	/** 조회했을 때 PG에 그런 요청이 없는 경우. 요청이 도착하지 않았다. */
	record NotFound() implements PgResult {
	}
}
