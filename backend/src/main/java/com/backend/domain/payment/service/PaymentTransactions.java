package com.backend.domain.payment.service;

import java.time.Clock;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.backend.domain.order.entity.Order;
import com.backend.domain.order.entity.OrderStatus;
import com.backend.domain.order.repository.OrderRepository;
import com.backend.domain.order.service.OrderStatusChanger;
import com.backend.domain.payment.dto.PaymentResponse;
import com.backend.domain.payment.dto.RefundResponse;
import com.backend.domain.payment.entity.Payment;
import com.backend.domain.payment.entity.PaymentStatus;
import com.backend.domain.payment.entity.Refund;
import com.backend.domain.payment.entity.RefundStatus;
import com.backend.domain.payment.gateway.PgResult;
import com.backend.domain.payment.repository.PaymentRepository;
import com.backend.domain.payment.repository.RefundRepository;
import com.backend.global.exception.BusinessException;
import com.backend.global.exception.ErrorCode;

import lombok.RequiredArgsConstructor;

/**
 * 결제와 환불의 DB 작업. PG 호출 앞뒤로 나눠 각각 짧은 트랜잭션으로 처리한다.
 * 모든 메서드가 주문 행을 먼저 잠그므로 같은 주문의 결제, 만료, 취소, 환불은 차례로 처리된다.
 */
@Component
@RequiredArgsConstructor
@Transactional
public class PaymentTransactions {

	/** isNew가 false면 같은 멱등키로 이미 시작한 결제다. PG를 다시 부르지 않는다. */
	public record StartedPayment(PaymentResponse payment, boolean isNew) {
	}

	/** orphaned가 true면 이미 실패로 확정한 결제가 뒤늦게 승인된 것이다. 돈을 돌려줘야 한다. */
	public record SettledPayment(PaymentResponse payment, boolean orphaned) {
	}

	/** idempotencyKey가 null이면 이미 끝난 환불이다. */
	public record StartedRefund(RefundResponse refund, String idempotencyKey, String pgTransactionId) {
	}

	private final OrderRepository orderRepository;
	private final OrderStatusChanger statusChanger;
	private final PaymentRepository paymentRepository;
	private final RefundRepository refundRepository;
	private final Clock clock;

	public StartedPayment start(Long userId, Long orderId, String idempotencyKey) {
		Order order = lockOwned(userId, orderId);

		Optional<Payment> existing = paymentRepository.findByIdempotencyKey(idempotencyKey);
		if (existing.isPresent()) {
			if (!existing.get().getOrder().getId().equals(orderId)) {
				throw new BusinessException(ErrorCode.IDEMPOTENCY_KEY_REUSED);
			}
			return new StartedPayment(PaymentResponse.from(existing.get()), false);
		}
		if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
			throw new BusinessException(ErrorCode.INVALID_ORDER_STATUS);
		}
		if (order.isOverdue(clock.instant())) {
			throw new BusinessException(ErrorCode.PAYMENT_DEADLINE_PASSED);
		}
		if (paymentRepository.existsByOrderIdAndStatusIn(orderId, PaymentStatus.UNSETTLED)) {
			throw new BusinessException(ErrorCode.PAYMENT_IN_PROGRESS);
		}
		Payment payment = paymentRepository.save(new Payment(order, idempotencyKey));
		return new StartedPayment(PaymentResponse.from(payment), true);
	}

	public PaymentResponse markUnknown(Long paymentId) {
		Payment payment = lockWithOrder(paymentId);
		if (payment.isUnsettled()) {
			payment.markUnknown();
		}
		return PaymentResponse.from(payment);
	}

	/** PG 결과를 반영한다. 결제 요청과 조회 작업이 같은 결과를 두 번 가져와도 한 번만 반영된다. */
	public SettledPayment settle(Long paymentId, PgResult result) {
		Payment payment = lockWithOrder(paymentId);
		if (!payment.isUnsettled()) {
			boolean orphaned = payment.getStatus() == PaymentStatus.FAILED && result instanceof PgResult.Approved;
			return new SettledPayment(PaymentResponse.from(payment), orphaned);
		}
		switch (result) {
			case PgResult.Approved approved -> {
				payment.approve(approved.transactionId());
				statusChanger.change(payment.getOrder(), OrderStatus.PAID, "결제 승인");
			}
			case PgResult.Declined declined -> payment.fail(declined.reason());
			case PgResult.NotFound notFound -> payment.fail("PG에 요청이 도착하지 않음");
		}
		return new SettledPayment(PaymentResponse.from(payment), false);
	}

	public StartedRefund startRefund(Long userId, Long orderId) {
		return startRefund(lockOwned(userId, orderId));
	}

	/** 응답을 못 받은 환불을 스케줄러가 다시 시작한다. */
	public StartedRefund restartRefund(Long orderId) {
		return startRefund(lock(orderId));
	}

	private StartedRefund startRefund(Order order) {
		Payment payment = paymentRepository
			.findByOrderIdAndStatusIn(order.getId(), Set.of(PaymentStatus.APPROVED, PaymentStatus.REFUNDED))
			.orElseThrow(() -> new BusinessException(ErrorCode.INVALID_ORDER_STATUS));
		Optional<Refund> existing = refundRepository.findByPaymentId(payment.getId());
		if (existing.isPresent() && existing.get().getStatus() == RefundStatus.COMPLETED) {
			return new StartedRefund(RefundResponse.from(existing.get()), null, null);
		}
		if (order.getStatus() != OrderStatus.PAID) {
			throw new BusinessException(ErrorCode.INVALID_ORDER_STATUS);
		}
		Refund refund = existing.orElseGet(() -> refundRepository.save(new Refund(payment)));
		refund.requestAgain();
		return new StartedRefund(RefundResponse.from(refund), refund.getIdempotencyKey(), payment.getPgTransactionId());
	}

	public RefundResponse settleRefund(Long orderId, Long refundId, PgResult result) {
		Order order = lock(orderId);
		Refund refund = refundRepository.findById(refundId).orElseThrow();
		if (refund.getStatus() == RefundStatus.COMPLETED) {
			return RefundResponse.from(refund);
		}
		switch (result) {
			case PgResult.Approved approved -> {
				refund.complete(approved.transactionId());
				refund.getPayment().refunded();
				statusChanger.change(order, OrderStatus.CANCELLED, "환불");
			}
			case PgResult.Declined declined -> refund.fail(declined.reason());
			case PgResult.NotFound notFound -> refund.fail("PG에서 결제를 찾지 못함");
		}
		return RefundResponse.from(refund);
	}

	private Payment lockWithOrder(Long paymentId) {
		lock(paymentRepository.findOrderId(paymentId).orElseThrow());
		return paymentRepository.findById(paymentId).orElseThrow();
	}

	private Order lockOwned(Long userId, Long orderId) {
		Order order = lock(orderId);
		if (!order.isOwnedBy(userId)) {
			throw new BusinessException(ErrorCode.ORDER_NOT_FOUND);
		}
		return order;
	}

	private Order lock(Long orderId) {
		return orderRepository.findForUpdate(orderId)
			.orElseThrow(() -> new BusinessException(ErrorCode.ORDER_NOT_FOUND));
	}
}
