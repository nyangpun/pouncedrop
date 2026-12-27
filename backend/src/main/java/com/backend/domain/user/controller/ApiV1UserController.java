package com.backend.domain.user.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.backend.domain.user.dto.SignupRequest;
import com.backend.domain.user.dto.UserResponse;
import com.backend.domain.user.service.UserService;
import com.backend.global.response.ApiResponse;
import com.backend.global.security.LoginUser;

import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@Tag(name = "회원")
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class ApiV1UserController {

	private final UserService userService;

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ApiResponse<UserResponse> signup(@Valid @RequestBody SignupRequest request) {
		return ApiResponse.ok(userService.signup(request));
	}

	@GetMapping("/me")
	public ApiResponse<UserResponse> me(@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.ok(userService.get(loginUser.getId()));
	}
}
