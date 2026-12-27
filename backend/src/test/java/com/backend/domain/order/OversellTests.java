package com.backend.domain.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.backend.domain.order.dto.OrderCreateRequest;
import com.backend.domain.order.repository.OrderRepository;
import com.backend.domain.order.service.OrderService;
import com.backend.domain.product.entity.Product;
import com.backend.domain.user.entity.User;
import com.backend.support.ConcurrentRunner;
import com.backend.support.Fixtures;
import com.backend.support.IntegrationTest;

/** 실제 주문 서비스가 재고보다 많이 팔지 않는지 확인한다. 락 방식 비교는 LockComparisonTests에 있다. */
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
	void concurrentOrdersSellExactlyTheStock() throws Exception {
		Product product = fixtures.openProduct(STOCK);
		List<User> users = fixtures.users(REQUESTS);

		var result = ConcurrentRunner.run(REQUESTS, 32,
			i -> orderService.place(users.get(i).getId(), "order-key", new OrderCreateRequest(product.getId(), 1)));

		assertThat(orderRepository.countByProductId(product.getId())).isEqualTo(STOCK);
		assertThat(fixtures.remaining(product.getId())).isZero();
		assertThat(result.success()).isEqualTo(STOCK);
		// 드물게 재시도를 다 쓴 요청은 STOCK_CONFLICT로 끝난다
		assertThat(result.failures()).containsKey("OUT_OF_STOCK");
		assertThat(Set.of("OUT_OF_STOCK", "STOCK_CONFLICT")).containsAll(result.failures().keySet());
	}
}
