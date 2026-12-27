package com.backend.domain.product.dto;

import java.time.Instant;

public record ProductResponse(
	Long id,
	String name,
	String description,
	long price,
	int maxPerOrder,
	Instant openAt,
	int totalQuantity,
	int remainingQuantity
) {
}
