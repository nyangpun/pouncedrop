package com.backend.domain.order.service;

import java.util.Optional;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import com.backend.domain.order.dto.OrderCreateRequest;
import com.backend.domain.order.dto.OrderResponse;
import com.backend.domain.product.service.ProductService;
import com.backend.domain.queue.service.QueueService;
import com.backend.global.exception.BusinessException;
import com.backend.global.exception.ErrorCode;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** 대기열을 통과한 사람만 주문하게 한다. 재고의 정확성은 대기열과 상관없이 OrderService가 지킨다. */
@Slf4j
@Service
@RequiredArgsConstructor
public class QueuedOrderService {

	private final OrderService orderService;
	private final QueueService queueService;
	private final ProductService productService;

	public OrderResponse place(Long userId, String idempotencyKey, String queueToken, OrderCreateRequest request) {
		// 첫 주문이 끝나면 토큰이 사라지므로, 응답을 못 받아 다시 보낸 요청은 토큰보다 먼저 확인한다
		Optional<OrderResponse> existing = orderService.findExisting(userId, idempotencyKey, request);
		if (existing.isPresent()) {
			return existing.get();
		}
		try {
			queueService.verifyEntry(request.productId(), userId, queueToken);
		} catch (BusinessException e) {
			// 겹쳐 들어온 같은 요청이 그 사이 주문을 마치고 토큰을 썼을 수 있다
			return orderService.findExisting(userId, idempotencyKey, request).orElseThrow(() -> e);
		}
		try {
			OrderResponse order = orderService.place(userId, idempotencyKey, request);
			releaseEntry(userId, request.productId());
			return order;
		} catch (BusinessException e) {
			if (cannotBuyAnymore(e.getErrorCode(), request)) {
				releaseEntry(userId, request.productId());
			}
			throw e;
		}
	}

	// 더 살 수 없으면 자리를 비워 뒷사람을 들인다. 수량을 줄여서 살 수 있으면 자리를 남겨 둔다
	private boolean cannotBuyAnymore(ErrorCode reason, OrderCreateRequest request) {
		return switch (reason) {
			case OUT_OF_STOCK -> productService.get(request.productId()).remainingQuantity() == 0;
			case PURCHASE_LIMIT_EXCEEDED -> request.quantity() == 1;
			default -> false;
		};
	}

	// 자리를 못 비워도 입장 시간이 지나면 비워진다. 이미 정해진 주문 결과를 바꾸지 않는다
	private void releaseEntry(Long userId, Long productId) {
		try {
			queueService.leave(productId, userId);
		} catch (DataAccessException e) {
			log.warn("주문 뒤 대기열 자리를 비우지 못했습니다. productId={}, userId={}", productId, userId, e);
		}
	}
}
