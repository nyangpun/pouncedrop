package com.backend.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import com.backend.domain.order.dto.OrderCreateRequest;
import com.backend.domain.order.entity.OrderStatus;
import com.backend.domain.order.service.OrderService;
import com.backend.domain.user.entity.User;
import com.backend.global.security.LoginUser;
import com.backend.support.Fixtures;
import com.backend.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;

class SecurityTests extends IntegrationTest {

	/** 로그인 없이 부를 수 있는 API. 여기에 없는 API는 모두 로그인이 필요해야 한다. */
	private static final Set<String> PUBLIC_APIS = Set.of(
		"POST /api/v1/users", "GET /api/v1/auth/csrf", "GET /api/v1/products", "GET /api/v1/products/{id}");

	private record Api(HttpMethod method, String pattern) {

		String path() {
			return pattern.replaceAll("\\{[^}]+}", "1");
		}

		@Override
		public String toString() {
			return method + " " + pattern;
		}
	}

	@Autowired
	private MockMvc mvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private OrderService orderService;

	@Autowired
	@Qualifier("requestMappingHandlerMapping")
	private RequestMappingHandlerMapping handlerMapping;

	@Autowired
	private Fixtures fixtures;

	private User owner;
	private User stranger;
	private Long orderId;

	@BeforeEach
	void setUp() {
		owner = fixtures.user();
		stranger = fixtures.user();
		orderId = orderService.place(owner.getId(), "key-00000001",
			new OrderCreateRequest(fixtures.openProduct(5).getId(), 1)).id();
	}

	/** 코드에 있는 API를 모두 훑으므로 새 API를 추가하면서 권한을 빠뜨려도 잡힌다. */
	private Stream<Api> apis() {
		return handlerMapping.getHandlerMethods().keySet().stream()
			.flatMap(info -> info.getMethodsCondition().getMethods().stream()
				.flatMap(method -> info.getPatternValues().stream()
					.map(pattern -> new Api(method.asHttpMethod(), pattern))))
			.filter(api -> api.pattern().startsWith("/api/"));
	}

	@Test
	void everyApiExceptPublicOnesRequiresLogin() throws Exception {
		assertThat(apis()).hasSizeGreaterThan(15);
		for (Api api : apis().filter(api -> !PUBLIC_APIS.contains(api.toString())).toList()) {
			int status = mvc.perform(request(api.method(), api.path()).with(csrf())).andReturn().getResponse().getStatus();
			assertThat(status).as(api.toString()).isEqualTo(401);
		}
	}

	@Test
	void everyAdminApiRejectsNormalMember() throws Exception {
		for (Api api : apis().filter(api -> api.pattern().startsWith("/api/v1/admin/")).toList()) {
			int status = mvc.perform(request(api.method(), api.path()).with(csrf()).with(user(new LoginUser(stranger))))
				.andReturn().getResponse().getStatus();
			assertThat(status).as(api.toString()).isEqualTo(403);
		}
	}

	@Test
	void everyChangingApiRequiresCsrfToken() throws Exception {
		for (Api api : apis().filter(api -> api.method() != HttpMethod.GET).toList()) {
			int status = mvc.perform(request(api.method(), api.path()).with(user(new LoginUser(fixtures.admin()))))
				.andReturn().getResponse().getStatus();
			assertThat(status).as(api.toString()).isEqualTo(403);
		}
	}

	@Test
	void strangerCannotTouchOthersOrder() throws Exception {
		String url = "/api/v1/orders/" + orderId;
		for (MockHttpServletRequestBuilder request : new MockHttpServletRequestBuilder[] {
			get(url), get(url + "/payments"), post(url + "/cancel"), post(url + "/refund"),
			post(url + "/payments").header("Idempotency-Key", "steal-key-0001")
				.contentType(MediaType.APPLICATION_JSON).content("{\"cardToken\":\"mock-approve\"}")}) {
			mvc.perform(request.with(csrf()).with(user(new LoginUser(stranger))))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
		}
		assertThat(orderService.getMine(owner.getId(), orderId).order().status()).isEqualTo(OrderStatus.PENDING_PAYMENT);
	}

	@Test
	void sessionIdChangesOnLogin() throws Exception {
		String email = Fixtures.uniqueEmail();
		signup(email, "회원").andExpect(status().isCreated());
		MockHttpSession session = new MockHttpSession();
		String before = session.getId();

		mvc.perform(post("/api/v1/auth/login").session(session).with(csrf())
			.param("email", email).param("password", "test-password")).andExpect(status().isOk());
		assertThat(session.getId()).isNotEqualTo(before);
	}

	@Test
	void onlyFrontOriginIsAllowed() throws Exception {
		mvc.perform(options("/api/v1/orders").header("Origin", "http://localhost:3000")
				.header("Access-Control-Request-Method", "POST").header("Access-Control-Request-Headers", "idempotency-key"))
			.andExpect(status().isOk())
			.andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
		mvc.perform(options("/api/v1/orders").header("Origin", "https://evil.example.com")
				.header("Access-Control-Request-Method", "POST"))
			.andExpect(status().isForbidden())
			.andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
	}

	private ResultActions signup(String email, String nickname) throws Exception {
		return mvc.perform(post("/api/v1/users").with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content(objectMapper.writeValueAsString(
				Map.of("email", email, "password", "test-password", "nickname", nickname))));
	}

	/** PostgreSQL 문자열에는 NUL 문자를 저장할 수 없다. 걸러 내지 않으면 서버 오류가 된다. */
	@Test
	void nulCharacterIsRejectedAsBadInput() throws Exception {
		signup(Fixtures.uniqueEmail(), "닉\u0000네임").andExpect(status().isBadRequest());
		mvc.perform(get("/api/v1/products").param("keyword", "\u0000")).andExpect(status().isBadRequest());
		mvc.perform(post("/api/v1/admin/products").with(csrf()).with(user(new LoginUser(fixtures.admin())))
				.contentType(MediaType.APPLICATION_JSON)
				.content(objectMapper.writeValueAsString(Map.of("name", "상\u0000품", "description", "", "price", 1,
					"maxPerOrder", 1, "maxPerUser", 1, "openAt", "2030-01-01T00:00:00Z", "totalQuantity", 1))))
			.andExpect(status().isBadRequest());
	}

	@Test
	void loginWithNulCharacterFailsQuietly() throws Exception {
		mvc.perform(post("/api/v1/auth/login").with(csrf()).param("email", "a\u0000@example.com").param("password", "x"))
			.andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("LOGIN_FAILED"));
	}

	@ParameterizedTest
	@ValueSource(strings = {"+1000000000-12-31T23:59:59Z", "-1000000000-01-01T00:00:00Z", "1e400"})
	void extremeOpenTimeIsRejectedAsBadInput(String openAt) throws Exception {
		mvc.perform(post("/api/v1/admin/products").with(csrf()).with(user(new LoginUser(fixtures.admin())))
				.contentType(MediaType.APPLICATION_JSON)
				.content(objectMapper.writeValueAsString(Map.of("name", "상품", "description", "", "price", 1,
					"maxPerOrder", 1, "maxPerUser", 1, "openAt", openAt, "totalQuantity", 1))))
			.andExpect(status().isBadRequest());
	}

	@Test
	void searchKeywordIsNotTreatedAsPattern() throws Exception {
		mvc.perform(get("/api/v1/products").param("keyword", "%")).andExpect(jsonPath("$.data.totalItems").value(0));
		mvc.perform(get("/api/v1/products").param("keyword", "상품")).andExpect(jsonPath("$.data.totalItems").value(not(0)));
	}
}
