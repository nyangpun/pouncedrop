package com.backend.domain.order.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.backend.domain.order.entity.Order;

public interface OrderRepository extends JpaRepository<Order, Long> {

	long countByProductId(Long productId);
}
