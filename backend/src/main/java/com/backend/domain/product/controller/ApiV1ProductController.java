package com.backend.domain.product.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.backend.domain.product.dto.ProductResponse;
import com.backend.domain.product.service.ProductService;
import com.backend.global.response.ApiResponse;
import com.backend.global.response.PageResponse;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@Tag(name = "상품")
@RestController
@RequestMapping("/api/v1/products")
@RequiredArgsConstructor
public class ApiV1ProductController {

	private final ProductService productService;

	@GetMapping
	public ApiResponse<PageResponse<ProductResponse>> search(
		@RequestParam(required = false) @Size(max = 100) @Pattern(regexp = "[^\\x00]*") String keyword,
		@RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
		@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
		return ApiResponse.ok(productService.search(keyword, page, size));
	}

	@GetMapping("/{id}")
	public ApiResponse<ProductResponse> get(@PathVariable Long id) {
		return ApiResponse.ok(productService.get(id));
	}
}
