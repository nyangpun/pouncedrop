package com.backend.domain.order.entity;

import java.util.Set;

public enum OrderStatus {

	PENDING_PAYMENT,
	PAID,
	SHIPPING,
	COMPLETED,
	CANCELLED,
	EXPIRED;

	/** 산 것으로 치지 않는 상태. 재고를 돌려놓고, 1인당 구매 수량에서도 뺀다. */
	public static final Set<OrderStatus> RELEASED = Set.of(CANCELLED, EXPIRED);

	private Set<OrderStatus> next() {
		return switch (this) {
			case PENDING_PAYMENT -> Set.of(PAID, CANCELLED, EXPIRED);
			case PAID -> Set.of(SHIPPING, CANCELLED);
			case SHIPPING -> Set.of(COMPLETED);
			case COMPLETED, CANCELLED, EXPIRED -> Set.of();
		};
	}

	public boolean canChangeTo(OrderStatus target) {
		return next().contains(target);
	}
}
