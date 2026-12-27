package com.backend.domain.order.service;

import java.time.Clock;
import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;

import com.backend.domain.order.entity.OrderStatus;
import com.backend.domain.order.repository.OrderRepository;
import com.backend.domain.payment.entity.PaymentStatus;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderExpirationService {

	private static final int BATCH_SIZE = 100;

	private final OrderRepository orderRepository;
	private final OrderExpirer orderExpirer;
	private final Clock clock;

	/**
	 * 기한이 지난 주문을 오래된 순서로 만료시킨다. 한 건이 실패해도 나머지는 계속한다.
	 * 서버 여러 대가 같은 주문을 집어도 OrderExpirer가 행을 잠그고 다시 확인하므로 재고는 한 번만 복구된다.
	 */
	public int expireOverdue() {
		int total = 0;
		int expired;
		do {
			expired = expireBatch();
			total += expired;
			// 밀린 주문이 많으면 다음 주기를 기다리지 않고 이어서 처리한다
		} while (expired == BATCH_SIZE);
		return total;
	}

	private int expireBatch() {
		int expired = 0;
		List<Long> orderIds = orderRepository.findOverdueIds(
			OrderStatus.PENDING_PAYMENT, clock.instant(), PaymentStatus.UNSETTLED, Limit.of(BATCH_SIZE));
		for (Long orderId : orderIds) {
			try {
				if (orderExpirer.expire(orderId)) {
					expired++;
				}
			} catch (RuntimeException e) {
				log.error("주문 만료 처리 실패. orderId={}", orderId, e);
			}
		}
		return expired;
	}
}
