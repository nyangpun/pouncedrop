package com.backend.support;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import com.backend.global.exception.BusinessException;

/** 같은 작업을 여러 스레드에서 동시에 시작하고 결과를 모은다. */
public final class ConcurrentRunner {

	@FunctionalInterface
	public interface Task {
		void run(int index) throws Exception;
	}

	public record Result(int success, Map<String, Integer> failures, Duration elapsed) {
	}

	private ConcurrentRunner() {
	}

	public static Result run(int requests, int threads, Task task) throws InterruptedException {
		AtomicInteger success = new AtomicInteger();
		Map<String, Integer> failures = new ConcurrentHashMap<>();
		CountDownLatch start = new CountDownLatch(1);
		CountDownLatch done = new CountDownLatch(requests);

		try (var executor = Executors.newFixedThreadPool(threads)) {
			for (int i = 0; i < requests; i++) {
				int index = i;
				executor.submit(() -> {
					try {
						start.await();
						task.run(index);
						success.incrementAndGet();
					} catch (BusinessException e) {
						failures.merge(e.getErrorCode().name(), 1, Integer::sum);
					} catch (Exception e) {
						failures.merge(e.getClass().getSimpleName(), 1, Integer::sum);
					} finally {
						done.countDown();
					}
				});
			}
			long startedAt = System.nanoTime();
			start.countDown();
			if (!done.await(60, TimeUnit.SECONDS)) {
				executor.shutdownNow();
				throw new IllegalStateException("동시 요청이 60초 안에 끝나지 않았습니다");
			}
			return new Result(success.get(), failures, Duration.ofNanos(System.nanoTime() - startedAt));
		}
	}
}
