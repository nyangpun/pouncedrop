package com.backend.domain.queue.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

import com.backend.domain.product.service.ProductOpenTimeChanged;
import com.backend.domain.product.service.ProductService;
import com.backend.domain.queue.dto.QueueStatusResponse;
import com.backend.global.exception.BusinessException;
import com.backend.global.exception.ErrorCode;

import lombok.RequiredArgsConstructor;

/**
 * 상품별 대기열. 상태는 모두 Redis에 있고, 여러 키를 함께 바꾸는 작업은 Lua로 묶어 원자적으로 처리한다.
 * <ul>
 *   <li>waiting: 대기자 (점수 = 들어온 순서)</li>
 *   <li>active: 입장한 사람 (점수 = 입장 만료 시각)</li>
 *   <li>seen: 대기자의 마지막 조회 시각. 창을 닫은 사람을 걸러 낸다</li>
 *   <li>tokens: 입장 토큰</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@EnableConfigurationProperties(QueueProperties.class)
public class QueueService {

	// 대기열이 있는 상품 목록 (점수 = 오픈 시각). 오픈 전에는 입장시키지 않는다
	private static final String PRODUCTS_KEY = "queue:products";

	@SuppressWarnings("rawtypes")
	private static final RedisScript<List> TOUCH = RedisScript.of(new ClassPathResource("redis/queue-touch.lua"), List.class);
	private static final RedisScript<Long> PROMOTE = RedisScript.of(new ClassPathResource("redis/queue-promote.lua"), Long.class);
	private static final RedisScript<Long> VERIFY = RedisScript.of(new ClassPathResource("redis/queue-verify.lua"), Long.class);

	private final StringRedisTemplate redis;
	private final ProductService productService;
	private final QueueProperties properties;
	private final Clock clock;

	/** 이미 줄을 섰거나 입장했으면 순서가 바뀌지 않는다. 오픈 전에도 줄을 설 수 있다. */
	public QueueStatusResponse enter(Long productId, Long userId) {
		Instant openAt = productService.get(productId).openAt();
		redis.opsForZSet().add(PRODUCTS_KEY, productId.toString(), openAt.toEpochMilli());
		return touch(productId, userId, true);
	}

	public QueueStatusResponse getStatus(Long productId, Long userId) {
		return touch(productId, userId, false);
	}

	private QueueStatusResponse touch(Long productId, Long userId, boolean join) {
		List<?> result = redis.execute(TOUCH,
			List.of(key(productId, "waiting"), key(productId, "active"), key(productId, "seen"),
				key(productId, "tokens"), key(productId, "seq")),
			userId.toString(), String.valueOf(clock.millis()), join ? "1" : "0");

		return switch (QueueStatusResponse.State.valueOf((String)result.getFirst())) {
			case NONE -> QueueStatusResponse.none();
			case WAITING -> QueueStatusResponse.waiting(
				Long.parseLong((String)result.get(1)), Long.parseLong((String)result.get(2)));
			case ENTERED -> QueueStatusResponse.entered((String)result.get(1),
				Instant.ofEpochMilli((long)Double.parseDouble((String)result.get(2))));
		};
	}

	/** 대기를 그만두거나, 주문을 마쳐 자리를 비운다. */
	public void leave(Long productId, Long userId) {
		String member = userId.toString();
		redis.opsForZSet().remove(key(productId, "waiting"), member);
		redis.opsForZSet().remove(key(productId, "seen"), member);
		redis.opsForHash().delete(key(productId, "tokens"), member);
		redis.opsForZSet().remove(key(productId, "active"), member);
	}

	public void verifyEntry(Long productId, Long userId, String token) {
		Long valid = redis.execute(VERIFY, List.of(key(productId, "active"), key(productId, "tokens")),
			userId.toString(), String.valueOf(clock.millis()), token == null ? "" : token);
		if (valid == null || valid != 1) {
			throw new BusinessException(ErrorCode.QUEUE_ENTRY_REQUIRED);
		}
	}

	/** 판매가 시작된 모든 상품에서 빈자리만큼 입장시킨다. 여러 서버가 동시에 불러도 정원을 넘지 않는다. */
	public void promoteAll() {
		Set<String> productIds = redis.opsForZSet().rangeByScore(PRODUCTS_KEY, 0, clock.millis());
		if (productIds != null) {
			productIds.forEach(id -> promote(Long.valueOf(id)));
		}
	}

	private long promote(Long productId) {
		Instant now = clock.instant();
		Long promoted = redis.execute(PROMOTE,
			List.of(key(productId, "waiting"), key(productId, "active"), key(productId, "seen"), key(productId, "tokens")),
			String.valueOf(now.toEpochMilli()),
			String.valueOf(now.plus(properties.entryTtl()).toEpochMilli()),
			String.valueOf(properties.capacity()),
			String.valueOf(now.minus(properties.heartbeatTimeout()).toEpochMilli()),
			UUID.randomUUID().toString());
		return promoted == null ? 0 : promoted;
	}

	/** 줄이 생긴 뒤 관리자가 오픈 시각을 바꾸면 입장 시작 시각도 따라 바꾼다. */
	@TransactionalEventListener
	public void onOpenTimeChanged(ProductOpenTimeChanged event) {
		String member = event.productId().toString();
		if (redis.opsForZSet().score(PRODUCTS_KEY, member) != null) {
			redis.opsForZSet().add(PRODUCTS_KEY, member, event.openAt().toEpochMilli());
		}
	}

	// 중괄호는 Redis Cluster에서 한 상품의 키를 같은 슬롯에 두기 위한 해시 태그다
	private String key(Long productId, String name) {
		return "queue:{" + productId + "}:" + name;
	}
}
