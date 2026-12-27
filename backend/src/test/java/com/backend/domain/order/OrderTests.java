package com.backend.domain.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.backend.domain.order.dto.OrderCreateRequest;
import com.backend.domain.order.repository.OrderRepository;
import com.backend.domain.order.service.OrderService;
import com.backend.domain.product.entity.Product;
import com.backend.domain.product.repository.ProductRepository;
import com.backend.domain.queue.service.QueueService;
import com.backend.domain.user.entity.User;
import com.backend.global.exception.BusinessException;
import com.backend.global.exception.ErrorCode;
import com.backend.global.security.LoginUser;
import com.backend.support.ConcurrentRunner;
import com.backend.support.Fixtures;
import com.backend.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;

class OrderTests extends IntegrationTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private OrderService orderService;

	@Autowired
	private QueueService queueService;

	@Autowired
	private ProductRepository productRepository;

	@Autowired
	private OrderRepository orderRepository;

	@Autowired
	private Fixtures fixtures;

	private User buyer;

	@BeforeEach
	void setUp() {
		buyer = fixtures.user();
	}

	private ResultActions order(User user, String key, Long productId, int quantity) throws Exception {
		String token = "";
		if (productRepository.existsById(productId)) {
			queueService.enter(productId, user.getId());
			queueService.promoteAll();
			token = Objects.requireNonNullElse(queueService.getStatus(productId, user.getId()).token(), "");
		}
		return mvc.perform(post("/api/v1/orders").with(csrf()).with(user(new LoginUser(user)))
			.header("Idempotency-Key", key)
			.header("X-Queue-Token", token)
			.contentType(MediaType.APPLICATION_JSON)
			.content(objectMapper.writeValueAsString(Map.of("productId", productId, "quantity", quantity))));
	}

	private long orderId(ResultActions actions) throws Exception {
		return objectMapper.readTree(actions.andReturn().getResponse().getContentAsString()).at("/data/id").asLong();
	}

	@Test
	void orderDecreasesStockAndRecordsHistory() throws Exception {
		Product product = fixtures.openProduct(10);

		long id = orderId(order(buyer, "key-00000001", product.getId(), 3)
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.data.status").value("PENDING_PAYMENT"))
			.andExpect(jsonPath("$.data.totalAmount").value(3 * Fixtures.PRICE)));

		assertThat(fixtures.remaining(product.getId())).isEqualTo(7);
		mvc.perform(get("/api/v1/orders/" + id).with(user(new LoginUser(buyer))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.histories.length()").value(1))
			.andExpect(jsonPath("$.data.histories[0].to").value("PENDING_PAYMENT"));
	}

	@Test
	void sameKeyReturnsSameOrder() throws Exception {
		Product product = fixtures.openProduct(10);

		long first = orderId(order(buyer, "key-00000001", product.getId(), 1));
		long second = orderId(order(buyer, "key-00000001", product.getId(), 1).andExpect(status().isCreated()));
		assertThat(second).isEqualTo(first);
		assertThat(fixtures.remaining(product.getId())).isEqualTo(9);

		order(buyer, "key-00000001", product.getId(), 2)
			.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));

		// 멱등키는 회원마다 따로 센다
		long other = orderId(order(fixtures.user(), "key-00000001", product.getId(), 1).andExpect(status().isCreated()));
		assertThat(other).isNotEqualTo(first);
	}

	@Test
	void concurrentRequestsWithSameKeyCreateOneOrder() throws Exception {
		Product product = fixtures.openProduct(100);
		String key = UUID.randomUUID().toString();
		Set<Long> ids = ConcurrentHashMap.newKeySet();

		var result = ConcurrentRunner.run(50, 32, i -> ids.add(
			orderService.place(buyer.getId(), key, new OrderCreateRequest(product.getId(), 1)).id()));

		assertThat(result.failures()).isEmpty();
		assertThat(ids).hasSize(1);
		assertThat(orderRepository.countByProductId(product.getId())).isEqualTo(1);
		assertThat(fixtures.remaining(product.getId())).isEqualTo(99);
	}

	@Test
	void orderIsAcceptedOnlyAfterOpenTime() throws Exception {
		Product product = fixtures.product(10, clock.instant().plus(Duration.ofMinutes(5)));

		// 오픈 전에는 대기열에서 입장하지 못하고, 대기열을 거치지 않아도 주문 서비스가 막는다
		order(buyer, "key-00000001", product.getId(), 1)
			.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("QUEUE_ENTRY_REQUIRED"));
		assertThatThrownBy(() -> orderService.place(buyer.getId(), "key-00000001", new OrderCreateRequest(product.getId(), 1)))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PRODUCT_NOT_OPEN));
		assertThat(fixtures.remaining(product.getId())).isEqualTo(10);

		clock.advance(Duration.ofMinutes(5));
		order(buyer, "key-00000001", product.getId(), 1).andExpect(status().isCreated());
	}

	@Test
	void invalidOrdersAreRejected() throws Exception {
		Product product = fixtures.openProduct(3);

		order(buyer, "key-00000001", product.getId(), 0).andExpect(status().isBadRequest());
		order(buyer, "short", product.getId(), 1).andExpect(status().isBadRequest());
		order(buyer, "key-00000001", product.getId(), 6)
			.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("QUANTITY_EXCEEDED"));
		order(buyer, "key-00000001", product.getId(), 4)
			.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("OUT_OF_STOCK"));
		order(buyer, "key-00000001", Long.MAX_VALUE, 1).andExpect(status().isForbidden());
		mvc.perform(post("/api/v1/orders").with(csrf()).with(user(new LoginUser(buyer)))
			.contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());

		assertThat(fixtures.remaining(product.getId())).isEqualTo(3);
	}

	@Test
	void cancelRestoresStockOnce() throws Exception {
		Product product = fixtures.openProduct(10);
		long id = orderId(order(buyer, "key-00000001", product.getId(), 2));

		mvc.perform(post("/api/v1/orders/" + id + "/cancel").with(csrf()).with(user(new LoginUser(fixtures.user()))))
			.andExpect(status().isNotFound());

		var result = ConcurrentRunner.run(10, 10, i -> orderService.cancel(buyer.getId(), id));
		assertThat(result.success()).isEqualTo(1);
		assertThat(result.failures()).isEqualTo(Map.of("INVALID_ORDER_STATUS", 9));
		assertThat(fixtures.remaining(product.getId())).isEqualTo(10);
	}

	@Test
	void ordersAndCancelsTogetherKeepStockConsistent() throws Exception {
		Product product = fixtures.openProduct(100);
		var users = fixtures.users(60);

		// 짝수는 주문만, 홀수는 주문 후 취소한다. 복구가 version을 올리지 않으면 차감이 복구를 덮어쓴다
		var result = ConcurrentRunner.run(60, 20, i -> {
			long id = orderService.place(users.get(i).getId(), "key-00000001",
				new OrderCreateRequest(product.getId(), 1)).id();
			if (i % 2 == 1) {
				orderService.cancel(users.get(i).getId(), id);
			}
		});

		assertThat(result.failures()).isEmpty();
		assertThat(fixtures.remaining(product.getId())).isEqualTo(70);
	}

	@Test
	void adminShipsAndCompletesPaidOrder() throws Exception {
		long id = orderId(order(buyer, "key-00000001", fixtures.openProduct(1).getId(), 1));
		LoginUser admin = new LoginUser(fixtures.admin());

		mvc.perform(post("/api/v1/admin/orders/" + id + "/ship").with(csrf()).with(user(admin)))
			.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_ORDER_STATUS"));

		mvc.perform(post("/api/v1/orders/" + id + "/payments").with(csrf()).with(user(new LoginUser(buyer)))
			.header("Idempotency-Key", "ship-payment-" + id).contentType(MediaType.APPLICATION_JSON)
			.content("{\"cardToken\":\"mock-approve\"}")).andExpect(status().isOk());
		mvc.perform(post("/api/v1/admin/orders/" + id + "/ship").with(csrf()).with(user(admin))).andExpect(status().isOk());
		mvc.perform(post("/api/v1/admin/orders/" + id + "/complete").with(csrf()).with(user(admin))).andExpect(status().isOk());

		mvc.perform(get("/api/v1/orders/" + id).with(user(new LoginUser(buyer))))
			.andExpect(jsonPath("$.data.order.status").value("COMPLETED"))
			.andExpect(jsonPath("$.data.histories.length()").value(4));
		mvc.perform(get("/api/v1/orders/" + id + "/payments").with(user(new LoginUser(buyer))))
			.andExpect(jsonPath("$.data[0].status").value("APPROVED"));
	}

	@Test
	void buyerCancelsOwnOrder() throws Exception {
		Product product = fixtures.openProduct(1);
		long id = orderId(order(buyer, "key-00000001", product.getId(), 1));

		mvc.perform(post("/api/v1/orders/" + id + "/cancel").with(csrf()).with(user(new LoginUser(buyer))))
			.andExpect(status().isOk());
		assertThat(fixtures.remaining(product.getId())).isEqualTo(1);
	}

	@Test
	void myOrdersShowOnlyMine() throws Exception {
		Product product = fixtures.openProduct(10);
		long mine = orderId(order(buyer, "key-00000001", product.getId(), 1));
		User other = fixtures.user();
		long others = orderId(order(other, "key-00000001", product.getId(), 1));

		mvc.perform(get("/api/v1/orders").with(user(new LoginUser(buyer))))
			.andExpect(jsonPath("$.data.totalItems").value(1))
			.andExpect(jsonPath("$.data.items[0].id").value(mine));
		mvc.perform(get("/api/v1/orders").param("status", "PAID").with(user(new LoginUser(buyer))))
			.andExpect(jsonPath("$.data.totalItems").value(0));
		mvc.perform(get("/api/v1/orders/" + others).with(user(new LoginUser(buyer)))).andExpect(status().isNotFound());
	}
}
