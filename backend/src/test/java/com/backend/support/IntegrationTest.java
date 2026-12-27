package com.backend.support;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;

import com.backend.domain.payment.gateway.PaymentGateway;

/**
 * PostgreSQL, Redis 컨테이너를 JVM마다 한 번만 띄워 모든 통합 테스트가 공유한다.
 * 컨테이너는 테스트 JVM이 끝나면 Testcontainers(Ryuk)가 정리한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({Fixtures.class, TestClock.Config.class})
@ActiveProfiles("test")
public abstract class IntegrationTest {

	@ServiceConnection
	protected static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

	@ServiceConnection(name = "redis")
	protected static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.4").withExposedPorts(6379);

	@Autowired
	protected TestClock clock;

	// 외부로 나가는 호출. 실제 모의 구현으로 동작하면서 호출 여부를 확인할 수 있다
	@MockitoSpyBean
	protected PaymentGateway paymentGateway;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	/** 앞선 테스트가 남긴 미결제 주문을 정리한다. 만료나 결제 확정 작업이 그 주문까지 처리하지 않게 한다. */
	@BeforeEach
	void resetSharedState() {
		clock.reset();
		jdbcTemplate.update("update payment set status = 'FAILED' where status in ('IN_PROGRESS', 'UNKNOWN')");
		jdbcTemplate.update("update refund set status = 'FAILED' where status = 'REQUESTED'");
		jdbcTemplate.update("update orders set status = 'CANCELLED' where status = 'PENDING_PAYMENT'");
	}

	static {
		POSTGRES.start();
		REDIS.start();
	}
}
