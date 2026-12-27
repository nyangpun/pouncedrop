package com.backend.domain.product.entity;

import java.time.Instant;

import com.backend.global.entity.BaseTimeEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Product extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 100)
	private String name;

	@Column(nullable = false, length = 2000)
	private String description;

	// 원 단위 정수
	@Column(nullable = false)
	private long price;

	@Column(nullable = false)
	private int maxPerOrder;

	// 취소, 만료, 환불된 주문을 빼고 한 회원이 살 수 있는 수량의 합
	@Column(nullable = false)
	private int maxPerUser;

	@Column(nullable = false)
	private Instant openAt;

	public Product(String name, String description, long price, int maxPerOrder, int maxPerUser,
		Instant openAt) {
		this.name = name;
		this.description = description;
		this.price = price;
		this.maxPerOrder = maxPerOrder;
		this.maxPerUser = maxPerUser;
		this.openAt = openAt;
	}

	public void update(String name, String description, long price, int maxPerOrder, int maxPerUser,
		Instant openAt) {
		this.name = name;
		this.description = description;
		this.price = price;
		this.maxPerOrder = maxPerOrder;
		this.maxPerUser = maxPerUser;
		this.openAt = openAt;
	}

	public boolean isOpen(Instant now) {
		return !now.isBefore(openAt);
	}
}
