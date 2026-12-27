package com.backend.domain.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.RequestEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.endpoint.OAuth2AccessTokenResponse;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestOperations;
import org.springframework.web.util.UriComponentsBuilder;

import com.backend.domain.user.entity.AuthProvider;
import com.backend.domain.user.entity.User;
import com.backend.domain.user.repository.UserRepository;
import com.backend.domain.user.service.UserService;
import com.backend.global.security.CustomOAuth2UserService;
import com.backend.support.IntegrationTest;

/** 제공자에게 나가는 두 요청(토큰, 사용자 정보)만 mock으로 바꾸고 나머지 로그인 흐름은 그대로 탄다. */
class OAuth2LoginTests extends IntegrationTest {

	private static final String FRONT_URL = "http://localhost:3000";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private UserService userService;

	@Autowired
	private CustomOAuth2UserService oAuth2UserService;

	@MockitoBean
	private OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> tokenClient;

	private RestOperations userInfoClient;

	@BeforeEach
	void setUp() {
		userInfoClient = mock(RestOperations.class);
		oAuth2UserService.setRestOperations(userInfoClient);
		doReturn(OAuth2AccessTokenResponse.withToken("token")
			.tokenType(OAuth2AccessToken.TokenType.BEARER).expiresIn(60).build())
			.when(tokenClient).getTokenResponse(any());
	}

	private MockHttpSession login(String registrationId, Map<String, Object> attributes) throws Exception {
		doReturn(ResponseEntity.ok(attributes)).when(userInfoClient)
			.exchange(any(RequestEntity.class), any(ParameterizedTypeReference.class));

		var start = mvc.perform(get("/oauth2/authorization/" + registrationId)).andReturn();
		String state = UriComponentsBuilder.fromUriString(start.getResponse().getRedirectedUrl())
			.build(true).getQueryParams().getFirst("state");

		return (MockHttpSession)mvc.perform(get("/login/oauth2/code/" + registrationId)
				.session((MockHttpSession)start.getRequest().getSession(false))
				.param("code", "code")
				.param("state", java.net.URLDecoder.decode(state, java.nio.charset.StandardCharsets.UTF_8)))
			.andExpect(redirectedUrl(FRONT_URL))
			.andReturn().getRequest().getSession(false);
	}

	private Map<String, Object> google(String sub, String email) {
		return Map.of("sub", sub, "email", email, "name", "구글냥");
	}

	private Map<String, Object> kakao(long id) {
		return Map.of("id", id, "kakao_account", Map.of("profile", Map.of("nickname", "카카오냥")));
	}

	@Test
	void firstLoginCreatesMemberAndSecondLoginReusesIt() throws Exception {
		String sub = UUID.randomUUID().toString();
		long before = userRepository.count();

		MockHttpSession session = login("google", google(sub, "a@example.com"));
		User created = userRepository.findByProviderAndProviderId(AuthProvider.GOOGLE, sub).orElseThrow();
		assertThat(created.getNickname()).isEqualTo("구글냥");
		assertThat(created.getPassword()).isNull();
		mvc.perform(get("/api/v1/users/me").session(session))
			.andExpect(status().isOk()).andExpect(jsonPath("$.data.id").value(created.getId()));

		// 구글 계정의 이메일이 바뀌어도 같은 회원이다
		login("google", google(sub, "changed@example.com"));
		assertThat(userRepository.count()).isEqualTo(before + 1);
		verify(userInfoClient, org.mockito.Mockito.times(2))
			.exchange(any(RequestEntity.class), any(ParameterizedTypeReference.class));
	}

	@Test
	void kakaoLoginWorksWithoutEmail() throws Exception {
		long id = System.nanoTime();
		long before = userRepository.count();

		login("kakao", kakao(id));
		login("kakao", kakao(id));

		User user = userRepository.findByProviderAndProviderId(AuthProvider.KAKAO, String.valueOf(id)).orElseThrow();
		assertThat(user.getNickname()).isEqualTo("카카오냥");
		assertThat(user.getEmail()).isNull();
		assertThat(userRepository.count()).isEqualTo(before + 1);
	}

	@Test
	void missingOrLongNicknameIsAccepted() throws Exception {
		String noName = UUID.randomUUID().toString();
		String longName = UUID.randomUUID().toString();
		login("google", Map.of("sub", noName));
		login("google", Map.of("sub", longName, "name", "냥".repeat(80)));

		assertThat(userRepository.findByProviderAndProviderId(AuthProvider.GOOGLE, noName).orElseThrow().getNickname())
			.isEqualTo("GOOGLE 회원");
		assertThat(userRepository.findByProviderAndProviderId(AuthProvider.GOOGLE, longName).orElseThrow().getNickname())
			.hasSize(50);
	}

	@Test
	void concurrentFirstLoginCreatesOneMember() throws Exception {
		String sub = UUID.randomUUID().toString();
		Callable<Long> task = () -> userService.findOrCreateOAuth(AuthProvider.GOOGLE, sub, null, "냥").getId();
		try (var executor = Executors.newFixedThreadPool(8)) {
			var ids = new java.util.HashSet<Long>();
			for (var future : executor.invokeAll(List.of(task, task, task, task, task, task, task, task))) {
				ids.add(future.get());
			}
			assertThat(ids).hasSize(1);
		}
	}

	@Test
	void authorizationRequestUsesDocumentedRedirectUri() throws Exception {
		mvc.perform(get("/oauth2/authorization/kakao"))
			.andExpect(status().is3xxRedirection())
			.andExpect(header().string("Location", startsWith("https://kauth.kakao.com/oauth/authorize")))
			.andExpect(header().string("Location", containsString("redirect_uri=http://localhost/login/oauth2/code/kakao")));
	}

	@Test
	void failedLoginReturnsToFrontLoginPage() throws Exception {
		mvc.perform(get("/login/oauth2/code/google").param("code", "code").param("state", "forged"))
			.andExpect(redirectedUrl(FRONT_URL + "/login?error=oauth"));
	}
}
