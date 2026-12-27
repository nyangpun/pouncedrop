package com.backend.domain.order.service;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Component;

import com.backend.global.exception.BusinessException;
import com.backend.global.exception.ErrorCode;

/** 낙관적 락 충돌이 나면 새 트랜잭션으로 다시 시도한다. 반드시 트랜잭션 밖에서 부른다. */
@Component
public class OptimisticRetry {

	static final int MAX_ATTEMPTS = 30;
	private static final int MAX_BACKOFF_MILLIS = 50;

	public <T> T run(Supplier<T> transaction) {
		for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
			try {
				return transaction.get();
			} catch (ObjectOptimisticLockingFailureException e) {
				backoff(attempt);
			}
		}
		throw new BusinessException(ErrorCode.STOCK_CONFLICT);
	}

	// 충돌한 요청들이 같은 순간에 다시 부딪히지 않도록 무작위로 쉰다
	private void backoff(int attempt) {
		try {
			Thread.sleep(ThreadLocalRandom.current().nextInt(1, Math.min(MAX_BACKOFF_MILLIS, 5 * attempt) + 1));
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new BusinessException(ErrorCode.STOCK_CONFLICT);
		}
	}
}
