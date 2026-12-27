package com.backend.domain.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import com.backend.domain.order.service.OptimisticRetry;
import com.backend.global.exception.BusinessException;
import com.backend.global.exception.ErrorCode;

class OptimisticRetryTests {

	private final OptimisticRetry retry = new OptimisticRetry();
	private final AtomicInteger calls = new AtomicInteger();

	private String conflictUntil(int successAt) {
		if (calls.incrementAndGet() < successAt) {
			throw new ObjectOptimisticLockingFailureException("stock", 1L);
		}
		return "ok";
	}

	private void assertConflict(int successAt) {
		assertThatThrownBy(() -> retry.run(() -> conflictUntil(successAt)))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.STOCK_CONFLICT));
	}

	@Test
	void retriesOnlyConflicts() {
		assertThat(retry.run(() -> conflictUntil(3))).isEqualTo("ok");
		assertThat(calls).hasValue(3);

		assertThatThrownBy(() -> retry.run(() -> {
			calls.incrementAndGet();
			throw new BusinessException(ErrorCode.OUT_OF_STOCK);
		})).isInstanceOf(BusinessException.class);
		assertThat(calls).as("품절은 다시 시도하지 않는다").hasValue(4);
	}

	@Test
	void givesUpAfterLimit() {
		assertConflict(Integer.MAX_VALUE);
		assertThat(calls).hasValue(30);
	}

	@Test
	void stopsWhenInterrupted() {
		Thread.currentThread().interrupt();
		assertConflict(Integer.MAX_VALUE);
		assertThat(calls).hasValue(1);
		assertThat(Thread.interrupted()).as("중단 표시를 지우지 않는다").isTrue();
	}
}
