package com.backend.global;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import com.backend.domain.product.repository.ProductRepository;
import com.backend.domain.product.service.ProductService;
import com.backend.domain.user.entity.Role;
import com.backend.domain.user.repository.UserRepository;
import com.backend.domain.user.service.UserService;
import com.backend.global.initData.BaseInitData;

/** 관리자는 dev 프로필에서 비밀번호를 설정한 경우에만 생긴다. */
class BaseInitDataTests {

	private final UserService userService = mock(UserService.class);

	private ApplicationContextRunner context(String profile) {
		return new ApplicationContextRunner()
			.withInitializer(context -> context.getEnvironment().setActiveProfiles(profile))
			.withBean(UserService.class, () -> userService)
			.withBean(UserRepository.class, () -> mock(UserRepository.class))
			.withBean(ProductService.class, () -> mock(ProductService.class))
			.withBean(ProductRepository.class, () -> mock(ProductRepository.class))
			.withBean(Clock.class, Clock::systemUTC)
			.withUserConfiguration(BaseInitData.class);
	}

	@Test
	void adminIsCreatedFromSettingsInDev() {
		context("dev").withPropertyValues("custom.admin.email=Admin@Example.com", "custom.admin.password=test-password")
			.run(context -> {
				context.getBean(BaseInitData.class).run(null);
				verify(userService).createLocal(eq("admin@example.com"), eq("test-password"), anyString(), eq(Role.ADMIN));
			});
	}

	@Test
	void adminIsNotCreatedWithoutPassword() {
		context("dev").withPropertyValues("custom.admin.email=admin@example.com", "custom.admin.password=")
			.run(context -> {
				context.getBean(BaseInitData.class).run(null);
				verifyNoInteractions(userService);
			});
	}

	@Test
	void adminIsNeverCreatedInProd() {
		context("prod").withPropertyValues("custom.admin.email=admin@example.com", "custom.admin.password=test-password")
			.run(context -> assertThat(context).doesNotHaveBean(BaseInitData.class));
	}
}
