package com.backend.global.initData;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.backend.domain.product.dto.ProductCreateRequest;
import com.backend.domain.product.repository.ProductRepository;
import com.backend.domain.product.service.ProductService;
import com.backend.domain.user.entity.AuthProvider;
import com.backend.domain.user.entity.Role;
import com.backend.domain.user.repository.UserRepository;
import com.backend.domain.user.service.UserService;

import lombok.RequiredArgsConstructor;

/** 개발용 초기 데이터. 관리자는 환경변수로 이메일과 비밀번호를 준 경우에만 만든다. */
@Component
@Profile("dev")
@RequiredArgsConstructor
public class BaseInitData implements ApplicationRunner {

	private final UserService userService;
	private final UserRepository userRepository;
	private final ProductService productService;
	private final ProductRepository productRepository;
	private final Clock clock;

	@Value("${custom.admin.email:}")
	private String adminEmail;

	@Value("${custom.admin.password:}")
	private String adminPassword;

	@Override
	public void run(ApplicationArguments args) {
		createAdmin();
		createProducts();
	}

	private void createAdmin() {
		if (adminEmail.isBlank() || adminPassword.isBlank()) {
			return;
		}
		String email = UserService.normalizeEmail(adminEmail);
		if (userRepository.findByProviderAndProviderId(AuthProvider.LOCAL, email).isEmpty()) {
			userService.createLocal(email, adminPassword, "관리자", Role.ADMIN);
		}
	}

	private void createProducts() {
		if (productRepository.count() > 0) {
			return;
		}
		Instant now = clock.instant();
		productService.create(new ProductCreateRequest("고양이 용사 아크릴 스탠드", "초회 한정 100개",
			15_000L, 2, 2, now, 100));
		productService.create(new ProductCreateRequest("픽셀 던전 OST LP", "넘버링 한정반",
			49_000L, 1, 1, now.plus(Duration.ofMinutes(10)), 30));
	}
}
