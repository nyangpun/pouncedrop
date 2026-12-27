package com.backend.domain.product.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.backend.domain.product.entity.Product;

public interface ProductRepository extends JpaRepository<Product, Long>, ProductQueryRepository {
}
