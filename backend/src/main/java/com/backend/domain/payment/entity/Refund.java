package com.backend.domain.payment.entity;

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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 전액 환불만 한다. 결제 하나에 환불은 하나다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(indexes = @Index(name = "idx_refund_status_updated", columnList = "status, updated_at"))
public class Refund extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "payment_id", nullable = false, unique = true, updatable = false)
	private Payment payment;

	@Column(nullable = false, updatable = false)
	private long amount;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private RefundStatus status;

	private String pgRefundId;

	private String failureReason;

	public Refund(Payment payment) {
		this.payment = payment;
		this.amount = payment.getAmount();
		this.status = RefundStatus.REQUESTED;
	}

	/** 몇 번을 다시 보내도 PG가 같은 환불로 알아보는 키 */
	public String getIdempotencyKey() {
		return "refund-" + payment.getId();
	}

	public void requestAgain() {
		if (status == RefundStatus.FAILED) {
			this.status = RefundStatus.REQUESTED;
			this.failureReason = null;
		}
	}

	public void complete(String pgRefundId) {
		this.status = RefundStatus.COMPLETED;
		this.pgRefundId = pgRefundId;
	}

	public void fail(String reason) {
		this.status = RefundStatus.FAILED;
		this.failureReason = reason;
	}
}
