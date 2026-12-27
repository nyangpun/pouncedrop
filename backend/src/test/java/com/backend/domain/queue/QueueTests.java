package com.backend.domain.queue;

import static com.backend.domain.queue.dto.QueueStatusResponse.State.ENTERED;
import static com.backend.domain.queue.dto.QueueStatusResponse.State.NONE;
import static com.backend.domain.queue.dto.QueueStatusResponse.State.WAITING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.LongStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import com.backend.domain.order.dto.OrderCreateRequest;
import com.backend.domain.order.dto.OrderResponse;
import com.backend.domain.order.service.OrderService;
import com.backend.domain.order.service.QueuedOrderService;
import com.backend.domain.product.dto.ProductUpdateRequest;
import com.backend.domain.product.entity.Product;
import com.backend.domain.product.service.ProductService;
import com.backend.domain.queue.dto.QueueStatusResponse;
import com.backend.domain.queue.service.QueueProperties;
import com.backend.domain.queue.service.QueueService;
import com.backend.global.exception.BusinessException;
import com.backend.global.security.LoginUser;
import com.backend.support.ConcurrentRunner;
import com.backend.support.Fixtures;
import com.backend.support.IntegrationTest;

class QueueTests extends IntegrationTest {

	@Autowired
	private QueueService queueService;

	@Autowired
	private QueueProperties properties;

	@Autowired
	private OrderService orderService;

	@Autowired
	private QueuedOrderService queuedOrderService;

	@Autowired
	private ProductService productService;

	@Autowired
	private MockMvc mvc;

	@Autowired
	private Fixtures fixtures;

	private long entered(Long productId, LongStream userIds) {
		return userIds.filter(id -> queueService.getStatus(productId, id).state() == ENTERED).count();
	}

	@Test
	void positionsFollowArrivalOrderAndReentryKeepsPlace() {
		Long productId = fixtures.product(10, clock.instant().plus(Duration.ofHours(1))).getId();

		for (long userId = 1; userId <= 3; userId++) {
			assertThat(queueService.enter(productId, userId).position()).isEqualTo(userId);
		}
		assertThat(queueService.enter(productId, 1L)).isEqualTo(QueueStatusResponse.waiting(1, 3));

		queueService.leave(productId, 1L);
		assertThat(queueService.getStatus(productId, 1L).state()).isEqualTo(NONE);
		assertThat(queueService.getStatus(productId, 2L).position()).isEqualTo(1);
		assertThat(queueService.enter(productId, 1L).position()).isEqualTo(3);
	}

	@Test
	void nobodyEntersBeforeOpenTime() {
		Long productId = fixtures.product(10, clock.instant().plus(Duration.ofSeconds(20))).getId();
		queueService.enter(productId, 1L);

		queueService.promoteAll();
		assertThat(queueService.getStatus(productId, 1L).state()).isEqualTo(WAITING);

		clock.advance(Duration.ofSeconds(20));
		queueService.promoteAll();
		QueueStatusResponse status = queueService.getStatus(productId, 1L);
		assertThat(status.state()).isEqualTo(ENTERED);
		assertThat(status.token()).isNotBlank();
	}

	@Test
	void changingOpenTimeMovesEntryTime() {
		Long productId = fixtures.product(10, clock.instant().plus(Duration.ofHours(1))).getId();
		queueService.enter(productId, 1L);

		productService.update(productId, new ProductUpdateRequest("상품", "설명", 1000L, 1, 1, clock.instant()));
		queueService.promoteAll();
		assertThat(queueService.getStatus(productId, 1L).state()).isEqualTo(ENTERED);
	}

	@Test
	void concurrentPromotionsNeverExceedCapacity() throws Exception {
		Long productId = fixtures.openProduct(10).getId();
		int people = properties.capacity() + 50;

		ConcurrentRunner.run(people, 32, i -> queueService.enter(productId, (long)i));
		var result = ConcurrentRunner.run(20, 10, i -> queueService.promoteAll());

		assertThat(result.failures()).isEmpty();
		assertThat(entered(productId, LongStream.range(0, people))).isEqualTo(properties.capacity());
		// 남은 사람의 순번은 1번부터 다시 이어진다
		List<Long> positions = LongStream.range(0, people)
			.mapToObj(id -> queueService.getStatus(productId, id))
			.filter(status -> status.state() == WAITING)
			.map(QueueStatusResponse::position).sorted().toList();
		assertThat(positions).isEqualTo(LongStream.rangeClosed(1, 50).boxed().toList());
	}

	@Test
	void expiredEntryGivesPlaceToNextPerson() {
		Long productId = fixtures.openProduct(10).getId();
		int capacity = properties.capacity();
		LongStream.rangeClosed(1, capacity).forEach(id -> queueService.enter(productId, id));
		queueService.promoteAll();
		String token = queueService.getStatus(productId, 1L).token();

		clock.advance(properties.entryTtl());
		long next = capacity + 1L;
		queueService.enter(productId, next);
		assertThatThrownBy(() -> queueService.verifyEntry(productId, 1L, token)).isInstanceOf(BusinessException.class);

		queueService.promoteAll();
		assertThat(queueService.getStatus(productId, 1L).state()).isEqualTo(NONE);
		assertThat(queueService.getStatus(productId, next).state()).isEqualTo(ENTERED);
	}

	@Test
	void peopleWhoStoppedPollingAreSkipped() {
		Long productId = fixtures.product(10, clock.instant().plus(Duration.ofMinutes(2))).getId();
		queueService.enter(productId, 1L);
		queueService.enter(productId, 2L);

		clock.advance(Duration.ofMinutes(2));
		queueService.getStatus(productId, 2L);
		queueService.promoteAll();

		assertThat(queueService.getStatus(productId, 1L).state()).isEqualTo(NONE);
		assertThat(queueService.getStatus(productId, 2L).state()).isEqualTo(ENTERED);
	}

	@Test
	void orderNeedsOwnTokenAndReleasesPlace() {
		Product product = fixtures.openProduct(10);
		Long productId = product.getId();
		Long buyer = fixtures.user().getId();
		Long other = fixtures.user().getId();
		OrderCreateRequest request = new OrderCreateRequest(productId, 1);
		queueService.enter(productId, buyer);
		queueService.enter(productId, other);
		queueService.promoteAll();
		String token = queueService.getStatus(productId, buyer).token();

		assertThatThrownBy(() -> queuedOrderService.place(buyer, "key-00000001", null, request))
			.isInstanceOf(BusinessException.class);
		assertThatThrownBy(() -> queuedOrderService.place(other, "key-00000001", token, request))
			.isInstanceOf(BusinessException.class);

		OrderResponse order = queuedOrderService.place(buyer, "key-00000001", token, request);
		assertThat(queueService.getStatus(productId, buyer).state()).isEqualTo(NONE);

		// 응답을 못 받아 다시 보내도 같은 주문을 받고, 새 주문에는 토큰을 다시 쓸 수 없다
		assertThat(queuedOrderService.place(buyer, "key-00000001", token, request).id()).isEqualTo(order.id());
		assertThatThrownBy(() -> queuedOrderService.place(buyer, "key-00000002", token, request))
			.isInstanceOf(BusinessException.class);
		assertThat(fixtures.remaining(productId)).isEqualTo(9);
	}

	@Test
	void soldOutBuyerReleasesPlaceButPartialShortageKeepsIt() {
		Long productId = fixtures.openProduct(1).getId();
		Long buyer = fixtures.user().getId();
		queueService.enter(productId, buyer);
		queueService.promoteAll();
		String token = queueService.getStatus(productId, buyer).token();

		// 1개 남았는데 2개를 주문한 사람은 수량을 줄여 다시 시도할 수 있다
		assertThatThrownBy(() -> queuedOrderService.place(buyer, "key-00000001", token, new OrderCreateRequest(productId, 2)))
			.isInstanceOf(BusinessException.class);
		assertThat(queueService.getStatus(productId, buyer).state()).isEqualTo(ENTERED);

		productService.changeStock(productId, 0);
		assertThatThrownBy(() -> queuedOrderService.place(buyer, "key-00000001", token, new OrderCreateRequest(productId, 1)))
			.isInstanceOf(BusinessException.class);
		assertThat(queueService.getStatus(productId, buyer).state()).isEqualTo(NONE);
	}

	@Test
	void buyerAtPurchaseLimitReleasesPlace() {
		Long productId = fixtures.limitedProduct(10, 2).getId();
		Long buyer = fixtures.user().getId();
		orderService.place(buyer, "key-00000001", new OrderCreateRequest(productId, 1));
		queueService.enter(productId, buyer);
		queueService.promoteAll();
		String token = queueService.getStatus(productId, buyer).token();

		// 2개는 못 사도 1개는 더 살 수 있으므로 자리를 남겨 둔다
		assertThatThrownBy(() -> queuedOrderService.place(buyer, "key-00000002", token, new OrderCreateRequest(productId, 2)))
			.isInstanceOf(BusinessException.class);
		assertThat(queueService.getStatus(productId, buyer).state()).isEqualTo(ENTERED);

		orderService.place(buyer, "key-00000003", new OrderCreateRequest(productId, 1));
		assertThatThrownBy(() -> queuedOrderService.place(buyer, "key-00000004", token, new OrderCreateRequest(productId, 1)))
			.isInstanceOf(BusinessException.class);
		assertThat(queueService.getStatus(productId, buyer).state()).isEqualTo(NONE);
	}

	/** 먼저 끝난 요청이 마지막 재고와 입장 토큰을 써도, 겹친 재전송은 품절이나 403이 아니라 같은 주문을 받는다. */
	@Test
	void duplicatedRequestsForLastItemAllGetTheSameOrder() throws Exception {
		for (int round = 0; round < 10; round++) {
			Long productId = fixtures.openProduct(1).getId();
			Long buyer = fixtures.user().getId();
			queueService.enter(productId, buyer);
			queueService.promoteAll();
			String token = queueService.getStatus(productId, buyer).token();
			Set<Long> orderIds = ConcurrentHashMap.newKeySet();

			var result = ConcurrentRunner.run(10, 10, i -> orderIds.add(
				queuedOrderService.place(buyer, "key-00000001", token, new OrderCreateRequest(productId, 1)).id()));

			assertThat(result.failures()).isEmpty();
			assertThat(orderIds).hasSize(1);
		}
	}

	@Test
	void queueApiRequiresLoginAndExistingProduct() throws Exception {
		Long productId = fixtures.openProduct(1).getId();
		mvc.perform(post("/api/v1/products/" + productId + "/queue").with(csrf())).andExpect(status().isUnauthorized());

		LoginUser loginUser = new LoginUser(fixtures.user());
		mvc.perform(post("/api/v1/products/" + productId + "/queue").with(csrf()).with(user(loginUser)))
			.andExpect(status().isOk()).andExpect(jsonPath("$.data.state").value("WAITING"));
		mvc.perform(delete("/api/v1/products/" + productId + "/queue").with(csrf()).with(user(loginUser)))
			.andExpect(status().isOk());
		mvc.perform(get("/api/v1/products/" + productId + "/queue").with(user(loginUser)))
			.andExpect(status().isOk()).andExpect(jsonPath("$.data.state").value("NONE"));
		mvc.perform(post("/api/v1/products/0/queue").with(csrf()).with(user(loginUser)))
			.andExpect(status().isNotFound());
	}
}
