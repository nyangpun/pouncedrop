package com.backend.domain.order.entity;

import java.time.Instant;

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
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 주문 상태가 언제 왜 바뀌었는지 남긴다. 추가만 하고 고치지 않는다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(indexes = @Index(name = "idx_order_status_history_order", columnList = "order_id"))
public class OrderStatusHistory {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "order_id", nullable = false, updatable = false)
	private Order order;

	// 주문이 처음 만들어질 때는 이전 상태가 없다
	@Enumerated(EnumType.STRING)
	@Column(length = 20, updatable = false)
	private OrderStatus fromStatus;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20, updatable = false)
	private OrderStatus toStatus;

	@Column(nullable = false, length = 100, updatable = false)
	private String reason;

	@Column(nullable = false, updatable = false)
	private Instant changedAt;

	public OrderStatusHistory(Order order, OrderStatus fromStatus, OrderStatus toStatus, String reason, Instant changedAt) {
		this.order = order;
		this.fromStatus = fromStatus;
		this.toStatus = toStatus;
		this.reason = reason;
		this.changedAt = changedAt;
	}
}
