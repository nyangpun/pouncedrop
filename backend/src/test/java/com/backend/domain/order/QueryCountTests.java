package com.backend.domain.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.concurrent.Callable;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.backend.domain.order.dto.OrderCreateRequest;
import com.backend.domain.order.service.OrderService;
import com.backend.domain.payment.gateway.MockPaymentGateway;
import com.backend.domain.payment.service.PaymentService;
import com.backend.domain.product.entity.Product;
import com.backend.domain.product.service.ProductService;
import com.backend.support.Fixtures;
import com.backend.support.IntegrationTest;

import jakarta.persistence.EntityManagerFactory;

/** 데이터가 늘어도 쿼리 수가 그대로인지 확인한다. */
class QueryCountTests extends IntegrationTest {

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Autowired
	private OrderService orderService;

	@Autowired
	private PaymentService paymentService;

	@Autowired
	private ProductService productService;

	@Autowired
	private Fixtures fixtures;

	private Statistics statistics;
	private Long buyer;

	@BeforeEach
	void setUp() {
		statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		buyer = fixtures.user().getId();
	}

	private long count(String name, Callable<?> task) throws Exception {
		statistics.clear();
		task.call();
		long queries = statistics.getPrepareStatementCount();
		System.out.printf("QUERIES %s = %d%n", name, queries);
		return queries;
	}

	private Long order(Product product) {
		return orderService.place(buyer, UUID.randomUUID().toString(), new OrderCreateRequest(product.getId(), 1)).id();
	}

	@Test
	void listQueriesDoNotGrowWithRows() throws Exception {
		order(fixtures.openProduct(5));
		order(fixtures.openProduct(5));
		// 페이지가 가득 차지 않으면 개수 조회를 생략하므로, 가득 차게 해서 최대 쿼리 수를 잰다
		long few = count("내 주문 2건", () -> orderService.getMine(buyer, null, 0, 1));
		for (int i = 0; i < 20; i++) {
			order(fixtures.openProduct(5));
		}
		assertThat(count("내 주문 20건", () -> orderService.getMine(buyer, null, 0, 20))).isEqualTo(few).isEqualTo(2);
		assertThat(count("상품 목록 20건", () -> productService.search(null, 0, 20))).isLessThanOrEqualTo(2);
	}

	@Test
	void singleRequestsUseFixedNumberOfQueries() throws Exception {
		Product product = fixtures.openProduct(5);
		assertThat(count("상품 상세", () -> productService.get(product.getId()))).isEqualTo(1);
		assertThat(count("주문 생성", () -> order(product))).isEqualTo(5);

		Long orderId = order(product);
		assertThat(count("주문 상세", () -> orderService.getMine(buyer, orderId))).isEqualTo(2);
		assertThat(count("결제", () -> paymentService.pay(buyer, orderId, UUID.randomUUID().toString(),
			MockPaymentGateway.APPROVE))).isLessThanOrEqualTo(10);
	}
}
