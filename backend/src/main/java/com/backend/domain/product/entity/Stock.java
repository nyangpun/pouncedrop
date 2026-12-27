package com.backend.domain.product.entity;

import com.backend.global.exception.BusinessException;
import com.backend.global.exception.ErrorCode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 주문마다 바뀌는 수량만 상품에서 떼어 낸다. 상품 정보 수정과 재고 차감이 서로 막지 않는다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Stock {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "product_id", nullable = false, unique = true, updatable = false)
	private Product product;

	@Column(nullable = false)
	private int totalQuantity;

	// 지금 팔 수 있는 수량
	@Column(nullable = false)
	private int quantity;

	// 읽은 뒤 다른 트랜잭션이 먼저 바꿨으면 UPDATE가 0건이 되어 충돌로 처리된다
	@Version
	@Column(nullable = false)
	private long version;

	public Stock(Product product, int totalQuantity) {
		this.product = product;
		this.totalQuantity = totalQuantity;
		this.quantity = totalQuantity;
	}

	public void decrease(int amount) {
		if (quantity < amount) {
			throw new BusinessException(ErrorCode.OUT_OF_STOCK);
		}
		this.quantity -= amount;
	}

	/** 총 재고를 바꾼다. 이미 팔린 수량은 그대로 두고 남은 수량만 조정한다. */
	public void changeTotal(int newTotal) {
		int sold = totalQuantity - quantity;
		if (newTotal < sold) {
			throw new BusinessException(ErrorCode.STOCK_BELOW_SOLD);
		}
		this.totalQuantity = newTotal;
		this.quantity = newTotal - sold;
	}
}
