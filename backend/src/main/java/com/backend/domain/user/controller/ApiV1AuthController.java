package com.backend.domain.user.controller;

import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.backend.global.response.ApiResponse;

/** 로그인(POST /login)과 로그아웃(POST /logout)은 Security 필터가 처리한다. */
@Tag(name = "인증", description = "로그아웃은 POST /api/v1/auth/logout이다")
@RestController
@RequestMapping("/api/v1/auth")
public class ApiV1AuthController {

	public record CsrfResponse(String headerName, String token) {
	}

	@GetMapping("/csrf")
	public ApiResponse<CsrfResponse> csrf(@Parameter(hidden = true) CsrfToken token) {
		return ApiResponse.ok(new CsrfResponse(token.getHeaderName(), token.getToken()));
	}
}
