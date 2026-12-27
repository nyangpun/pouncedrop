package com.backend.domain.order.service;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class OrderService {

	private final OrderPlacer orderPlacer;
	private final OptimisticRetry optimisticRetry;

	public Long place(Long userId, Long productId, int quantity) {
		return optimisticRetry.run(() -> orderPlacer.place(userId, productId, quantity));
	}
}
