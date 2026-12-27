package com.backend.domain.order.controller;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.backend.domain.order.service.OrderService;
import com.backend.global.response.ApiResponse;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/admin/orders")
@RequiredArgsConstructor
public class ApiV1AdminOrderController {

	private final OrderService orderService;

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
