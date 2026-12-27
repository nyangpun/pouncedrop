package com.backend.failure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.backend.domain.order.dto.OrderCreateRequest;
import com.backend.domain.order.entity.OrderStatus;
import com.backend.domain.order.service.OrderExpirationService;
import com.backend.domain.order.service.OrderService;
import com.backend.domain.payment.entity.PaymentStatus;
import com.backend.domain.payment.gateway.MockPaymentGateway;
import com.backend.domain.payment.gateway.PgTimeoutException;
import com.backend.domain.payment.service.PaymentReconciler;
import com.backend.domain.payment.service.PaymentService;
import com.backend.support.ConcurrentRunner;
import com.backend.support.Fixtures;
import com.backend.support.IntegrationTest;

class PaymentOutageTests extends IntegrationTest {

	private static final int STOCK = 5;

	@Autowired
	private OrderService orderService;

	@Autowired
	private OrderExpirationService expirationService;

	@Autowired
	private PaymentService paymentService;

	@Autowired
	private PaymentReconciler reconciler;

	@Autowired
	private Fixtures fixtures;

	private Long buyer;
	private Long productId;

	@BeforeEach
	void setUp() {
		buyer = fixtures.user().getId();
		productId = fixtures.openProduct(STOCK).getId();
	}

	private Long order() {
		return orderService.place(buyer, UUID.randomUUID().toString(), new OrderCreateRequest(productId, 1)).id();
	}

	private OrderStatus orderStatus(Long orderId) {
		return orderService.getMine(buyer, orderId).order().status();
	}

	private PaymentStatus paymentStatus(Long orderId) {
		return paymentService.getPayments(buyer, orderId).getLast().status();
	}

	@Test
	void serverCrashAfterApprovalIsRecovered() {
		Long orderId = order();
		String key = UUID.randomUUID().toString();
		doAnswer(invocation -> {
			invocation.callRealMethod();
			throw new IllegalStateException("승인 직후 서버가 죽음");
		}).when(paymentGateway).approve(eq(key), anyLong(), any());

		assertThatThrownBy(() -> paymentService.pay(buyer, orderId, key, MockPaymentGateway.APPROVE))
			.isInstanceOf(IllegalStateException.class);
		assertThat(paymentStatus(orderId)).isEqualTo(PaymentStatus.IN_PROGRESS);

		clock.advance(Duration.ofMinutes(1));
		reconciler.reconcile();
		assertThat(paymentStatus(orderId)).isEqualTo(PaymentStatus.APPROVED);
		assertThat(orderStatus(orderId)).isEqualTo(OrderStatus.PAID);
	}

	@Test
	void failingInquiryIsRetriedAndDoesNotBlockOthers() {
		Long broken = order();
		Long healthy = order();
		String brokenKey = UUID.randomUUID().toString();
		paymentService.pay(buyer, broken, brokenKey, MockPaymentGateway.TIMEOUT_AFTER_APPROVAL);
		paymentService.pay(buyer, healthy, UUID.randomUUID().toString(), MockPaymentGateway.TIMEOUT_AFTER_APPROVAL);
		doThrow(new PgTimeoutException()).doCallRealMethod().when(paymentGateway).inquire(brokenKey);

		clock.advance(Duration.ofMinutes(10));
		reconciler.reconcile();
		expirationService.expireOverdue();
		assertThat(orderStatus(healthy)).isEqualTo(OrderStatus.PAID);
		assertThat(orderStatus(broken)).as("결과를 모르면 만료시키지 않는다").isEqualTo(OrderStatus.PENDING_PAYMENT);

		reconciler.reconcile();
		assertThat(orderStatus(broken)).isEqualTo(OrderStatus.PAID);
	}

	@Test
	void duplicatedSchedulersSettleOnce() throws Exception {
		Long approved = order();
		Long lost = order();
		Long unpaid = order();
		paymentService.pay(buyer, approved, UUID.randomUUID().toString(), MockPaymentGateway.TIMEOUT_AFTER_APPROVAL);
		paymentService.pay(buyer, lost, UUID.randomUUID().toString(), MockPaymentGateway.TIMEOUT_BEFORE_ARRIVAL);
		clock.advance(Duration.ofMinutes(10));

		// 서버 여러 대의 결제 확정과 주문 만료 스케줄러가 한꺼번에 도는 상황
		var result = ConcurrentRunner.run(16, 16, i -> {
			reconciler.reconcile();
			expirationService.expireOverdue();
		});

		assertThat(result.failures()).isEmpty();
		assertThat(orderStatus(approved)).isEqualTo(OrderStatus.PAID);
		assertThat(orderStatus(lost)).isEqualTo(OrderStatus.EXPIRED);
		assertThat(orderStatus(unpaid)).isEqualTo(OrderStatus.EXPIRED);
		for (Long orderId : new Long[] {approved, lost, unpaid}) {
			assertThat(orderService.getMine(buyer, orderId).histories()).hasSize(2);
		}
		assertThat(fixtures.remaining(productId)).isEqualTo(STOCK - 1);
		verify(paymentGateway, times(0)).refund(any(), any(), anyLong());
	}
}
