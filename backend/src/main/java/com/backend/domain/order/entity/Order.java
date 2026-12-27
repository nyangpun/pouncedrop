package com.backend.domain.order.entity;

import java.time.Instant;

import com.backend.domain.product.entity.Product;
import com.backend.domain.user.entity.User;
import com.backend.global.entity.BaseTimeEntity;
import com.backend.global.exception.BusinessException;
import com.backend.global.exception.ErrorCode;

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

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "orders", indexes = @Index(name = "idx_orders_status_deadline", columnList = "status, payment_deadline"))
public class Order extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false, updatable = false)
	private User user;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "product_id", nullable = false, updatable = false)
	private Product product;

	@Column(nullable = false, updatable = false)
	private int quantity;

	// 상품 가격이 나중에 바뀌어도 주문 당시 가격을 유지한다
	@Column(nullable = false, updatable = false)
	private long unitPrice;

	@Column(nullable = false, updatable = false)
	private long totalAmount;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private OrderStatus status;

	@Column(nullable = false, updatable = false)
	private Instant paymentDeadline;

	public Order(User user, Product product, int quantity, Instant paymentDeadline) {
		this.user = user;
		this.product = product;
		this.quantity = quantity;
		this.unitPrice = product.getPrice();
		this.totalAmount = Math.multiplyExact(product.getPrice(), quantity);
		this.status = OrderStatus.PENDING_PAYMENT;
		this.paymentDeadline = paymentDeadline;
	}

	public void changeStatus(OrderStatus target) {
		if (!status.canChangeTo(target)) {
			throw new BusinessException(ErrorCode.INVALID_ORDER_STATUS);
		}
		this.status = target;
	}
}
