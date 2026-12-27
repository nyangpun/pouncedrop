package com.backend;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

import com.backend.support.IntegrationTest;

class BackendApplicationTests extends IntegrationTest {

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private StringRedisTemplate redisTemplate;

	@Test
	void connectsToPostgresAndRedis() {
		assertThat(jdbcTemplate.queryForObject("select 1", Integer.class)).isEqualTo(1);

		redisTemplate.opsForValue().set("ping", "pong");
		assertThat(redisTemplate.opsForValue().get("ping")).isEqualTo("pong");
	}
}
