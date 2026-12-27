package com.backend.domain.order.service;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.backend.domain.order.dto.AdminOrderResponse;
import com.backend.domain.order.dto.SalesResponse;
import com.backend.domain.order.dto.SalesResponse.StatusCount;
import com.backend.domain.order.entity.OrderStatus;
import com.backend.domain.order.repository.OrderRepository;
import com.backend.domain.product.service.ProductService;
import com.backend.global.response.PageResponse;

import lombok.RequiredArgsConstructor;

/** 관리자용 조회. 주문을 바꾸는 일은 OrderService가 한다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminOrderService {

	private final OrderRepository orderRepository;
	private final ProductService productService;

	public PageResponse<AdminOrderResponse> search(Long productId, OrderStatus status, int page, int size) {
		return PageResponse.from(orderRepository.searchAll(productId, status, PageRequest.of(page, size)));
	}

	public SalesResponse getSales(Long productId) {
		Map<OrderStatus, StatusCount> counts = orderRepository.countByStatus(productId).stream()
			.collect(Collectors.toMap(StatusCount::status, Function.identity()));
		return new SalesResponse(productService.get(productId), Arrays.stream(OrderStatus.values())
			.map(status -> counts.getOrDefault(status, new StatusCount(status, 0, 0)))
			.toList());
	}
}
