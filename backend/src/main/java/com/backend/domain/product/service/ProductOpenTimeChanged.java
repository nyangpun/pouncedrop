package com.backend.domain.product.service;

import java.time.Instant;

public record ProductOpenTimeChanged(Long productId, Instant openAt) {
}
