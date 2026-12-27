package com.backend.domain.product.dto;

import java.time.Instant;

import com.backend.global.validation.SaleTime;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ProductCreateRequest(
	@NotBlank @Size(max = 100) String name,
	@NotNull @Size(max = 2000) String description,
	@NotNull @Min(1) @Max(100_000_000) Long price,
	@NotNull @Min(1) @Max(100) Integer maxPerOrder,
	@NotNull @Min(1) @Max(1_000_000) Integer maxPerUser,
	@NotNull @SaleTime Instant openAt,
	@NotNull @Min(0) @Max(1_000_000) Integer totalQuantity
) {
}
