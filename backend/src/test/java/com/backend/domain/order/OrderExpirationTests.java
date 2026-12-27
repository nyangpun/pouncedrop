package com.backend.domain.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.backend.domain.order.dto.OrderCreateRequest;
import com.backend.domain.order.dto.OrderDetailResponse;
import com.backend.domain.order.entity.OrderStatus;
import com.backend.domain.order.service.OrderExpirationService;
import com.backend.domain.order.service.OrderExpirer;
import com.backend.domain.order.service.OrderService;
import com.backend.domain.payment.dto.PaymentResponse;
import com.backend.domain.payment.gateway.MockPaymentGateway;
import com.backend.domain.payment.service.PaymentService;
import com.backend.domain.payment.service.PaymentTransactions;
import com.backend.domain.product.entity.Product;
import com.backend.domain.user.entity.User;
import com.backend.global.exception.BusinessException;
import com.backend.support.ConcurrentRunner;
import com.backend.support.Fixtures;
import com.backend.support.IntegrationTest;

class OrderExpirationTests extends IntegrationTest {

	private static final Duration PAYMENT_TIMEOUT = Duration.ofMinutes(10);

	@Autowired
	private OrderService orderService;

	@Autowired
	private OrderExpirationService expirationService;

	@Autowired
	private PaymentService paymentService;

	@Autowired
	private PaymentTransactions paymentTransactions;

	@Autowired
	private OrderExpirer orderExpirer;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@Autowired
	private Fixtures fixtures;

	private User buyer;

	@BeforeEach
	void setUp() {
		buyer = fixtures.user();
	}

	private PaymentResponse pay(Long orderId) {
		return paymentService.pay(buyer.getId(), orderId, UUID.randomUUID().toString(), MockPaymentGateway.APPROVE);
	}

	private Long order(Product product) {
		return orderService.place(buyer.getId(), UUID.randomUUID().toString(),
			new OrderCreateRequest(product.getId(), 1)).id();
	}

	private OrderDetailResponse detail(Long orderId) {
		return orderService.getMine(buyer.getId(), orderId);
	}

	@Test
	void overdueOrderExpiresAndRestoresStock() {
		Product product = fixtures.openProduct(5);
		Long overdue = order(product);
		Long paid = order(product);
		pay(paid);

		clock.advance(PAYMENT_TIMEOUT.minusSeconds(5));
		Long recent = order(product);
		expirationService.expireOverdue();
		assertThat(detail(overdue).order().status()).isEqualTo(OrderStatus.PENDING_PAYMENT);

		clock.advance(Duration.ofSeconds(5));
		expirationService.expireOverdue();
		expirationService.expireOverdue();

		assertThat(detail(overdue).order().status()).isEqualTo(OrderStatus.EXPIRED);
		assertThat(detail(overdue).histories()).extracting(OrderDetailResponse.History::to)
			.containsExactly(OrderStatus.PENDING_PAYMENT, OrderStatus.EXPIRED);
		assertThat(detail(paid).order().status()).isEqualTo(OrderStatus.PAID);
		assertThat(detail(recent).order().status()).isEqualTo(OrderStatus.PENDING_PAYMENT);
		assertThat(fixtures.remaining(product.getId())).isEqualTo(3);
	}

	/** 서버들이 한 묶음을 나눠 처리해도 밀린 주문을 남기고 멈추지 않는다. */
	@Test
	void backlogLargerThanOneBatchIsClearedAtOnce() throws Exception {
		Product product = fixtures.openProduct(250);
		IntStream.range(0, 250).forEach(i -> order(product));
		clock.advance(PAYMENT_TIMEOUT);

		var result = ConcurrentRunner.run(3, 3, i -> expirationService.expireOverdue());
		assertThat(result.failures()).isEmpty();
		assertThat(fixtures.remaining(product.getId())).isEqualTo(250);
	}

	@Test
	void overdueOrderCannotBePaidEvenBeforeSchedulerRuns() {
		Long orderId = order(fixtures.openProduct(1));
		clock.advance(PAYMENT_TIMEOUT);

		assertThatThrownBy(() -> pay(orderId)).isInstanceOf(BusinessException.class);
		assertThat(detail(orderId).order().status()).isEqualTo(OrderStatus.PENDING_PAYMENT);
	}

	@Test
	void schedulersOnSeveralServersRestoreStockOnce() throws Exception {
		Product product = fixtures.openProduct(20);
		IntStream.range(0, 20).forEach(i -> order(product));
		clock.advance(PAYMENT_TIMEOUT);

		var result = ConcurrentRunner.run(4, 4, i -> expirationService.expireOverdue());

		assertThat(result.failures()).isEmpty();
		assertThat(fixtures.remaining(product.getId())).isEqualTo(20);
	}

	/** 기한 전에 시작한 결제 트랜잭션이 끝나기 전에 기한이 지나 만료가 들어오는 순간을 그대로 만든다. */
	@Test
	void expirationWaitsForPaymentInProgress() throws Exception {
		Product product = fixtures.openProduct(5);
		Long orderId = order(product);

		try (var executor = Executors.newSingleThreadExecutor()) {
			Future<Boolean> expiration = new TransactionTemplate(transactionManager).execute(status -> {
				paymentTransactions.start(buyer.getId(), orderId, UUID.randomUUID().toString());
				clock.advance(PAYMENT_TIMEOUT);
				Future<Boolean> future = executor.submit(() -> orderExpirer.expire(orderId));
				assertThatThrownBy(() -> future.get(500, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
				return future;
			});
			assertThat(expiration.get(5, TimeUnit.SECONDS)).isFalse();
		}

		assertThat(detail(orderId).order().status()).isEqualTo(OrderStatus.PENDING_PAYMENT);
		assertThat(fixtures.remaining(product.getId())).isEqualTo(4);
	}

	/**
	 * 기한 직전에 결제가 시작되고 기한이 지나는 순간 만료가 겹치는 경우를 여러 번 만든다.
	 * 어느 쪽이 이기든 상태와 재고가 서로 맞아야 한다.
	 */
	@Test
	void paymentAndExpirationRaceHasExactlyOneWinner() throws Exception {
		Product product = fixtures.openProduct(40);
		List<Long> orderIds = IntStream.range(0, 40).mapToObj(i -> order(product)).toList();
		// 두 작업이 섞여 도는 동안 기한이 지나도록 한다
		clock.advance(PAYMENT_TIMEOUT.minusMillis(150));

		ConcurrentRunner.run(400, 16, i -> {
			Long orderId = orderIds.get(i % 40);
			Thread.sleep(i / 4);
			if (i % 2 == (i / 40) % 2) {
				pay(orderId);
			} else {
				orderExpirer.expire(orderId);
			}
		});
		expirationService.expireOverdue();

		int paid = 0;
		for (Long orderId : orderIds) {
			OrderDetailResponse detail = detail(orderId);
			assertThat(detail.histories()).hasSize(2);
			assertThat(detail.order().status()).isIn(OrderStatus.PAID, OrderStatus.EXPIRED);
			assertThat(detail.histories().getLast().to()).isEqualTo(detail.order().status());
			paid += detail.order().status() == OrderStatus.PAID ? 1 : 0;
		}
		System.out.printf("RACE paid=%d expired=%d%n", paid, 40 - paid);
		assertThat(fixtures.remaining(product.getId())).isEqualTo(40 - paid);
	}
}
