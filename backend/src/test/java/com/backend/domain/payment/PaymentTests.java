package com.backend.domain.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.backend.domain.order.dto.OrderCreateRequest;
import com.backend.domain.order.entity.Order;
import com.backend.domain.order.entity.OrderStatus;
import com.backend.domain.order.service.OrderExpirationService;
import com.backend.domain.order.service.OrderService;
import com.backend.domain.payment.dto.PaymentResponse;
import com.backend.domain.payment.entity.Payment;
import com.backend.domain.payment.entity.PaymentStatus;
import com.backend.domain.payment.entity.RefundStatus;
import com.backend.domain.payment.gateway.MockPaymentGateway;
import com.backend.domain.payment.gateway.PgResult;
import com.backend.domain.payment.gateway.PgTimeoutException;
import com.backend.domain.payment.service.PaymentReconciler;
import com.backend.domain.payment.service.PaymentService;
import com.backend.domain.product.entity.Product;
import com.backend.global.exception.BusinessException;
import com.backend.global.exception.ErrorCode;
import com.backend.support.ConcurrentRunner;
import com.backend.support.Fixtures;
import com.backend.support.IntegrationTest;

class PaymentTests extends IntegrationTest {

	private static final int STOCK = 5;

	@Autowired
	private PaymentService paymentService;

	@Autowired
	private PaymentReconciler reconciler;

	@Autowired
	private OrderService orderService;

	@Autowired
	private OrderExpirationService expirationService;

	@Autowired
	private Fixtures fixtures;

	private Product product;
	private Long buyer;
	private Long orderId;

	@BeforeEach
	void setUp() {
		product = fixtures.openProduct(STOCK);
		buyer = fixtures.user().getId();
		orderId = orderService.place(buyer, key(), new OrderCreateRequest(product.getId(), 2)).id();
	}

	private static String key() {
		return UUID.randomUUID().toString();
	}

	private PaymentResponse pay(String cardToken) {
		return paymentService.pay(buyer, orderId, key(), cardToken);
	}

	private OrderStatus orderStatus() {
		return orderService.getMine(buyer, orderId).order().status();
	}

	private PaymentStatus lastPaymentStatus() {
		return paymentService.getPayments(buyer, orderId).getLast().status();
	}

	private void assertFails(ErrorCode code, ThrowingCallable call) {
		assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class,
			e -> assertThat(e.getErrorCode()).isEqualTo(code));
	}

	@Test
	void approvedPaymentPaysOrderOutsideTransaction() {
		doAnswer(invocation -> {
			assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
			return invocation.callRealMethod();
		}).when(paymentGateway).approve(anyString(), anyLong(), anyString());

		PaymentResponse payment = pay(MockPaymentGateway.APPROVE);

		assertThat(payment.status()).isEqualTo(PaymentStatus.APPROVED);
		assertThat(payment.amount()).isEqualTo(2 * Fixtures.PRICE);
		assertThat(orderStatus()).isEqualTo(OrderStatus.PAID);
		verify(paymentGateway).approve(anyString(), eq(2 * Fixtures.PRICE), eq(MockPaymentGateway.APPROVE));
	}

	@Test
	void declinedPaymentCanBeRetriedWithNewKey() {
		PaymentResponse declined = pay(MockPaymentGateway.DECLINE);
		assertThat(declined.status()).isEqualTo(PaymentStatus.FAILED);
		assertThat(declined.failureReason()).isEqualTo("한도 초과");
		assertThat(orderStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);

		assertThat(pay(MockPaymentGateway.APPROVE).status()).isEqualTo(PaymentStatus.APPROVED);
		assertThat(paymentService.getPayments(buyer, orderId)).hasSize(2);
	}

	@Test
	void invalidPaymentsNeverReachGateway() {
		assertFails(ErrorCode.ORDER_NOT_FOUND,
			() -> paymentService.pay(fixtures.user().getId(), orderId, key(), MockPaymentGateway.APPROVE));
		clock.advance(Duration.ofMinutes(10));
		assertFails(ErrorCode.PAYMENT_DEADLINE_PASSED, () -> pay(MockPaymentGateway.APPROVE));
		orderService.cancel(buyer, orderId);
		assertFails(ErrorCode.INVALID_ORDER_STATUS, () -> pay(MockPaymentGateway.APPROVE));

		verifyNoInteractions(paymentGateway);
	}

	@Test
	void concurrentRequestsWithSameKeyChargeOnce() throws Exception {
		String key = key();
		var result = ConcurrentRunner.run(20, 20,
			i -> paymentService.pay(buyer, orderId, key, MockPaymentGateway.APPROVE));

		assertThat(result.failures()).isEmpty();
		verify(paymentGateway, times(1)).approve(anyString(), anyLong(), anyString());
		assertThat(paymentService.getPayments(buyer, orderId)).hasSize(1);
		assertThat(orderStatus()).isEqualTo(OrderStatus.PAID);
	}

	@Test
	void concurrentRequestsWithDifferentKeysChargeOnce() throws Exception {
		var result = ConcurrentRunner.run(20, 20, i -> pay(MockPaymentGateway.APPROVE));

		assertThat(result.success()).isEqualTo(1);
		verify(paymentGateway, times(1)).approve(anyString(), anyLong(), anyString());
	}

	@Test
	void keyOfAnotherOrderIsRejected() {
		String key = key();
		paymentService.pay(buyer, orderId, key, MockPaymentGateway.APPROVE);
		Long another = orderService.place(buyer, key(), new OrderCreateRequest(product.getId(), 1)).id();

		assertFails(ErrorCode.IDEMPOTENCY_KEY_REUSED,
			() -> paymentService.pay(buyer, another, key, MockPaymentGateway.APPROVE));
	}

	@Test
	void timeoutAfterApprovalIsSettledByInquiry() {
		assertThat(pay(MockPaymentGateway.TIMEOUT_AFTER_APPROVAL).status()).isEqualTo(PaymentStatus.UNKNOWN);
		assertThat(orderStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);

		// 결과를 모르는 동안에는 다시 결제하거나, 취소하거나, 만료시키지 않는다
		assertFails(ErrorCode.PAYMENT_IN_PROGRESS, () -> pay(MockPaymentGateway.APPROVE));
		assertFails(ErrorCode.PAYMENT_IN_PROGRESS, () -> orderService.cancel(buyer, orderId));
		clock.advance(Duration.ofMinutes(10));
		expirationService.expireOverdue();
		assertThat(orderStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);

		reconciler.reconcile();
		reconciler.reconcile();
		assertThat(lastPaymentStatus()).isEqualTo(PaymentStatus.APPROVED);
		assertThat(orderStatus()).isEqualTo(OrderStatus.PAID);
		assertThat(fixtures.remaining(product.getId())).isEqualTo(STOCK - 2);
	}

	@Test
	void timeoutBeforeArrivalFailsAndOrderExpires() {
		assertThat(pay(MockPaymentGateway.TIMEOUT_BEFORE_ARRIVAL).status()).isEqualTo(PaymentStatus.UNKNOWN);

		reconciler.reconcile();
		assertThat(lastPaymentStatus()).as("진행 중일 수 있어 바로 확인하지 않는다").isEqualTo(PaymentStatus.UNKNOWN);

		clock.advance(Duration.ofMinutes(10));
		reconciler.reconcile();
		expirationService.expireOverdue();
		assertThat(lastPaymentStatus()).isEqualTo(PaymentStatus.FAILED);
		assertThat(orderStatus()).isEqualTo(OrderStatus.EXPIRED);
		assertThat(fixtures.remaining(product.getId())).isEqualTo(STOCK);
	}

	@Test
	void approvalArrivingAfterFailureIsRefunded() {
		doAnswer(invocation -> {
			// PG가 아주 느려서 그사이 조회 작업이 "요청 없음"으로 확정한 상황
			clock.advance(Duration.ofMinutes(1));
			reconciler.reconcile();
			return invocation.callRealMethod();
		}).when(paymentGateway).approve(anyString(), anyLong(), anyString());

		assertThat(pay(MockPaymentGateway.APPROVE).status()).isEqualTo(PaymentStatus.FAILED);
		assertThat(orderStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
		verify(paymentGateway).refund(anyString(), anyString(), eq(2 * Fixtures.PRICE));
	}

	@Test
	void refundCancelsOrderAndRestoresStockOnce() throws Exception {
		assertFails(ErrorCode.INVALID_ORDER_STATUS, () -> paymentService.refund(buyer, orderId));
		pay(MockPaymentGateway.APPROVE);
		assertFails(ErrorCode.ORDER_NOT_FOUND, () -> paymentService.refund(fixtures.user().getId(), orderId));
		verify(paymentGateway, never()).refund(any(), any(), anyLong());

		var result = ConcurrentRunner.run(10, 10,
			i -> assertThat(paymentService.refund(buyer, orderId).status()).isEqualTo(RefundStatus.COMPLETED));

		assertThat(result.failures()).isEmpty();
		assertThat(orderStatus()).isEqualTo(OrderStatus.CANCELLED);
		assertThat(lastPaymentStatus()).isEqualTo(PaymentStatus.REFUNDED);
		assertThat(fixtures.remaining(product.getId())).isEqualTo(STOCK);
	}

	@Test
	void timedOutRefundBlocksShippingAndIsRetried() {
		pay(MockPaymentGateway.APPROVE);
		doThrow(new PgTimeoutException()).doCallRealMethod()
			.when(paymentGateway).refund(anyString(), anyString(), anyLong());

		assertThat(paymentService.refund(buyer, orderId).status()).isEqualTo(RefundStatus.REQUESTED);
		assertThat(orderStatus()).isEqualTo(OrderStatus.PAID);
		assertFails(ErrorCode.REFUND_IN_PROGRESS, () -> orderService.ship(orderId));

		clock.advance(Duration.ofMinutes(1));
		reconciler.reconcile();
		assertThat(orderStatus()).isEqualTo(OrderStatus.CANCELLED);
		assertThat(fixtures.remaining(product.getId())).isEqualTo(STOCK);
	}

	@Test
	void declinedRefundKeepsOrderPaidAndCanBeRequestedAgain() {
		pay(MockPaymentGateway.APPROVE);
		doReturn(new PgResult.Declined("PG 점검")).doCallRealMethod()
			.when(paymentGateway).refund(anyString(), anyString(), anyLong());

		assertThat(paymentService.refund(buyer, orderId).status()).isEqualTo(RefundStatus.FAILED);
		assertThat(orderStatus()).isEqualTo(OrderStatus.PAID);

		assertThat(paymentService.refund(buyer, orderId).status()).isEqualTo(RefundStatus.COMPLETED);
		assertThat(orderStatus()).isEqualTo(OrderStatus.CANCELLED);
	}

	/** PG는 같은 키에 처음 결과를 그대로 돌려준다. 거절된 환불을 같은 키로 다시 보내면 계속 거절된다. */
	@Test
	void refundAfterDeclineUsesNewKey() {
		pay(MockPaymentGateway.APPROVE);
		Set<String> declinedKeys = new HashSet<>();
		doAnswer(call -> {
			if (declinedKeys.isEmpty() || declinedKeys.contains(call.<String>getArgument(0))) {
				declinedKeys.add(call.getArgument(0));
				return new PgResult.Declined("PG 점검");
			}
			return call.callRealMethod();
		}).when(paymentGateway).refund(anyString(), anyString(), anyLong());

		assertThat(paymentService.refund(buyer, orderId).status()).isEqualTo(RefundStatus.FAILED);
		assertThat(paymentService.refund(buyer, orderId).status()).isEqualTo(RefundStatus.COMPLETED);
	}

	@Test
	void sameKeyOnTwoOrdersAtOnceChargesOnlyOne() throws Exception {
		Long another = orderService.place(buyer, key(), new OrderCreateRequest(product.getId(), 1)).id();
		String key = key();

		var result = ConcurrentRunner.run(20, 20,
			i -> paymentService.pay(buyer, i % 2 == 0 ? orderId : another, key, MockPaymentGateway.APPROVE));

		assertThat(result.failures().keySet()).containsExactly("IDEMPOTENCY_KEY_REUSED");
		verify(paymentGateway, times(1)).approve(anyString(), anyLong(), anyString());
	}

	@Test
	void refundOfPaymentUnknownToGatewayFails() {
		pay(MockPaymentGateway.APPROVE);
		doReturn(new PgResult.NotFound()).when(paymentGateway).refund(anyString(), anyString(), anyLong());

		assertThat(paymentService.refund(buyer, orderId).status()).isEqualTo(RefundStatus.FAILED);
		assertThat(orderStatus()).isEqualTo(OrderStatus.PAID);
	}

	@Test
	void unknownCardIsDeclined() {
		assertThat(pay("no-such-card").status()).isEqualTo(PaymentStatus.FAILED);
	}

	@Test
	void settledPaymentCannotChange() {
		Payment payment = new Payment(new Order(null, product, 1, "key", Instant.now()), "key");
		payment.fail("거절");

		assertThatThrownBy(() -> payment.approve("tx")).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(payment::refunded).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void shippedOrderCannotBeRefunded() {
		pay(MockPaymentGateway.APPROVE);
		orderService.ship(orderId);

		assertFails(ErrorCode.INVALID_ORDER_STATUS, () -> paymentService.refund(buyer, orderId));
		orderService.complete(orderId);
		assertThat(orderStatus()).isEqualTo(OrderStatus.COMPLETED);
		verify(paymentGateway, never()).refund(any(), any(), anyLong());
	}
}
