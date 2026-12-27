package com.backend.domain.product.repository;

import static com.backend.domain.product.entity.QProduct.product;
import static com.backend.domain.product.entity.QStock.stock;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.support.PageableExecutionUtils;

import com.backend.domain.product.dto.ProductResponse;
import com.querydsl.core.types.ConstructorExpression;
import com.querydsl.core.types.Projections;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class ProductQueryRepositoryImpl implements ProductQueryRepository {

	private final JPAQueryFactory queryFactory;

	@Override
	public Page<ProductResponse> search(String keyword, Pageable pageable) {
		List<ProductResponse> items = selectWithStock()
			.where(nameContains(keyword))
			.orderBy(product.openAt.desc(), product.id.desc())
			.offset(pageable.getOffset())
			.limit(pageable.getPageSize())
			.fetch();

		JPAQuery<Long> count = queryFactory.select(product.count()).from(product).where(nameContains(keyword));
		return PageableExecutionUtils.getPage(items, pageable, count::fetchOne);
	}

	@Override
	public Optional<ProductResponse> findDetail(Long productId) {
		return Optional.ofNullable(selectWithStock().where(product.id.eq(productId)).fetchOne());
	}

	private JPAQuery<ProductResponse> selectWithStock() {
		ConstructorExpression<ProductResponse> projection = Projections.constructor(ProductResponse.class,
			product.id, product.name, product.description, product.price, product.maxPerOrder,
			product.maxPerUser, product.openAt, stock.totalQuantity, stock.quantity);
		return queryFactory.select(projection).from(stock).join(stock.product, product);
	}

	private BooleanExpression nameContains(String keyword) {
		return keyword == null || keyword.isBlank() ? null : product.name.containsIgnoreCase(keyword.trim());
	}
}
