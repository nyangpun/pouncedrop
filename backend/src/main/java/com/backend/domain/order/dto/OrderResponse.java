package com.backend.domain.order.dto;

import java.time.Instant;

import com.backend.domain.order.entity.Order;
import com.backend.domain.order.entity.OrderStatus;

public record OrderResponse(
	Long id,
	Long productId,
	String productName,
	int quantity,
	long unitPrice,
	long totalAmount,
	OrderStatus status,
	Instant paymentDeadline,
	Instant createdAt
) {

	public static OrderResponse from(Order order) {
		return new OrderResponse(order.getId(), order.getProduct().getId(), order.getProduct().getName(),
			order.getQuantity(), order.getUnitPrice(), order.getTotalAmount(), order.getStatus(),
			order.getPaymentDeadline(), order.getCreatedAt());
	}
}
