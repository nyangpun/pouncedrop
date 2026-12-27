package com.backend.domain.payment.dto;

import com.backend.domain.payment.entity.Refund;
import com.backend.domain.payment.entity.RefundStatus;

public record RefundResponse(Long id, long amount, RefundStatus status, String failureReason) {

	public static RefundResponse from(Refund refund) {
		return new RefundResponse(refund.getId(), refund.getAmount(), refund.getStatus(), refund.getFailureReason());
	}
}
