package com.backend.support;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import org.springframework.boot.test.context.TestComponent;

import com.backend.domain.product.entity.Product;
import com.backend.domain.product.entity.Stock;
import com.backend.domain.product.repository.ProductRepository;
import com.backend.domain.product.repository.StockRepository;
import com.backend.domain.user.entity.Role;
import com.backend.domain.user.entity.User;
import com.backend.domain.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

/** 테스트마다 겹치지 않는 데이터를 만든다. 테이블을 비우지 않아도 서로 영향을 주지 않는다. */
@TestComponent
@RequiredArgsConstructor
public class Fixtures {

	public static final long PRICE = 10_000;

	private final UserRepository userRepository;
	private final ProductRepository productRepository;
	private final StockRepository stockRepository;

	public static String uniqueEmail() {
		return UUID.randomUUID() + "@example.com";
	}

	public User user() {
		return userRepository.save(User.local(uniqueEmail(), "encoded", "회원", Role.USER));
	}

	public User admin() {
		return userRepository.save(User.local(uniqueEmail(), "encoded", "관리자", Role.ADMIN));
	}

	public List<User> users(int count) {
		return userRepository.saveAll(IntStream.range(0, count)
			.mapToObj(i -> User.local(uniqueEmail(), "encoded", "회원" + i, Role.USER))
			.toList());
	}

	public Product product(int stock, Instant openAt) {
		return product(stock, openAt, 1_000_000);
	}

	public Product limitedProduct(int stock, int maxPerUser) {
		return product(stock, Instant.now().minusSeconds(60), maxPerUser);
	}

	private Product product(int stock, Instant openAt, int maxPerUser) {
		Product product = productRepository.save(
			new Product("상품 " + UUID.randomUUID(), "설명", PRICE, 5, maxPerUser, openAt));
		stockRepository.save(new Stock(product, stock));
		return product;
	}

	public Product openProduct(int stock) {
		return product(stock, Instant.now().minusSeconds(60));
	}

	public int remaining(Long productId) {
		return stockRepository.findByProductId(productId).orElseThrow().getQuantity();
	}
}
