package com.backend.domain.order.dto;

import java.util.List;

import com.backend.domain.order.entity.OrderStatus;
import com.backend.domain.product.dto.ProductResponse;

/** 남은 재고는 product에 있다. statuses에는 주문이 없는 상태도 0으로 들어 있다. */
public record SalesResponse(ProductResponse product, List<StatusCount> statuses) {

	public record StatusCount(OrderStatus status, long orders, long quantity) {
	}
}
