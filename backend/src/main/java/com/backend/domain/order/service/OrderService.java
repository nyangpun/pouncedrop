package com.backend.domain.order.service;

import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.backend.domain.order.dto.OrderCreateRequest;
import com.backend.domain.order.dto.OrderDetailResponse;
import com.backend.domain.order.dto.OrderResponse;
import com.backend.domain.order.entity.Order;
import com.backend.domain.order.entity.OrderStatus;
import com.backend.domain.order.repository.OrderRepository;
import com.backend.domain.order.repository.OrderStatusHistoryRepository;
import com.backend.domain.payment.entity.PaymentStatus;
import com.backend.domain.payment.entity.RefundStatus;
import com.backend.domain.payment.repository.PaymentRepository;
import com.backend.domain.payment.repository.RefundRepository;
import com.backend.global.exception.BusinessException;
import com.backend.global.exception.ErrorCode;
import com.backend.global.response.PageResponse;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class OrderService {

	private final OrderPlacer orderPlacer;
	private final OptimisticRetry optimisticRetry;
	private final OrderStatusChanger statusChanger;
	private final OrderRepository orderRepository;
	private final OrderStatusHistoryRepository historyRepository;
	private final PaymentRepository paymentRepository;
	private final RefundRepository refundRepository;

	/**
	 * 같은 회원이 같은 멱등키로 다시 요청하면 처음 만든 주문을 돌려준다.
	 * 재시도마다 새 트랜잭션이 필요해서 이 메서드에는 트랜잭션을 걸지 않는다.
	 */
	public OrderResponse place(Long userId, String idempotencyKey, OrderCreateRequest request) {
		Optional<OrderResponse> existing = findExisting(userId, idempotencyKey, request);
		if (existing.isPresent()) {
			return existing.get();
		}
		try {
			return optimisticRetry.run(() -> orderPlacer.place(userId, idempotencyKey, request));
		} catch (DataIntegrityViolationException | BusinessException e) {
			// 겹쳐 들어온 같은 키의 요청이 먼저 저장됐을 수 있다. 그 요청이 마지막 재고를 썼으면 여기서는 품절로 보인다
			return findExisting(userId, idempotencyKey, request).orElseThrow(() -> e);
		}
	}

	public Optional<OrderResponse> findExisting(Long userId, String idempotencyKey, OrderCreateRequest request) {
		return orderRepository.findMineByIdempotencyKey(userId, idempotencyKey)
			.map(order -> {
				if (!order.productId().equals(request.productId()) || order.quantity() != request.quantity()) {
					throw new BusinessException(ErrorCode.IDEMPOTENCY_KEY_REUSED);
				}
				return order;
			});
	}

	@Transactional(readOnly = true)
	public PageResponse<OrderResponse> getMine(Long userId, OrderStatus status, int page, int size) {
		return PageResponse.from(orderRepository.findMine(userId, status, PageRequest.of(page, size)));
	}

	@Transactional(readOnly = true)
	public OrderDetailResponse getMine(Long userId, Long orderId) {
		OrderResponse order = orderRepository.findMine(userId, orderId)
			.orElseThrow(() -> new BusinessException(ErrorCode.ORDER_NOT_FOUND));
		return new OrderDetailResponse(order, historyRepository.findByOrderIdOrderById(orderId).stream()
			.map(OrderDetailResponse.History::from)
			.toList());
	}

	/** 결제 전 주문 취소. 결제한 주문은 환불로 취소한다. */
	@Transactional
	public void cancel(Long userId, Long orderId) {
		Order order = lock(orderId);
		if (!order.isOwnedBy(userId)) {
			throw new BusinessException(ErrorCode.ORDER_NOT_FOUND);
		}
		if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
			throw new BusinessException(ErrorCode.INVALID_ORDER_STATUS);
		}
		if (paymentRepository.existsByOrderIdAndStatusIn(orderId, PaymentStatus.UNSETTLED)) {
			throw new BusinessException(ErrorCode.PAYMENT_IN_PROGRESS);
		}
		statusChanger.change(order, OrderStatus.CANCELLED, "사용자 취소");
	}

	@Transactional
	public void ship(Long orderId) {
		Order order = lock(orderId);
		if (refundRepository.existsByPaymentOrderIdAndStatus(orderId, RefundStatus.REQUESTED)) {
			throw new BusinessException(ErrorCode.REFUND_IN_PROGRESS);
		}
		statusChanger.change(order, OrderStatus.SHIPPING, "배송 시작");
	}

	@Transactional
	public void complete(Long orderId) {
		statusChanger.change(lock(orderId), OrderStatus.COMPLETED, "배송 완료");
	}

	private Order lock(Long orderId) {
		return orderRepository.findForUpdate(orderId)
			.orElseThrow(() -> new BusinessException(ErrorCode.ORDER_NOT_FOUND));
	}
}
