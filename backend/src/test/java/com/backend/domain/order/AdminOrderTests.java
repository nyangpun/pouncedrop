package com.backend.domain.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.backend.domain.order.dto.OrderCreateRequest;
import com.backend.domain.order.service.OrderService;
import com.backend.domain.payment.gateway.MockPaymentGateway;
import com.backend.domain.payment.service.PaymentService;
import com.backend.domain.product.entity.Product;
import com.backend.domain.user.entity.User;
import com.backend.global.security.LoginUser;
import com.backend.support.Fixtures;
import com.backend.support.IntegrationTest;

class AdminOrderTests extends IntegrationTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private OrderService orderService;

	@Autowired
	private PaymentService paymentService;

	@Autowired
	private Fixtures fixtures;

	private LoginUser admin;

	@BeforeEach
	void setUp() {
		admin = new LoginUser(fixtures.admin());
	}

	private Long order(User buyer, Product product, int quantity) {
		return orderService.place(buyer.getId(), UUID.randomUUID().toString(),
			new OrderCreateRequest(product.getId(), quantity)).id();
	}

	@Test
	void salesShowRemainingStockAndOrdersByStatus() throws Exception {
		Product product = fixtures.openProduct(10);
		User buyer = fixtures.user();
		order(buyer, product, 1);
		Long paid = order(buyer, product, 3);
		paymentService.pay(buyer.getId(), paid, UUID.randomUUID().toString(), MockPaymentGateway.APPROVE);
		orderService.cancel(buyer.getId(), order(buyer, product, 2));
		order(buyer, fixtures.openProduct(1), 1);

		mvc.perform(get("/api/v1/admin/orders/sales").param("productId", product.getId().toString()).with(user(admin)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.product.remainingQuantity").value(6))
			.andExpect(jsonPath("$.data.statuses.length()").value(6))
			.andExpect(jsonPath("$.data.statuses[?(@.status == 'PENDING_PAYMENT')].quantity").value(1))
			.andExpect(jsonPath("$.data.statuses[?(@.status == 'PAID')].orders").value(1))
			.andExpect(jsonPath("$.data.statuses[?(@.status == 'PAID')].quantity").value(3))
			.andExpect(jsonPath("$.data.statuses[?(@.status == 'CANCELLED')].orders").value(1))
			.andExpect(jsonPath("$.data.statuses[?(@.status == 'EXPIRED')].orders").value(0));

		mvc.perform(get("/api/v1/admin/orders/sales").param("productId", "0").with(user(admin)))
			.andExpect(status().isNotFound());
	}

	@Test
	void adminSeesOrdersOfAllMembers() throws Exception {
		Product product = fixtures.openProduct(10);
		User first = fixtures.user();
		Long firstOrder = order(first, product, 1);
		Long secondOrder = order(fixtures.user(), product, 1);
		orderService.cancel(first.getId(), firstOrder);

		mvc.perform(get("/api/v1/admin/orders").param("productId", product.getId().toString()).with(user(admin)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.totalItems").value(2))
			.andExpect(jsonPath("$.data.items[0].order.id").value(secondOrder))
			.andExpect(jsonPath("$.data.items[1].userId").value(first.getId()))
			.andExpect(jsonPath("$.data.items[1].order.productName").value(product.getName()));
		mvc.perform(get("/api/v1/admin/orders").param("productId", product.getId().toString())
			.param("status", "CANCELLED").with(user(admin)))
			.andExpect(jsonPath("$.data.totalItems").value(1));
		mvc.perform(get("/api/v1/admin/orders").with(user(admin))).andExpect(status().isOk());
	}

	/** SecurityTests가 모든 관리자 API를 훑는다. 여기서는 막힌 요청이 실제로 아무것도 바꾸지 않는지 본다. */
	@Test
	void memberIsBlockedFromAdminScreens() throws Exception {
		Product product = fixtures.openProduct(10);
		User member = fixtures.user();
		LoginUser login = new LoginUser(member);
		Long orderId = order(member, product, 1);
		String id = product.getId().toString();

		List<MockHttpServletRequestBuilder> requests = List.of(
			get("/api/v1/admin/orders"),
			get("/api/v1/admin/orders/sales").param("productId", id),
			put("/api/v1/admin/products/" + id + "/stock").with(csrf())
				.contentType(MediaType.APPLICATION_JSON).content("{\"totalQuantity\":1000}"),
			post("/api/v1/admin/orders/" + orderId + "/ship").with(csrf()));
		for (var request : requests) {
			mvc.perform(request.with(user(login)))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
		}
		assertThat(fixtures.remaining(product.getId())).isEqualTo(9);
	}

	@Test
	void nobodyBecomesAdminBySigningUp() throws Exception {
		mvc.perform(post("/api/v1/users").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
			{"email":"%s","password":"test-password","nickname":"회원","role":"ADMIN"}
			""".formatted(Fixtures.uniqueEmail())))
			.andExpect(status().isCreated()).andExpect(jsonPath("$.data.role").value("USER"));
	}
}
