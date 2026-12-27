package com.backend.domain.order.dto;

import java.time.Instant;
import java.util.List;

import com.backend.domain.order.entity.OrderStatus;
import com.backend.domain.order.entity.OrderStatusHistory;

public record OrderDetailResponse(OrderResponse order, List<History> histories) {

	public record History(OrderStatus from, OrderStatus to, String reason, Instant changedAt) {

		public static History from(OrderStatusHistory history) {
			return new History(history.getFromStatus(), history.getToStatus(), history.getReason(), history.getChangedAt());
		}
	}
}
