package com.backend.domain.order.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.backend.domain.order.dto.AdminOrderResponse;
import com.backend.domain.order.dto.SalesResponse;
import com.backend.domain.order.entity.OrderStatus;
import com.backend.domain.order.service.AdminOrderService;
import com.backend.domain.order.service.OrderService;
import com.backend.global.response.ApiResponse;
import com.backend.global.response.PageResponse;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;

@Tag(name = "관리자 - 주문")
@RestController
@RequestMapping("/api/v1/admin/orders")
@RequiredArgsConstructor
public class ApiV1AdminOrderController {

	private final OrderService orderService;
	private final AdminOrderService adminOrderService;

	@GetMapping
	public ApiResponse<PageResponse<AdminOrderResponse>> search(
		@RequestParam(required = false) Long productId,
		@RequestParam(required = false) OrderStatus status,
		@RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
		@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
		return ApiResponse.ok(adminOrderService.search(productId, status, page, size));
	}

	/** 상품 하나의 판매 현황 */
	@GetMapping("/sales")
	public ApiResponse<SalesResponse> getSales(@RequestParam Long productId) {
		return ApiResponse.ok(adminOrderService.getSales(productId));
	}

	@PostMapping("/{id}/ship")
	public ApiResponse<Void> ship(@PathVariable Long id) {
		orderService.ship(id);
		return ApiResponse.ok();
	}

	@PostMapping("/{id}/complete")
	public ApiResponse<Void> complete(@PathVariable Long id) {
		orderService.complete(id);
		return ApiResponse.ok();
	}
}
