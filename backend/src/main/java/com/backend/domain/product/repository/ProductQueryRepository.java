package com.backend.domain.product.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.backend.domain.product.dto.ProductResponse;

public interface ProductQueryRepository {

	Page<ProductResponse> search(String keyword, Pageable pageable);

	Optional<ProductResponse> findDetail(Long productId);
}
