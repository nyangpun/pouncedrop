package com.backend.domain.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.backend.domain.order.service.OptimisticRetry;
import com.backend.domain.product.entity.Product;
import com.backend.domain.user.entity.User;
import com.backend.global.exception.BusinessException;
import com.backend.global.exception.ErrorCode;
import com.backend.support.ConcurrentRunner;
import com.backend.support.Fixtures;
import com.backend.support.IntegrationTest;

/**
 * 재고 차감 방식 비교 실험. 방식 말고 다른 차이가 끼지 않도록 모두 같은 SQL 수준(JdbcTemplate)으로,
 * "재고 차감 + 주문 1건 저장"만 한다. 환경변수 LOCK_ROUNDS로 반복 횟수를 정하고 중앙값을 출력한다.
 */
class LockComparisonTests extends IntegrationTest {

	private static final int REQUESTS = 500;
	private static final int THREADS = 32;
	private static final int ROUNDS = Integer.parseInt(System.getenv().getOrDefault("LOCK_ROUNDS", "1"));

	private static final RedisScript<Long> REDIS_DECREASE = RedisScript.of("""
		if tonumber(redis.call('GET', KEYS[1]) or '0') < tonumber(ARGV[1]) then
			return 0
		end
		redis.call('DECRBY', KEYS[1], ARGV[1])
		return 1
		""", Long.class);

	private enum Strategy {
		NO_LOCK, OPTIMISTIC_NO_RETRY, OPTIMISTIC, PESSIMISTIC, ATOMIC_UPDATE, REDIS
	}

	private record Round(int sold, int remaining, int conflicts, long millis, String failures) {
	}

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private StringRedisTemplate redis;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@Autowired
	private OptimisticRetry optimisticRetry;

	@Autowired
	private Fixtures fixtures;

	private final AtomicInteger conflicts = new AtomicInteger();

	private int read(long productId, String suffix) {
		return jdbc.queryForObject("select quantity from stock where product_id = ?" + suffix, Integer.class, productId);
	}

	private void requireStock(boolean enough) {
		if (!enough) {
			throw new BusinessException(ErrorCode.OUT_OF_STOCK);
		}
	}

	private void insertOrder(long productId, long userId) {
		jdbc.update("""
			insert into orders (user_id, product_id, quantity, unit_price, total_amount, status,
				idempotency_key, payment_deadline, created_at, updated_at)
			values (?, ?, 1, 10000, 10000, 'PENDING_PAYMENT', gen_random_uuid()::text, now(), now(), now())
			""", userId, productId);
	}

	private void optimistic(TransactionTemplate tx, long productId, long userId) {
		try {
			tx.executeWithoutResult(status -> {
				var row = jdbc.queryForMap("select quantity, version from stock where product_id = ?", productId);
				requireStock((int)row.get("quantity") >= 1);
				insertOrder(productId, userId);
				int updated = jdbc.update(
					"update stock set quantity = ?, version = version + 1 where product_id = ? and version = ?",
					(int)row.get("quantity") - 1, productId, row.get("version"));
				if (updated == 0) {
					throw new ObjectOptimisticLockingFailureException("stock", productId);
				}
			});
		} catch (ObjectOptimisticLockingFailureException e) {
			conflicts.incrementAndGet();
			throw e;
		}
	}

	private void order(Strategy strategy, long productId, long userId) {
		TransactionTemplate tx = new TransactionTemplate(transactionManager);
		switch (strategy) {
			case NO_LOCK -> tx.executeWithoutResult(status -> {
				int quantity = read(productId, "");
				requireStock(quantity >= 1);
				insertOrder(productId, userId);
				jdbc.update("update stock set quantity = ? where product_id = ?", quantity - 1, productId);
			});
			case OPTIMISTIC_NO_RETRY -> optimistic(tx, productId, userId);
			case OPTIMISTIC -> optimisticRetry.run(() -> {
				optimistic(tx, productId, userId);
				return null;
			});
			case PESSIMISTIC -> tx.executeWithoutResult(status -> {
				int quantity = read(productId, " for update");
				requireStock(quantity >= 1);
				insertOrder(productId, userId);
				jdbc.update("update stock set quantity = ? where product_id = ?", quantity - 1, productId);
			});
			case ATOMIC_UPDATE -> tx.executeWithoutResult(status -> {
				insertOrder(productId, userId);
				requireStock(jdbc.update("""
					update stock set quantity = quantity - 1, version = version + 1
					where product_id = ? and quantity >= 1
					""", productId) == 1);
			});
			case REDIS -> {
				String key = "experiment:stock:" + productId;
				requireStock(redis.execute(REDIS_DECREASE, List.of(key), "1") == 1);
				try {
					tx.executeWithoutResult(status -> insertOrder(productId, userId));
				} catch (RuntimeException e) {
					redis.opsForValue().increment(key);
					throw e;
				}
			}
		}
	}

	private Round runOnce(Strategy strategy, int stock, List<User> users) throws Exception {
		Product product = fixtures.openProduct(stock);
		String redisKey = "experiment:stock:" + product.getId();
		redis.opsForValue().set(redisKey, String.valueOf(stock));
		conflicts.set(0);

		var result = ConcurrentRunner.run(REQUESTS, THREADS,
			i -> order(strategy, product.getId(), users.get(i).getId()));

		int sold = jdbc.queryForObject("select count(*) from orders where product_id = ?", Integer.class, product.getId());
		int remaining = strategy == Strategy.REDIS
			? Integer.parseInt(redis.opsForValue().get(redisKey))
			: fixtures.remaining(product.getId());
		redis.delete(redisKey);
		// 결제 대기 주문이 남으면 뒤에 도는 만료 테스트가 모두 처리하느라 느려진다
		jdbc.update("delete from orders where product_id = ?", product.getId());
		assertThat(result.success()).isEqualTo(sold);
		return new Round(sold, remaining, conflicts.get(), result.elapsed().toMillis(), result.failures().toString());
	}

	private Round median(Strategy strategy, int stock, List<User> users) throws Exception {
		List<Round> rounds = new ArrayList<>();
		for (int i = 0; i < ROUNDS; i++) {
			Round round = runOnce(strategy, stock, users);
			// 속도와 상관없이 모든 회차에서 맞아야 하는 조건
			if (strategy == Strategy.NO_LOCK) {
				assertThat(round.sold() + round.remaining()).isGreaterThan(stock);
			} else {
				assertThat(round.sold() + round.remaining()).isEqualTo(stock);
			}
			rounds.add(round);
		}
		rounds.sort(Comparator.comparingLong(Round::millis));
		Round median = rounds.get(rounds.size() / 2);
		System.out.printf("LOCK | %s | stock=%d | sold=%d | remaining=%d | conflicts=%d | %dms (%d~%d) | %s%n",
			strategy, stock, median.sold(), median.remaining(), median.conflicts(), median.millis(),
			rounds.getFirst().millis(), rounds.getLast().millis(), median.failures());
		return median;
	}

	@Test
	void compareWhenStockRunsOut() throws Exception {
		List<User> users = fixtures.users(REQUESTS);
		runOnce(Strategy.PESSIMISTIC, REQUESTS, users); // JIT, 커넥션 풀 예열

		assertThat(median(Strategy.NO_LOCK, 100, users).sold()).isGreaterThan(100);
		median(Strategy.OPTIMISTIC_NO_RETRY, 100, users);
		for (Strategy strategy : List.of(Strategy.OPTIMISTIC, Strategy.PESSIMISTIC, Strategy.ATOMIC_UPDATE, Strategy.REDIS)) {
			assertThat(median(strategy, 100, users).sold()).as(strategy.name()).isEqualTo(100);
		}
	}

	@Test
	void compareWhenEveryoneCanBuy() throws Exception {
		List<User> users = fixtures.users(REQUESTS);
		runOnce(Strategy.PESSIMISTIC, REQUESTS, users);

		median(Strategy.OPTIMISTIC_NO_RETRY, REQUESTS, users);
		median(Strategy.OPTIMISTIC, REQUESTS, users);
		for (Strategy strategy : List.of(Strategy.PESSIMISTIC, Strategy.ATOMIC_UPDATE, Strategy.REDIS)) {
			assertThat(median(strategy, REQUESTS, users).sold()).as(strategy.name()).isEqualTo(REQUESTS);
		}
	}
}
