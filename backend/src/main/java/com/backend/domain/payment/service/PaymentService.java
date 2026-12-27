package com.backend.domain.payment.service;

import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.backend.domain.order.service.OrderService;
import com.backend.domain.payment.dto.PaymentResponse;
import com.backend.domain.payment.dto.RefundResponse;
import com.backend.domain.payment.gateway.PaymentGateway;
import com.backend.domain.payment.gateway.PgResult;
import com.backend.domain.payment.gateway.PgTimeoutException;
import com.backend.domain.payment.repository.PaymentRepository;
import com.backend.domain.payment.service.PaymentTransactions.SettledPayment;
import com.backend.domain.payment.service.PaymentTransactions.StartedPayment;
import com.backend.domain.payment.service.PaymentTransactions.StartedRefund;
import com.backend.global.exception.BusinessException;
import com.backend.global.exception.ErrorCode;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 결제 흐름: DB에 시작을 남긴다 → PG를 부른다 → 결과를 DB에 반영한다.
 * PG가 느려도 DB 커넥션과 주문 행 락을 잡고 있지 않도록 PG 호출은 트랜잭션 밖에서 한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

	private final PaymentTransactions transactions;
	private final PaymentGateway paymentGateway;
	private final PaymentRepository paymentRepository;
	private final OrderService orderService;

	public PaymentResponse pay(Long userId, Long orderId, String idempotencyKey, String cardToken) {
		StartedPayment started = start(userId, orderId, idempotencyKey);
		if (!started.isNew()) {
			return started.payment();
		}
		Long paymentId = started.payment().id();
		PgResult result;
		try {
			result = paymentGateway.approve(idempotencyKey, started.payment().amount(), cardToken);
		} catch (PgTimeoutException e) {
			// 승인됐을 수도 있으므로 실패로 처리하지 않는다. PaymentReconciler가 조회해서 확정한다
			return transactions.markUnknown(paymentId);
		}
		return settle(paymentId, idempotencyKey, result);
	}

	private StartedPayment start(Long userId, Long orderId, String idempotencyKey) {
		try {
			return transactions.start(userId, orderId, idempotencyKey);
		} catch (DataIntegrityViolationException e) {
			// 같은 주문은 행 락으로 막히므로, 다른 주문이 같은 키를 동시에 쓴 경우뿐이다
			throw new BusinessException(ErrorCode.IDEMPOTENCY_KEY_REUSED);
		}
	}

	PaymentResponse settle(Long paymentId, String idempotencyKey, PgResult result) {
		SettledPayment settled = transactions.settle(paymentId, result);
		if (settled.orphaned() && result instanceof PgResult.Approved approved) {
			log.error("실패로 확정한 결제가 뒤늦게 승인되어 환불합니다. paymentId={}", paymentId);
			paymentGateway.refund("orphan-" + idempotencyKey, approved.transactionId(), settled.payment().amount());
		}
		return settled.payment();
	}

	public List<PaymentResponse> getPayments(Long userId, Long orderId) {
		orderService.getMine(userId, orderId);
		return paymentRepository.findByOrderIdOrderById(orderId).stream().map(PaymentResponse::from).toList();
	}

	public RefundResponse refund(Long userId, Long orderId) {
		return refund(orderId, transactions.startRefund(userId, orderId));
	}

	RefundResponse retryRefund(Long orderId) {
		return refund(orderId, transactions.restartRefund(orderId));
	}

	private RefundResponse refund(Long orderId, StartedRefund started) {
		if (started.idempotencyKey() == null) {
			return started.refund();
		}
		PgResult result;
		try {
			result = paymentGateway.refund(started.idempotencyKey(), started.pgTransactionId(), started.refund().amount());
		} catch (PgTimeoutException e) {
			// REQUESTED로 남겨 두면 PaymentReconciler가 같은 키로 다시 보낸다
			return started.refund();
		}
		return transactions.settleRefund(orderId, started.refund().id(), result);
	}
}
