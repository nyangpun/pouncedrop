package com.backend.domain.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.backend.domain.order.repository.OrderRepository;
import com.backend.domain.order.service.OrderService;
import com.backend.domain.product.entity.Product;
import com.backend.domain.user.entity.User;
import com.backend.support.ConcurrentRunner;
import com.backend.support.Fixtures;
import com.backend.support.IntegrationTest;

class OversellTests extends IntegrationTest {

	private static final int STOCK = 100;
	private static final int REQUESTS = 500;

	@Autowired
	private OrderService orderService;

	@Autowired
	private OrderRepository orderRepository;

	@Autowired
	private Fixtures fixtures;

	@Test
	void ordersWithoutLockOversell() throws Exception {
		Product product = fixtures.openProduct(STOCK);
		List<User> users = fixtures.users(REQUESTS);

		var result = ConcurrentRunner.run(REQUESTS, 32,
			i -> orderService.place(users.get(i).getId(), product.getId(), 1));

		long orders = orderRepository.countByProductId(product.getId());
		System.out.printf("OVERSELL stock=%d requests=%d orders=%d remaining=%d failures=%s elapsed=%dms%n",
			STOCK, REQUESTS, orders, fixtures.remaining(product.getId()), result.failures(), result.elapsed().toMillis());
		assertThat(orders).isGreaterThan(STOCK);
	}
}
