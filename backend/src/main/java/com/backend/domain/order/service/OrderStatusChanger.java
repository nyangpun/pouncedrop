package com.backend.domain.order.service;

import java.time.Clock;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.backend.domain.order.entity.Order;
import com.backend.domain.order.entity.OrderStatus;
import com.backend.domain.order.entity.OrderStatusHistory;
import com.backend.domain.order.repository.OrderStatusHistoryRepository;
import com.backend.domain.product.repository.StockRepository;

import lombok.RequiredArgsConstructor;

/**
 * 주문 상태 변경은 모두 여기를 지난다. 이력 저장과 재고 복구가 빠지지 않게 하기 위해서다.
 * 부르는 쪽이 주문 행을 먼저 잠가야 한다. 락 순서는 항상 주문 → 재고다.
 */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class OrderStatusChanger {

	private final OrderStatusHistoryRepository historyRepository;
	private final StockRepository stockRepository;
	private final Clock clock;

	public void recordCreated(Order order) {
		historyRepository.save(new OrderStatusHistory(order, null, order.getStatus(), "주문 생성", clock.instant()));
	}

	public void change(Order order, OrderStatus target, String reason) {
		OrderStatus from = order.getStatus();
		order.changeStatus(target);
		historyRepository.save(new OrderStatusHistory(order, from, target, reason, clock.instant()));

		if (target == OrderStatus.CANCELLED || target == OrderStatus.EXPIRED) {
			stockRepository.restore(order.getProduct().getId(), order.getQuantity());
		}
	}
}
