package com.backend.domain.order.service;

import java.time.Clock;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.backend.domain.order.entity.Order;
import com.backend.domain.order.entity.OrderStatus;
import com.backend.domain.order.repository.OrderRepository;
import com.backend.domain.payment.entity.PaymentStatus;
import com.backend.domain.payment.repository.PaymentRepository;

import lombok.RequiredArgsConstructor;

/** 주문 한 건의 만료를 한 트랜잭션으로 처리한다. */
@Component
@RequiredArgsConstructor
public class OrderExpirer {

	private final OrderRepository orderRepository;
	private final PaymentRepository paymentRepository;
	private final OrderStatusChanger statusChanger;
	private final Clock clock;

	/** 목록을 읽은 뒤 결제되거나 취소됐을 수 있으므로 행을 잠그고 상태를 다시 확인한다. */
	@Transactional
	public boolean expire(Long orderId) {
		Order order = orderRepository.findForUpdate(orderId).orElse(null);
		if (order == null || order.getStatus() != OrderStatus.PENDING_PAYMENT || !order.isOverdue(clock.instant())) {
			return false;
		}
		// 기한 안에 시작한 결제는 결과가 정해질 때까지 기다린다. 승인된 주문을 만료시키지 않기 위해서다
		if (paymentRepository.existsByOrderIdAndStatusIn(orderId, PaymentStatus.UNSETTLED)) {
			return false;
		}
		statusChanger.change(order, OrderStatus.EXPIRED, "결제 기한 초과");
		return true;
	}
}
