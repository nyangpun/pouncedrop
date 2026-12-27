package com.backend.domain.order.service;

import java.util.Optional;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import com.backend.domain.order.dto.OrderCreateRequest;
import com.backend.domain.order.dto.OrderResponse;
import com.backend.domain.queue.service.QueueService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** 대기열을 통과한 사람만 주문하게 한다. 재고의 정확성은 대기열과 상관없이 OrderService가 지킨다. */
@Slf4j
@Service
@RequiredArgsConstructor
public class QueuedOrderService {

	private final OrderService orderService;
	private final QueueService queueService;

	public OrderResponse place(Long userId, String idempotencyKey, String queueToken, OrderCreateRequest request) {
		// 첫 주문이 끝나면 토큰이 사라지므로, 응답을 못 받아 다시 보낸 요청은 토큰보다 먼저 확인한다
		Optional<OrderResponse> existing = orderService.findExisting(userId, idempotencyKey, request);
		if (existing.isPresent()) {
			return existing.get();
		}
		queueService.verifyEntry(request.productId(), userId, queueToken);
		OrderResponse order = orderService.place(userId, idempotencyKey, request);
		releaseEntry(userId, request.productId());
		return order;
	}

	// 주문은 이미 저장됐다. 자리를 못 비워도 입장 시간이 지나면 비워지므로 주문을 실패로 만들지 않는다
	private void releaseEntry(Long userId, Long productId) {
		try {
			queueService.leave(productId, userId);
		} catch (DataAccessException e) {
			log.warn("주문 뒤 대기열 자리를 비우지 못했습니다. productId={}, userId={}", productId, userId, e);
		}
	}
}
