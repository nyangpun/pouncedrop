package com.backend.domain.payment.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class PaymentScheduler {

	private final PaymentReconciler paymentReconciler;

	@Scheduled(fixedDelayString = "${custom.payment.reconcileInterval}")
	public void reconcile() {
		paymentReconciler.reconcile();
	}
}
