package com.backend.domain.queue.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.backend.domain.queue.dto.QueueStatusResponse;
import com.backend.domain.queue.service.QueueService;
import com.backend.global.response.ApiResponse;
import com.backend.global.security.LoginUser;

import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@Tag(name = "대기열")
@RestController
@RequestMapping("/api/v1/products/{productId}/queue")
@RequiredArgsConstructor
public class ApiV1QueueController {

	private final QueueService queueService;

	@PostMapping
	public ApiResponse<QueueStatusResponse> enter(
		@AuthenticationPrincipal LoginUser loginUser, @PathVariable Long productId) {
		return ApiResponse.ok(queueService.enter(productId, loginUser.getId()));
	}

	@GetMapping
	public ApiResponse<QueueStatusResponse> getStatus(
		@AuthenticationPrincipal LoginUser loginUser, @PathVariable Long productId) {
		return ApiResponse.ok(queueService.getStatus(productId, loginUser.getId()));
	}

	@DeleteMapping
	public ApiResponse<Void> leave(@AuthenticationPrincipal LoginUser loginUser, @PathVariable Long productId) {
		queueService.leave(productId, loginUser.getId());
		return ApiResponse.ok();
	}
}
