package com.backend.domain.order.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.backend.domain.order.dto.OrderCreateRequest;
import com.backend.domain.order.dto.OrderDetailResponse;
import com.backend.domain.order.dto.OrderResponse;
import com.backend.domain.order.entity.OrderStatus;
import com.backend.domain.order.service.OrderService;
import com.backend.domain.order.service.QueuedOrderService;
import com.backend.global.response.ApiResponse;
import com.backend.global.response.PageResponse;
import com.backend.global.security.LoginUser;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@Tag(name = "주문")
@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
public class ApiV1OrderController {

	private final OrderService orderService;
	private final QueuedOrderService queuedOrderService;

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ApiResponse<OrderResponse> place(
		@AuthenticationPrincipal LoginUser loginUser,
		@RequestHeader("Idempotency-Key") @Pattern(regexp = "[A-Za-z0-9_-]{8,64}") String idempotencyKey,
		@RequestHeader(name = "X-Queue-Token", required = false) String queueToken,
		@Valid @RequestBody OrderCreateRequest request) {
		return ApiResponse.ok(queuedOrderService.place(loginUser.getId(), idempotencyKey, queueToken, request));
	}

	@GetMapping
	public ApiResponse<PageResponse<OrderResponse>> getMine(
		@AuthenticationPrincipal LoginUser loginUser,
		@RequestParam(required = false) OrderStatus status,
		@RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
		@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
		return ApiResponse.ok(orderService.getMine(loginUser.getId(), status, page, size));
	}

	@GetMapping("/{id}")
	public ApiResponse<OrderDetailResponse> getMine(@AuthenticationPrincipal LoginUser loginUser, @PathVariable Long id) {
		return ApiResponse.ok(orderService.getMine(loginUser.getId(), id));
	}

	@PostMapping("/{id}/cancel")
	public ApiResponse<Void> cancel(@AuthenticationPrincipal LoginUser loginUser, @PathVariable Long id) {
		orderService.cancel(loginUser.getId(), id);
		return ApiResponse.ok();
	}
}
