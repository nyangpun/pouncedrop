package com.backend.e2e;

import java.io.IOException;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** 브라우저 한 개처럼 쿠키를 들고 실제 HTTP로 요청한다. */
class ApiClient implements AutoCloseable {

	record Response(int status, JsonNode body) {

		String code() {
			return body.path("code").asText();
		}

		JsonNode data() {
			return body.path("data");
		}
	}

	private final ObjectMapper objectMapper = new ObjectMapper();
	private final HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
	private final String baseUrl;

	ApiClient(int port) {
		this.baseUrl = "http://localhost:" + port;
	}

	Response get(String path) throws IOException, InterruptedException {
		return send(HttpRequest.newBuilder(URI.create(baseUrl + path)).GET());
	}

	Response post(String path, Object json, String... headers) throws IOException, InterruptedException {
		HttpRequest.Builder request = withCsrf(path).header("Content-Type", "application/json")
			.POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(json)));
		return send(headers.length == 0 ? request : request.headers(headers));
	}

	Response postForm(String path, Map<String, String> form) throws IOException, InterruptedException {
		String body = form.entrySet().stream()
			.map(entry -> entry.getKey() + "=" + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8))
			.collect(Collectors.joining("&"));
		return send(withCsrf(path).header("Content-Type", "application/x-www-form-urlencoded")
			.POST(HttpRequest.BodyPublishers.ofString(body)));
	}

	private HttpRequest.Builder withCsrf(String path) throws IOException, InterruptedException {
		JsonNode csrf = get("/api/v1/auth/csrf").data();
		return HttpRequest.newBuilder(URI.create(baseUrl + path))
			.header(csrf.get("headerName").asText(), csrf.get("token").asText());
	}

	private Response send(HttpRequest.Builder request) throws IOException, InterruptedException {
		HttpResponse<String> response = http.send(request.timeout(Duration.ofSeconds(30)).build(),
			HttpResponse.BodyHandlers.ofString());
		return new Response(response.statusCode(), objectMapper.readTree(response.body()));
	}

	@Override
	public void close() {
		http.close();
	}
}
