package com.backend.domain.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.backend.domain.order.dto.OrderCreateRequest;
import com.backend.domain.order.service.OrderExpirationService;
import com.backend.domain.order.service.OrderService;
import com.backend.domain.payment.gateway.MockPaymentGateway;
import com.backend.domain.payment.service.PaymentService;
import com.backend.domain.product.entity.Product;
import com.backend.global.exception.BusinessException;
import com.backend.global.exception.ErrorCode;
import com.backend.support.ConcurrentRunner;
import com.backend.support.Fixtures;
import com.backend.support.IntegrationTest;

class PurchaseLimitTests extends IntegrationTest {

	@Autowired
	private OrderService orderService;

	@Autowired
	private OrderExpirationService expirationService;

	@Autowired
	private PaymentService paymentService;

	@Autowired
	private Fixtures fixtures;

	private Long buyer;

	@BeforeEach
	void setUp() {
		buyer = fixtures.user().getId();
	}

	private Long order(Product product, int quantity) {
		return orderService.place(buyer, UUID.randomUUID().toString(),
			new OrderCreateRequest(product.getId(), quantity)).id();
	}

	private void pay(Long orderId) {
		paymentService.pay(buyer, orderId, UUID.randomUUID().toString(), MockPaymentGateway.APPROVE);
	}

	private void assertLimited(Product product, int quantity) {
		assertThatThrownBy(() -> order(product, quantity)).isInstanceOfSatisfying(BusinessException.class,
			e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PURCHASE_LIMIT_EXCEEDED));
	}

	@Test
	void concurrentOrdersOfOneMemberStayWithinLimit() throws Exception {
		Product product = fixtures.limitedProduct(100, 3);

		var result = ConcurrentRunner.run(30, 30, i -> order(product, 1));

		assertThat(result.success()).isEqualTo(3);
		assertThat(result.failures()).isEqualTo(Map.of("PURCHASE_LIMIT_EXCEEDED", 27));
		assertThat(fixtures.remaining(product.getId())).isEqualTo(97);
	}

	@Test
	void limitIsCountedPerMemberAndProduct() {
		Product product = fixtures.limitedProduct(10, 3);
		order(product, 2);
		assertLimited(product, 2);
		order(product, 1);
		assertLimited(product, 1);

		order(fixtures.limitedProduct(10, 3), 3);
		assertThat(orderService.place(fixtures.user().getId(), "key-00000001",
			new OrderCreateRequest(product.getId(), 3)).quantity()).isEqualTo(3);
	}

	@Test
	void cancelledExpiredAndRefundedOrdersCanBeBoughtAgain() {
		Product product = fixtures.limitedProduct(10, 2);

		Long cancelled = order(product, 2);
		assertLimited(product, 1);
		orderService.cancel(buyer, cancelled);

		order(product, 2);
		clock.advance(Duration.ofMinutes(10));
		assertLimited(product, 1);
		expirationService.expireOverdue();

		Long refunded = order(product, 2);
		pay(refunded);
		assertLimited(product, 1);
		paymentService.refund(buyer, refunded);

		// 배송이 끝난 주문은 계속 산 것으로 친다
		Long completed = order(product, 2);
		pay(completed);
		orderService.ship(completed);
		assertLimited(product, 1);
		orderService.complete(completed);
		assertLimited(product, 1);
	}

	/** 겹친 재전송은 제한에 걸렸다는 응답이 아니라 먼저 만든 주문을 받는다. */
	@Test
	void duplicatedRequestsAtLimitGetTheSameOrder() throws Exception {
		Product product = fixtures.limitedProduct(10, 1);
		Set<Long> orderIds = ConcurrentHashMap.newKeySet();

		var result = ConcurrentRunner.run(10, 10, i -> orderIds.add(
			orderService.place(buyer, "key-00000001", new OrderCreateRequest(product.getId(), 1)).id()));

		assertThat(result.failures()).isEmpty();
		assertThat(orderIds).hasSize(1);
		assertThat(fixtures.remaining(product.getId())).isEqualTo(9);
	}
}
