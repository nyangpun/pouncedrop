package com.backend.domain.payment.entity;

import java.util.Set;

public enum PaymentStatus {

	/** PG에 요청을 보내기 직전이거나 응답을 기다리는 중 */
	IN_PROGRESS,
	/** PG 응답을 받지 못해 승인 여부를 모르는 상태. 조회로 확정한다 */
	UNKNOWN,
	APPROVED,
	FAILED,
	REFUNDED;

	/** 결과가 정해지지 않은 상태. 이 결제가 있는 동안 주문은 만료되거나 취소되지 않는다. */
	public static final Set<PaymentStatus> UNSETTLED = Set.of(IN_PROGRESS, UNKNOWN);
}
