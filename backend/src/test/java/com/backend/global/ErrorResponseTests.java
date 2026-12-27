package com.backend.global;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.result.StatusResultMatchers;
import org.springframework.test.web.servlet.ResultMatcher;

import com.backend.domain.order.dto.OrderCreateRequest;
import com.backend.domain.order.service.OrderService;
import com.backend.domain.user.entity.User;
import com.backend.global.security.LoginUser;
import com.backend.support.Fixtures;
import com.backend.support.IntegrationTest;

/** 어떤 오류든 공통 응답 형식으로 나가고, 내부 정보가 새지 않는지 확인한다. */
class ErrorResponseTests extends IntegrationTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private Fixtures fixtures;

	@Autowired
	private OrderService orderService;

	private User member;

	@BeforeEach
	void setUp() {
		member = fixtures.user();
	}

	private void expect(MockHttpServletRequestBuilder request, ResultMatcher status, String code) throws Exception {
		mvc.perform(request.with(csrf()).with(user(new LoginUser(member))))
			.andExpect(status)
			.andExpect(jsonPath("$.code").value(code))
			.andExpect(jsonPath("$.message").isNotEmpty());
	}

	@Test
	void clientMistakesReturnCommonFormat() throws Exception {
		StatusResultMatchers status = status();
		expect(get("/api/v1/unknown"), status.isNotFound(), "NOT_FOUND");
		expect(delete("/api/v1/orders"), status.isMethodNotAllowed(), "INVALID_INPUT");
		expect(get("/api/v1/orders").param("status", "WRONG"), status.isBadRequest(), "INVALID_INPUT");
		expect(post("/api/v1/orders").header("Idempotency-Key", "key-00000001").contentType(MediaType.APPLICATION_JSON)
			.content("{broken"), status.isBadRequest(), "INVALID_INPUT");
		expect(post("/api/v1/orders").header("Idempotency-Key", "key-00000001").contentType(MediaType.TEXT_PLAIN)
			.content("x"), status.isUnsupportedMediaType(), "INVALID_INPUT");
		expect(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON)
			.content("{\"productId\":1,\"quantity\":1}"), status.isBadRequest(), "INVALID_INPUT");
	}

	@Test
	void unexpectedErrorHidesDetails() throws Exception {
		Long orderId = orderService.place(member.getId(), "key-00000001",
			new OrderCreateRequest(fixtures.openProduct(1).getId(), 1)).id();
		doThrow(new IllegalStateException("secret detail")).when(paymentGateway).approve(any(), anyLong(), any());

		mvc.perform(post("/api/v1/orders/" + orderId + "/payments").with(csrf()).with(user(new LoginUser(member)))
				.header("Idempotency-Key", "pay-" + orderId + "-error")
				.contentType(MediaType.APPLICATION_JSON).content("{\"cardToken\":\"mock-approve\"}"))
			.andExpect(status().isInternalServerError())
			.andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
			.andExpect(jsonPath("$.message").value("서버 오류가 발생했습니다."));
	}
}
