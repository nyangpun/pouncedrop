package com.backend.domain.payment.entity;

import com.backend.domain.order.entity.Order;
import com.backend.global.entity.BaseTimeEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 결제 시도 한 번. 거절되면 같은 주문에 새 결제를 만들 수 있다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(
	uniqueConstraints = @UniqueConstraint(name = "uk_payment_idempotency", columnNames = "idempotency_key"),
	indexes = {
		@Index(name = "idx_payment_order", columnList = "order_id"),
		@Index(name = "idx_payment_status_updated", columnList = "status, updated_at")})
public class Payment extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "order_id", nullable = false, updatable = false)
	private Order order;

	@Column(nullable = false, updatable = false)
	private long amount;

	// PG에 그대로 보낸다. 같은 결제를 다시 요청하거나 결과를 조회할 때 돈이 두 번 빠지지 않게 한다
	@Column(nullable = false, updatable = false, length = 64)
	private String idempotencyKey;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private PaymentStatus status;

	private String pgTransactionId;

	private String failureReason;

	public Payment(Order order, String idempotencyKey) {
		this.order = order;
		this.amount = order.getTotalAmount();
		this.idempotencyKey = idempotencyKey;
		this.status = PaymentStatus.IN_PROGRESS;
	}

	public boolean isUnsettled() {
		return PaymentStatus.UNSETTLED.contains(status);
	}

	public void markUnknown() {
		requireUnsettled();
		this.status = PaymentStatus.UNKNOWN;
	}

	public void approve(String pgTransactionId) {
		requireUnsettled();
		this.status = PaymentStatus.APPROVED;
		this.pgTransactionId = pgTransactionId;
	}

	public void fail(String reason) {
		requireUnsettled();
		this.status = PaymentStatus.FAILED;
		this.failureReason = reason;
	}

	public void refunded() {
		if (status != PaymentStatus.APPROVED) {
			throw new IllegalStateException("승인된 결제만 환불할 수 있습니다: " + status);
		}
		this.status = PaymentStatus.REFUNDED;
	}

	private void requireUnsettled() {
		if (!isUnsettled()) {
			throw new IllegalStateException("이미 결과가 정해진 결제입니다: " + status);
		}
	}
}
