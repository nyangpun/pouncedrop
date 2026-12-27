package com.backend.domain.order.entity;

import java.util.Set;

public enum OrderStatus {

	PENDING_PAYMENT,
	PAID,
	SHIPPING,
	COMPLETED,
	CANCELLED,
	EXPIRED;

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
