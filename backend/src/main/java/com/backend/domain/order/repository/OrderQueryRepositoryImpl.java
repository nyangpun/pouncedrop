package com.backend.domain.order.repository;

import static com.backend.domain.order.entity.QOrder.order;
import static com.backend.domain.product.entity.QProduct.product;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.support.PageableExecutionUtils;

import com.backend.domain.order.dto.OrderResponse;
import com.backend.domain.order.entity.OrderStatus;
import com.querydsl.core.types.Projections;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class OrderQueryRepositoryImpl implements OrderQueryRepository {

	private final JPAQueryFactory queryFactory;

	@Override
	public Page<OrderResponse> findMine(Long userId, OrderStatus status, Pageable pageable) {
		List<OrderResponse> items = selectWithProduct()
			.where(order.user.id.eq(userId), statusEq(status))
			.orderBy(order.id.desc())
			.offset(pageable.getOffset())
			.limit(pageable.getPageSize())
			.fetch();

		JPAQuery<Long> count = queryFactory.select(order.count()).from(order)
			.where(order.user.id.eq(userId), statusEq(status));
		return PageableExecutionUtils.getPage(items, pageable, count::fetchOne);
	}

	@Override
	public Optional<OrderResponse> findMine(Long userId, Long orderId) {
		return Optional.ofNullable(selectWithProduct()
			.where(order.id.eq(orderId), order.user.id.eq(userId))
			.fetchOne());
	}

	@Override
	public Optional<OrderResponse> findMineByIdempotencyKey(Long userId, String idempotencyKey) {
		return Optional.ofNullable(selectWithProduct()
			.where(order.user.id.eq(userId), order.idempotencyKey.eq(idempotencyKey))
			.fetchOne());
	}

	private JPAQuery<OrderResponse> selectWithProduct() {
		return queryFactory
			.select(Projections.constructor(OrderResponse.class, order.id, product.id, product.name, order.quantity,
				order.unitPrice, order.totalAmount, order.status, order.paymentDeadline, order.createdAt))
			.from(order)
			.join(order.product, product);
	}

	private BooleanExpression statusEq(OrderStatus status) {
		return status == null ? null : order.status.eq(status);
	}
}
