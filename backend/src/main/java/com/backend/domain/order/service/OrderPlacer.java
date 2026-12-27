package com.backend.domain.order.service;

import java.time.Clock;
import java.time.Duration;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.backend.domain.order.entity.Order;
import com.backend.domain.order.repository.OrderRepository;
import com.backend.domain.product.entity.Stock;
import com.backend.domain.product.repository.StockRepository;
import com.backend.domain.user.repository.UserRepository;
import com.backend.global.exception.BusinessException;
import com.backend.global.exception.ErrorCode;

import lombok.RequiredArgsConstructor;

/** 주문 저장과 재고 차감을 한 트랜잭션으로 묶는다. 충돌하면 통째로 롤백되고 OrderService가 다시 부른다. */
@Component
@RequiredArgsConstructor
public class OrderPlacer {

	private static final Duration PAYMENT_TIMEOUT = Duration.ofMinutes(10);

	private final OrderRepository orderRepository;
	private final StockRepository stockRepository;
	private final UserRepository userRepository;
	private final Clock clock;

	@Transactional
	public Long place(Long userId, Long productId, int quantity) {
		Stock stock = stockRepository.findByProductId(productId)
			.orElseThrow(() -> new BusinessException(ErrorCode.PRODUCT_NOT_FOUND));
		stock.decrease(quantity);
		Order order = new Order(userRepository.getReferenceById(userId), stock.getProduct(), quantity,
			clock.instant().plus(PAYMENT_TIMEOUT));
		return orderRepository.save(order).getId();
	}
}
