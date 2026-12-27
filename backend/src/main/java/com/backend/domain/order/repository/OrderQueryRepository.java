package com.backend.domain.order.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.backend.domain.order.dto.AdminOrderResponse;
import com.backend.domain.order.dto.OrderResponse;
import com.backend.domain.order.dto.SalesResponse.StatusCount;
import com.backend.domain.order.entity.OrderStatus;

public interface OrderQueryRepository {

	Page<OrderResponse> findMine(Long userId, OrderStatus status, Pageable pageable);

	Optional<OrderResponse> findMine(Long userId, Long orderId);

	Optional<OrderResponse> findMineByIdempotencyKey(Long userId, String idempotencyKey);

	/** 조건이 null이면 걸지 않는다. */
	Page<AdminOrderResponse> searchAll(Long productId, OrderStatus status, Pageable pageable);

	/** 주문이 없는 상태는 결과에 없다. */
	List<StatusCount> countByStatus(Long productId);
}
