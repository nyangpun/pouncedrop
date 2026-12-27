package com.backend.global.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import com.backend.global.exception.ErrorCode;
import com.backend.global.response.ApiResponse;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/** 컨트롤러에 닿기 전에 끝나는 응답도 공통 응답 형식으로 쓴다. */
@Component
@RequiredArgsConstructor
public class SecurityResponseWriter {

	private final ObjectMapper objectMapper;

	public void ok(HttpServletResponse response) throws IOException {
		write(response, HttpServletResponse.SC_OK, ApiResponse.ok());
	}

	public void error(HttpServletResponse response, ErrorCode code) throws IOException {
		write(response, code.getStatus().value(), ApiResponse.error(code.name(), code.getMessage()));
	}

	private void write(HttpServletResponse response, int status, ApiResponse<Void> body) throws IOException {
		response.setStatus(status);
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.setCharacterEncoding(StandardCharsets.UTF_8.name());
		objectMapper.writeValue(response.getWriter(), body);
	}
}
