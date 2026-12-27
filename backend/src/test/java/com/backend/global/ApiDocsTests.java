package com.backend.global;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import com.backend.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

class ApiDocsTests extends IntegrationTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Test
	void docsDescribeApisWithoutInternalParameters() throws Exception {
		JsonNode docs = objectMapper.readTree(mvc.perform(get("/v3/api-docs"))
			.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());

		JsonNode paths = docs.get("paths");
		assertThat(paths.has("/api/v1/orders")).isTrue();
		assertThat(paths.has("/api/v1/auth/login")).isTrue();
		assertThat(paths.at("/~1api~1v1~1orders/post/parameters").findValuesAsText("name"))
			.containsExactlyInAnyOrder("Idempotency-Key", "X-Queue-Token");
		assertThat(paths.at("/~1api~1v1~1auth~1csrf/get").has("parameters")).isFalse();
	}

	@Test
	void swaggerUiIsServed() throws Exception {
		mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
	}
}
