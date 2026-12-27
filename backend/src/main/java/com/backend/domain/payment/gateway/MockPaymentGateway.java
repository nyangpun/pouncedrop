package com.backend.domain.payment.gateway;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * 실제 돈이 오가지 않는 모의 PG. 카드 토큰으로 결과를 고른다.
 * 처리 결과를 메모리에만 두므로 서버를 다시 켜면 사라진다.
 */
@Component
public class MockPaymentGateway implements PaymentGateway {

	public static final String APPROVE = "mock-approve";
	public static final String DECLINE = "mock-decline";
	/** PG는 승인했지만 응답이 오지 않는다. */
	public static final String TIMEOUT_AFTER_APPROVAL = "mock-timeout-approved";
	/** 요청이 PG에 닿지 못한다. */
	public static final String TIMEOUT_BEFORE_ARRIVAL = "mock-timeout-lost";

	private final Map<String, PgResult> processed = new ConcurrentHashMap<>();

	@Override
	public PgResult approve(String idempotencyKey, long amount, String cardToken) {
		if (TIMEOUT_BEFORE_ARRIVAL.equals(cardToken)) {
			throw new PgTimeoutException();
		}
		PgResult result = processed.computeIfAbsent(idempotencyKey, key -> switch (cardToken) {
			case APPROVE, TIMEOUT_AFTER_APPROVAL -> new PgResult.Approved("mock-" + UUID.randomUUID());
			case DECLINE -> new PgResult.Declined("한도 초과");
			default -> new PgResult.Declined("사용할 수 없는 카드");
		});
		if (TIMEOUT_AFTER_APPROVAL.equals(cardToken)) {
			throw new PgTimeoutException();
		}
		return result;
	}

	@Override
	public PgResult inquire(String idempotencyKey) {
		return processed.getOrDefault(idempotencyKey, new PgResult.NotFound());
	}

	@Override
	public PgResult refund(String idempotencyKey, String transactionId, long amount) {
		return processed.computeIfAbsent(idempotencyKey, key -> new PgResult.Approved("mock-" + UUID.randomUUID()));
	}
}
