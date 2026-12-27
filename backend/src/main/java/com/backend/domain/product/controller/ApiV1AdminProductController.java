package com.backend.domain.product.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.backend.domain.product.dto.ProductCreateRequest;
import com.backend.domain.product.dto.ProductResponse;
import com.backend.domain.product.dto.ProductUpdateRequest;
import com.backend.domain.product.dto.StockUpdateRequest;
import com.backend.domain.product.service.ProductService;
import com.backend.global.response.ApiResponse;

import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/** /api/v1/admin/** 권한은 SecurityConfig에서 확인한다. */
@Tag(name = "관리자 - 상품")
@RestController
@RequestMapping("/api/v1/admin/products")
@RequiredArgsConstructor
public class ApiV1AdminProductController {

	private final ProductService productService;

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ApiResponse<ProductResponse> create(@Valid @RequestBody ProductCreateRequest request) {
		return ApiResponse.ok(productService.create(request));
	}

	@PutMapping("/{id}")
	public ApiResponse<ProductResponse> update(@PathVariable Long id, @Valid @RequestBody ProductUpdateRequest request) {
		return ApiResponse.ok(productService.update(id, request));
	}

	@PutMapping("/{id}/stock")
	public ApiResponse<ProductResponse> changeStock(@PathVariable Long id, @Valid @RequestBody StockUpdateRequest request) {
		return ApiResponse.ok(productService.changeStock(id, request.totalQuantity()));
	}

	@DeleteMapping("/{id}")
	public ApiResponse<Void> delete(@PathVariable Long id) {
		productService.delete(id);
		return ApiResponse.ok();
	}
}
