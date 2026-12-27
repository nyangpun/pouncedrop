package com.backend.domain.order.service;

import java.time.Clock;
import java.time.Duration;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.backend.domain.order.entity.Order;
import com.backend.domain.order.repository.OrderRepository;
import com.backend.domain.product.entity.Stock;
import com.backend.domain.product.repository.StockRepository;
import com.backend.domain.user.repository.UserRepository;
import com.backend.global.exception.BusinessException;
import com.backend.global.exception.ErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class OrderService {

	private static final Duration PAYMENT_TIMEOUT = Duration.ofMinutes(10);

	private final OrderRepository orderRepository;
	private final StockRepository stockRepository;
	private final UserRepository userRepository;
	private final Clock clock;

	// 락이 없어 동시에 들어온 주문이 같은 재고를 읽고 서로의 차감을 덮어쓴다 (4단계에서 고친다)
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
