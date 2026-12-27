package com.backend.failure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.backend.domain.order.dto.OrderCreateRequest;
import com.backend.domain.order.entity.OrderStatus;
import com.backend.domain.order.service.OrderExpirationService;
import com.backend.domain.order.service.OrderService;
import com.backend.domain.payment.entity.PaymentStatus;
import com.backend.domain.payment.gateway.MockPaymentGateway;
import com.backend.domain.payment.service.PaymentService;
import com.backend.domain.product.dto.ProductUpdateRequest;
import com.backend.domain.product.service.ProductService;
import com.backend.domain.queue.dto.QueueStatusResponse.State;
import com.backend.domain.queue.service.QueueService;
import com.backend.domain.user.entity.User;
import com.backend.global.security.LoginUser;
import com.backend.support.Fixtures;
import com.backend.support.IntegrationTest;

/** Redis 컨테이너를 실제로 멈춰서 응답이 없는 상황을 만든다. */
class RedisOutageTests extends IntegrationTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private QueueService queueService;

	@Autowired
	private OrderService orderService;

	@Autowired
	private OrderExpirationService expirationService;

	@Autowired
	private PaymentService paymentService;

	@Autowired
	private ProductService productService;

	@Autowired
	private Fixtures fixtures;

	private boolean paused;
	private User member;
	private Long productId;

	@BeforeEach
	void setUp() {
		member = fixtures.user();
		productId = fixtures.openProduct(5).getId();
	}

	@AfterEach
	void tearDown() {
		resumeRedis();
	}

	private void pauseRedis() {
		REDIS.getDockerClient().pauseContainerCmd(REDIS.getContainerId()).exec();
		paused = true;
	}

	private void resumeRedis() {
		if (paused) {
			REDIS.getDockerClient().unpauseContainerCmd(REDIS.getContainerId()).exec();
			paused = false;
		}
	}

	private MockHttpServletRequestBuilder asMember(MockHttpServletRequestBuilder request) {
		return request.with(csrf()).with(user(new LoginUser(member)));
	}

	@Test
	void queueAndOrderFailFastAndRecover() throws Exception {
		queueService.enter(productId, member.getId());
		queueService.promoteAll();
		String token = queueService.getStatus(productId, member.getId()).token();
		MockHttpServletRequestBuilder order = asMember(post("/api/v1/orders"))
			.header("Idempotency-Key", "key-00000001").header("X-Queue-Token", token)
			.contentType(MediaType.APPLICATION_JSON).content("{\"productId\":" + productId + ",\"quantity\":1}");

		pauseRedis();
		mvc.perform(asMember(post("/api/v1/products/" + productId + "/queue")))
			.andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"));
		mvc.perform(order).andExpect(status().isServiceUnavailable());
		assertThat(fixtures.remaining(productId)).as("주문이 거절되면 재고도 그대로다").isEqualTo(5);

		resumeRedis();
		assertThat(queueService.getStatus(productId, member.getId()).state()).isEqualTo(State.ENTERED);
		mvc.perform(order).andExpect(status().isCreated());
		assertThat(fixtures.remaining(productId)).isEqualTo(4);
	}

	@Test
	void everythingAfterOrderWorksWithoutRedis() throws Exception {
		OrderCreateRequest request = new OrderCreateRequest(productId, 1);
		Long paid = orderService.place(member.getId(), "key-00000001", request).id();
		Long cancelled = orderService.place(member.getId(), "key-00000002", request).id();
		Long unpaid = orderService.place(member.getId(), "key-00000003", request).id();

		pauseRedis();
		mvc.perform(get("/api/v1/products/" + productId)).andExpect(status().isOk());
		assertThat(paymentService.pay(member.getId(), paid, "redis-outage-" + paid, MockPaymentGateway.APPROVE).status())
			.isEqualTo(PaymentStatus.APPROVED);
		orderService.cancel(member.getId(), cancelled);
		clock.advance(Duration.ofMinutes(10));
		expirationService.expireOverdue();

		assertThat(orderService.getMine(member.getId(), unpaid).order().status()).isEqualTo(OrderStatus.EXPIRED);
		assertThat(fixtures.remaining(productId)).isEqualTo(4);
	}

	@Test
	void adminCanStillEditProductWithoutRedis() {
		pauseRedis();
		assertThatCode(() -> productService.update(productId,
			new ProductUpdateRequest("변경", "설명", 1000L, 1, 1, clock.instant()))).doesNotThrowAnyException();
		assertThat(productService.get(productId).name()).isEqualTo("변경");
	}
}
