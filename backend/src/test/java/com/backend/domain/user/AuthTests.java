package com.backend.domain.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.backend.domain.user.entity.AuthProvider;
import com.backend.domain.user.entity.User;
import com.backend.domain.user.repository.UserRepository;
import com.backend.support.Fixtures;
import com.backend.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;

class AuthTests extends IntegrationTest {

	private static final String PASSWORD = "test-password";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private UserRepository userRepository;

	private ResultActions signup(String email, String password) throws Exception {
		return mvc.perform(post("/api/v1/users").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content(objectMapper.writeValueAsString(
				Map.of("email", email, "password", password, "nickname", "냥이"))));
	}

	private ResultActions login(String email, String password) throws Exception {
		return mvc.perform(post("/api/v1/auth/login").with(csrf()).param("email", email).param("password", password));
	}

	@Test
	void signupThenLoginKeepsSession() throws Exception {
		String email = Fixtures.uniqueEmail();
		signup(email, PASSWORD).andExpect(status().isCreated()).andExpect(jsonPath("$.data.role").value("USER"));

		User saved = userRepository.findByProviderAndProviderId(AuthProvider.LOCAL, email).orElseThrow();
		assertThat(saved.getPassword()).isNotEqualTo(PASSWORD);

		MockHttpSession session = (MockHttpSession)login(email.toUpperCase(), PASSWORD)
			.andExpect(status().isOk())
			.andReturn().getRequest().getSession(false);

		mvc.perform(get("/api/v1/users/me").session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.email").value(email))
			.andExpect(jsonPath("$.data.password").doesNotExist());

		mvc.perform(post("/api/v1/auth/logout").session(session).with(csrf())).andExpect(status().isOk());
		assertThat(session.isInvalid()).isTrue();
	}

	@Test
	void duplicatedEmailIsRejected() throws Exception {
		String email = Fixtures.uniqueEmail();
		signup(email, PASSWORD).andExpect(status().isCreated());
		signup(email.toUpperCase(), PASSWORD)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("EMAIL_DUPLICATED"));
	}

	@Test
	void invalidSignupIsRejected() throws Exception {
		signup("not-an-email", PASSWORD).andExpect(status().isBadRequest());
		signup(Fixtures.uniqueEmail(), "short").andExpect(status().isBadRequest());
		// 글자 수는 통과하지만 BCrypt 한도 72바이트를 넘는다
		signup(Fixtures.uniqueEmail(), "가".repeat(30)).andExpect(status().isBadRequest());
	}

	@Test
	void loginFailureDoesNotRevealWhetherEmailExists() throws Exception {
		String email = Fixtures.uniqueEmail();
		signup(email, PASSWORD);

		login(email, "wrong-password").andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("LOGIN_FAILED"));
		login(Fixtures.uniqueEmail(), PASSWORD).andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("LOGIN_FAILED"));
	}

	@Test
	void anonymousAndMissingCsrfAreRejected() throws Exception {
		mvc.perform(get("/api/v1/users/me")).andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"));
		mvc.perform(post("/api/v1/auth/login")).andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
	}

	@Test
	void issuedCsrfTokenIsAccepted() throws Exception {
		var result = mvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isOk()).andReturn();
		var data = objectMapper.readTree(result.getResponse().getContentAsString()).get("data");
		MockHttpSession session = (MockHttpSession)result.getRequest().getSession(false);

		mvc.perform(post("/api/v1/auth/login").session(session)
				.header(data.get("headerName").asText(), data.get("token").asText())
				.param("email", "none@example.com").param("password", PASSWORD))
			.andExpect(status().isUnauthorized());
	}
}
