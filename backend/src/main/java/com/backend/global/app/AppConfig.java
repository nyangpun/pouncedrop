package com.backend.global.app;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.querydsl.jpa.impl.JPAQueryFactory;

import jakarta.persistence.EntityManager;

@Configuration
public class AppConfig {

	// 오픈 시각과 결제 기한을 테스트에서 조절할 수 있도록 시계를 주입한다
	@Bean
	public Clock clock() {
		return Clock.systemUTC();
	}

	@Bean
	public JPAQueryFactory jpaQueryFactory(EntityManager entityManager) {
		return new JPAQueryFactory(entityManager);
	}
}
