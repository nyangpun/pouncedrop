package com.backend.domain.order.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.backend.domain.order.dto.OrderCreateRequest;
import com.backend.domain.order.dto.OrderResponse;
import com.backend.domain.order.entity.Order;
import com.backend.domain.order.entity.OrderStatus;
import com.backend.domain.order.repository.OrderRepository;
import com.backend.domain.product.entity.Product;
import com.backend.domain.product.entity.Stock;
import com.backend.domain.product.repository.StockRepository;
import com.backend.domain.user.repository.UserRepository;
import com.backend.global.exception.BusinessException;
import com.backend.global.exception.ErrorCode;

/** 주문 저장과 재고 차감을 한 트랜잭션으로 묶는다. 충돌하면 통째로 롤백되고 OrderService가 다시 부른다. */
@Component
public class OrderPlacer {

	private final OrderRepository orderRepository;
	private final StockRepository stockRepository;
	private final UserRepository userRepository;
	private final OrderStatusChanger statusChanger;
	private final Clock clock;
	private final Duration paymentTimeout;

	public OrderPlacer(OrderRepository orderRepository, StockRepository stockRepository, UserRepository userRepository,
		OrderStatusChanger statusChanger, Clock clock, @Value("${custom.order.paymentTimeout}") Duration paymentTimeout) {
		this.orderRepository = orderRepository;
		this.stockRepository = stockRepository;
		this.userRepository = userRepository;
		this.statusChanger = statusChanger;
		this.clock = clock;
		this.paymentTimeout = paymentTimeout;
	}

	@Transactional
	public OrderResponse place(Long userId, String idempotencyKey, OrderCreateRequest request) {
		Stock stock = stockRepository.findByProductId(request.productId())
			.orElseThrow(() -> new BusinessException(ErrorCode.PRODUCT_NOT_FOUND));
		Product product = stock.getProduct();
		Instant now = clock.instant();
		if (!product.isOpen(now)) {
			throw new BusinessException(ErrorCode.PRODUCT_NOT_OPEN);
		}
		if (request.quantity() > product.getMaxPerOrder()) {
			throw new BusinessException(ErrorCode.QUANTITY_EXCEEDED);
		}
		// 반드시 재고를 읽은 뒤에 센다. 센 다음에 끝난 같은 상품의 주문은 재고 version 충돌로 드러나 처음부터 다시 센다
		long purchased = orderRepository.sumPurchased(userId, product.getId(), OrderStatus.RELEASED);
		if (purchased + request.quantity() > product.getMaxPerUser()) {
			throw new BusinessException(ErrorCode.PURCHASE_LIMIT_EXCEEDED);
		}
		stock.decrease(request.quantity());

		// 주문을 먼저 저장해 같은 멱등키의 중복을 재고 UPDATE보다 앞에서 걸러 낸다
		Order order = orderRepository.save(new Order(userRepository.getReferenceById(userId), product,
			request.quantity(), idempotencyKey, now.plus(paymentTimeout)));
		statusChanger.recordCreated(order);
		return OrderResponse.from(order);
	}
}
