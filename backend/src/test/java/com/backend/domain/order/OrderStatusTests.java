package com.backend.domain.order;

import static com.backend.domain.order.entity.OrderStatus.CANCELLED;
import static com.backend.domain.order.entity.OrderStatus.COMPLETED;
import static com.backend.domain.order.entity.OrderStatus.EXPIRED;
import static com.backend.domain.order.entity.OrderStatus.PAID;
import static com.backend.domain.order.entity.OrderStatus.PENDING_PAYMENT;
import static com.backend.domain.order.entity.OrderStatus.SHIPPING;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.backend.domain.order.entity.OrderStatus;

class OrderStatusTests {

	@Test
	void onlyDocumentedTransitionsAreAllowed() {
		Map<OrderStatus, Set<OrderStatus>> allowed = Map.of(
			PENDING_PAYMENT, Set.of(PAID, CANCELLED, EXPIRED),
			PAID, Set.of(SHIPPING, CANCELLED),
			SHIPPING, Set.of(COMPLETED),
			COMPLETED, Set.of(),
			CANCELLED, Set.of(),
			EXPIRED, Set.of());

		for (OrderStatus from : OrderStatus.values()) {
			for (OrderStatus to : OrderStatus.values()) {
				assertThat(from.canChangeTo(to)).as(from + " -> " + to).isEqualTo(allowed.get(from).contains(to));
			}
		}
	}
}
