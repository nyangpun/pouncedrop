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

	// 거절된 뒤 다시 요청할 때마다 늘어난다
	@Column(nullable = false)
	private int attempt;

	private String pgRefundId;

	private String failureReason;

	public Refund(Payment payment) {
		this.payment = payment;
		this.amount = payment.getAmount();
		this.status = RefundStatus.REQUESTED;
		this.attempt = 1;
	}

	/** 응답을 못 받아 다시 보낼 때는 같고, 거절된 뒤 새로 요청하면 달라진다. PG는 같은 키에 같은 결과만 돌려준다. */
	public String getIdempotencyKey() {
		return "refund-" + payment.getId() + "-" + attempt;
	}

	public void requestAgain() {
		if (status == RefundStatus.FAILED) {
			this.status = RefundStatus.REQUESTED;
			this.failureReason = null;
			this.attempt++;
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
