package com.backend.domain.payment.gateway;

/**
 * 결제 대행사(PG). 모든 요청은 멱등키를 받으며, 같은 키를 다시 보내면 처음 결과를 돌려줘야 한다.
 * 응답을 받지 못하면 {@link PgTimeoutException}을 던진다. 이때 PG에서 처리됐는지는 알 수 없다.
 */
public interface PaymentGateway {

	PgResult approve(String idempotencyKey, long amount, String cardToken);

	/** 승인 요청의 결과를 조회한다. */
	PgResult inquire(String idempotencyKey);

	PgResult refund(String idempotencyKey, String transactionId, long amount);
}
