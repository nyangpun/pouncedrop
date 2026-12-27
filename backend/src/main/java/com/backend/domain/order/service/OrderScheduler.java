package com.backend.domain.order.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderScheduler {

	private final OrderExpirationService orderExpirationService;

	@Scheduled(fixedDelayString = "${custom.order.expirationInterval}")
	public void expireOverdueOrders() {
		int expired = orderExpirationService.expireOverdue();
		if (expired > 0) {
			log.info("결제 기한이 지난 주문 {}건을 만료했습니다", expired);
		}
	}
}
