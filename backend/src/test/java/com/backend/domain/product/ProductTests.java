package com.backend.domain.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.backend.domain.order.dto.OrderCreateRequest;
import com.backend.domain.order.service.OrderService;
import com.backend.domain.product.entity.Product;
import com.backend.domain.product.entity.Stock;
import com.backend.domain.product.repository.StockRepository;
import com.backend.global.security.LoginUser;
import com.backend.support.Fixtures;
import com.backend.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;

class ProductTests extends IntegrationTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private Fixtures fixtures;

	@Autowired
	private OrderService orderService;

	@Autowired
	private StockRepository stockRepository;

	private Map<String, Object> body(String name) {
		return new HashMap<>(Map.of("name", name, "description", "설명", "price", 1000, "maxPerOrder", 2, "maxPerUser", 4,
			"openAt", "2030-01-01T00:00:00Z", "totalQuantity", 10));
	}

	private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body) throws Exception {
		return request.with(csrf()).contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
	}

	private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
		return request.with(user(new LoginUser(fixtures.admin())));
	}

	@Test
	void adminCreatesUpdatesAndDeletesProduct() throws Exception {
		String name = "한정판 " + UUID.randomUUID();
		String response = mvc.perform(asAdmin(json(post("/api/v1/admin/products"), body(name))))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.data.remainingQuantity").value(10))
			.andReturn().getResponse().getContentAsString();
		long id = objectMapper.readTree(response).at("/data/id").asLong();

		mvc.perform(get("/api/v1/products").param("keyword", name))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.totalItems").value(1))
			.andExpect(jsonPath("$.data.items[0].id").value(id));

		mvc.perform(asAdmin(json(put("/api/v1/admin/products/" + id), body("이름 변경")))).andExpect(status().isOk());
		mvc.perform(asAdmin(json(put("/api/v1/admin/products/" + id + "/stock"), Map.of("totalQuantity", 7))))
			.andExpect(status().isOk());
		mvc.perform(get("/api/v1/products/" + id))
			.andExpect(jsonPath("$.data.name").value("이름 변경"))
			.andExpect(jsonPath("$.data.totalQuantity").value(7));

		mvc.perform(asAdmin(delete("/api/v1/admin/products/" + id).with(csrf()))).andExpect(status().isOk());
		mvc.perform(get("/api/v1/products/" + id)).andExpect(status().isNotFound());
	}

	@Test
	void productWithOrdersCannotBeDeleted() throws Exception {
		Product product = fixtures.openProduct(10);
		orderService.place(fixtures.user().getId(), "key-00000001", new OrderCreateRequest(product.getId(), 1));

		mvc.perform(asAdmin(delete("/api/v1/admin/products/" + product.getId()).with(csrf())))
			.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PRODUCT_HAS_ORDERS"));
		assertThat(fixtures.remaining(product.getId())).isEqualTo(9);
	}

	@Test
	void onlyAdminCanManageProducts() throws Exception {
		mvc.perform(json(post("/api/v1/admin/products"), body("x"))).andExpect(status().isUnauthorized());
		mvc.perform(json(post("/api/v1/admin/products"), body("x")).with(user(new LoginUser(fixtures.user()))))
			.andExpect(status().isForbidden());
	}

	@Test
	void invalidInputIsRejected() throws Exception {
		Map<String, Object> negativePrice = body("x");
		negativePrice.put("price", -1);
		mvc.perform(asAdmin(json(post("/api/v1/admin/products"), negativePrice))).andExpect(status().isBadRequest());

		mvc.perform(get("/api/v1/products").param("size", "1000")).andExpect(status().isBadRequest());
		mvc.perform(get("/api/v1/products/abc")).andExpect(status().isBadRequest());
	}

	@Test
	void totalStockCannotGoBelowSoldQuantity() throws Exception {
		Product product = fixtures.openProduct(10);
		Stock stock = stockRepository.findByProductId(product.getId()).orElseThrow();
		org.springframework.test.util.ReflectionTestUtils.setField(stock, "quantity", 4);
		stockRepository.save(stock);

		String url = "/api/v1/admin/products/" + product.getId() + "/stock";
		mvc.perform(asAdmin(json(put(url), Map.of("totalQuantity", 5)))).andExpect(status().isConflict());
		mvc.perform(asAdmin(json(put(url), Map.of("totalQuantity", 8)))).andExpect(status().isOk());
		assertThat(fixtures.remaining(product.getId())).isEqualTo(2);
	}
}
