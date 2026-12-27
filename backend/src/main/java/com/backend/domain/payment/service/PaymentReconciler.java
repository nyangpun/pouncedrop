package com.backend.domain.payment.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;

import com.backend.domain.payment.entity.Payment;
import com.backend.domain.payment.entity.PaymentStatus;
import com.backend.domain.payment.entity.RefundStatus;
import com.backend.domain.payment.gateway.PaymentGateway;
import com.backend.domain.payment.repository.PaymentRepository;
import com.backend.domain.payment.repository.RefundRepository;

import lombok.extern.slf4j.Slf4j;

/** PG 응답을 못 받았거나 처리 도중 서버가 죽어 결과가 정해지지 않은 결제와 환불을 확정한다. */
@Slf4j
@Service
public class PaymentReconciler {

	private static final int BATCH_SIZE = 100;

	private final PaymentRepository paymentRepository;
	private final RefundRepository refundRepository;
	private final PaymentGateway paymentGateway;
	private final PaymentService paymentService;
	private final Clock clock;
	private final Duration reconcileAfter;

	public PaymentReconciler(PaymentRepository paymentRepository, RefundRepository refundRepository,
		PaymentGateway paymentGateway, PaymentService paymentService, Clock clock,
		@Value("${custom.payment.reconcileAfter}") Duration reconcileAfter) {
		this.paymentRepository = paymentRepository;
		this.refundRepository = refundRepository;
		this.paymentGateway = paymentGateway;
		this.paymentService = paymentService;
		this.clock = clock;
		this.reconcileAfter = reconcileAfter;
	}

	/** 지금 진행 중인 요청과 겹치지 않도록 일정 시간이 지난 것만 본다. */
	public void reconcile() {
		Instant before = clock.instant().minus(reconcileAfter);
		for (Payment payment : paymentRepository.findStale(PaymentStatus.UNSETTLED, before, Limit.of(BATCH_SIZE))) {
			runSafely("결제", payment.getId(), () -> paymentService.settle(payment.getId(), payment.getIdempotencyKey(),
				paymentGateway.inquire(payment.getIdempotencyKey())));
		}
		for (Long orderId : refundRepository.findStaleOrderIds(RefundStatus.REQUESTED, before, Limit.of(BATCH_SIZE))) {
			runSafely("환불", orderId, () -> paymentService.retryRefund(orderId));
		}
	}

	private void runSafely(String type, Long id, Runnable task) {
		try {
			task.run();
		} catch (RuntimeException e) {
			log.error("{} 확인 실패. 다음 주기에 다시 시도합니다. id={}", type, id, e);
		}
	}
}
