package com.backend.domain.order.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.backend.domain.order.dto.OrderResponse;
import com.backend.domain.order.entity.OrderStatus;

public interface OrderQueryRepository {

	Page<OrderResponse> findMine(Long userId, OrderStatus status, Pageable pageable);

	Optional<OrderResponse> findMine(Long userId, Long orderId);

	Optional<OrderResponse> findMineByIdempotencyKey(Long userId, String idempotencyKey);
}
