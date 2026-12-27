package com.backend.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.annotation.DirtiesContext;

import com.backend.domain.payment.gateway.MockPaymentGateway;
import com.backend.e2e.ApiClient.Response;
import com.backend.support.ConcurrentRunner;
import com.backend.support.Fixtures;
import com.backend.support.IntegrationTest;

/**
 * 가입부터 환불까지 실제 HTTP와 세션 쿠키로 확인한다. 스케줄러도 켜서 대기열이 스스로 움직이게 한다.
 * 스케줄러가 다른 테스트의 Redis 데이터를 건드리지 않도록 끝나면 컨텍스트를 닫는다.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
	properties = {"custom.scheduling.enabled=true", "custom.queue.promotionInterval=100ms",
		"custom.order.expirationInterval=300ms", "custom.payment.reconcileInterval=300ms"})
@DirtiesContext
class PurchaseFlowTests extends IntegrationTest {

	private static final String PASSWORD = "test-password";

	@LocalServerPort
	private int port;

	@Autowired
	private Fixtures fixtures;

	private ApiClient newMember() throws Exception {
		ApiClient client = new ApiClient(port);
		String email = Fixtures.uniqueEmail();
		assertThat(client.post("/api/v1/users",
			Map.of("email", email, "password", PASSWORD, "nickname", "회원")).status()).isEqualTo(201);
		assertThat(client.postForm("/api/v1/auth/login",
			Map.of("email", email, "password", PASSWORD)).status()).isEqualTo(200);
		return client;
	}

	private String waitForEntry(ApiClient client, Long productId) throws Exception {
		client.post("/api/v1/products/" + productId + "/queue", Map.of());
		Instant limit = Instant.now().plusSeconds(20);
		while (Instant.now().isBefore(limit)) {
			Response status = client.get("/api/v1/products/" + productId + "/queue");
			if (status.data().path("state").asText().equals("ENTERED")) {
				return status.data().get("token").asText();
			}
			Thread.sleep(100);
		}
		throw new AssertionError("20초 안에 입장하지 못했습니다");
	}

	private Response order(ApiClient client, Long productId, String token, String key) throws Exception {
		return client.post("/api/v1/orders", Map.of("productId", productId, "quantity", 1),
			"Idempotency-Key", key, "X-Queue-Token", token);
	}

	private Response pay(ApiClient client, long orderId, String cardToken) throws Exception {
		return client.post("/api/v1/orders/" + orderId + "/payments", Map.of("cardToken", cardToken),
			"Idempotency-Key", UUID.randomUUID().toString());
	}

	@Test
	void memberQueuesOrdersPaysAndRefunds() throws Exception {
		Long productId = fixtures.openProduct(3).getId();
		try (ApiClient client = newMember()) {
			assertThat(order(client, productId, "no-token", "order-0001").code()).isEqualTo("QUEUE_ENTRY_REQUIRED");

			String token = waitForEntry(client, productId);
			Response order = order(client, productId, token, "order-0001");
			assertThat(order.status()).isEqualTo(201);
			long orderId = order.data().get("id").asLong();
			assertThat(order(client, productId, token, "order-0001").data().get("id").asLong()).isEqualTo(orderId);
			assertThat(client.get("/api/v1/products/" + productId).data().get("remainingQuantity").asInt()).isEqualTo(2);

			assertThat(pay(client, orderId, MockPaymentGateway.DECLINE).data().get("status").asText()).isEqualTo("FAILED");
			assertThat(pay(client, orderId, MockPaymentGateway.APPROVE).data().get("status").asText()).isEqualTo("APPROVED");
			assertThat(client.get("/api/v1/orders/" + orderId).data().at("/order/status").asText()).isEqualTo("PAID");

			assertThat(client.post("/api/v1/orders/" + orderId + "/refund", Map.of()).data().get("status").asText())
				.isEqualTo("COMPLETED");
			assertThat(client.get("/api/v1/orders?status=CANCELLED").data().get("totalItems").asInt()).isEqualTo(1);
			assertThat(client.get("/api/v1/products/" + productId).data().get("remainingQuantity").asInt()).isEqualTo(3);

			assertThat(client.post("/api/v1/auth/logout", Map.of()).status()).isEqualTo(200);
			assertThat(client.get("/api/v1/orders").status()).isEqualTo(401);
		}
	}

	@Test
	void unpaidOrderExpiresByItself() throws Exception {
		Long productId = fixtures.openProduct(1).getId();
		try (ApiClient client = newMember()) {
			long orderId = order(client, productId, waitForEntry(client, productId), "order-0001").data().get("id").asLong();
			clock.advance(Duration.ofMinutes(10));
			assertThat(pay(client, orderId, MockPaymentGateway.APPROVE).status()).isEqualTo(409);

			Instant limit = Instant.now().plusSeconds(20);
			String status = "";
			while (!status.equals("EXPIRED") && Instant.now().isBefore(limit)) {
				Thread.sleep(200);
				status = client.get("/api/v1/orders/" + orderId).data().at("/order/status").asText();
			}
			assertThat(status).isEqualTo("EXPIRED");
			assertThat(client.get("/api/v1/products/" + productId).data().get("remainingQuantity").asInt()).isEqualTo(1);
		}
	}

	@Test
	void slowGatewayDoesNotStopTheQueue() throws Exception {
		Long productId = fixtures.openProduct(2).getId();
		CountDownLatch inquiring = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		doAnswer(call -> {
			inquiring.countDown();
			release.await(30, TimeUnit.SECONDS);
			return call.callRealMethod();
		}).when(paymentGateway).inquire(anyString());

		try (ApiClient client = newMember(); ApiClient next = newMember()) {
			long orderId = order(client, productId, waitForEntry(client, productId), "order-0001").data().get("id").asLong();
			assertThat(pay(client, orderId, MockPaymentGateway.TIMEOUT_AFTER_APPROVAL).data().get("status").asText())
				.isEqualTo("UNKNOWN");
			clock.advance(Duration.ofSeconds(31));
			assertThat(inquiring.await(10, TimeUnit.SECONDS)).isTrue();

			assertThat(waitForEntry(next, productId)).isNotBlank();
		} finally {
			release.countDown();
		}
	}

	@Test
	void manyMembersBuyExactlyTheStock() throws Exception {
		int stock = 10;
		Long productId = fixtures.openProduct(stock).getId();
		AtomicInteger paid = new AtomicInteger();
		AtomicInteger soldOut = new AtomicInteger();

		var result = ConcurrentRunner.run(30, 30, i -> {
			try (ApiClient client = newMember()) {
				Response order = order(client, productId, waitForEntry(client, productId), "order-0001");
				if (order.status() == 201) {
					assertThat(pay(client, order.data().get("id").asLong(), MockPaymentGateway.APPROVE)
						.data().get("status").asText()).isEqualTo("APPROVED");
					paid.incrementAndGet();
				} else {
					assertThat(order.code()).isEqualTo("OUT_OF_STOCK");
					soldOut.incrementAndGet();
				}
			}
		});

		assertThat(result.failures()).isEmpty();
		assertThat(paid.get()).isEqualTo(stock);
		assertThat(soldOut.get()).isEqualTo(20);
		assertThat(fixtures.remaining(productId)).isZero();
	}
}
