package com.backend.domain.payment.dto;

import java.time.Instant;

import com.backend.domain.payment.entity.Payment;
import com.backend.domain.payment.entity.PaymentStatus;

public record PaymentResponse(Long id, long amount, PaymentStatus status, String failureReason, Instant createdAt) {

	public static PaymentResponse from(Payment payment) {
		return new PaymentResponse(payment.getId(), payment.getAmount(), payment.getStatus(),
			payment.getFailureReason(), payment.getCreatedAt());
	}
}
