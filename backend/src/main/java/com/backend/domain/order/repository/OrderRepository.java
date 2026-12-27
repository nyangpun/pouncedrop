package com.backend.domain.order.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.backend.domain.order.entity.Order;
import com.backend.domain.order.entity.OrderStatus;

import jakarta.persistence.LockModeType;

public interface OrderRepository extends JpaRepository<Order, Long>, OrderQueryRepository {

	long countByProductId(Long productId);

	@Query("""
		select o.id from Order o
		where o.status = :status and o.paymentDeadline <= :now
		order by o.paymentDeadline
		""")
	List<Long> findOverdueIds(@Param("status") OrderStatus status, @Param("now") Instant now, Limit limit);

	/** 상태를 바꾸기 전에 주문 행을 잠근다. 결제, 만료, 취소가 겹쳐도 하나씩 처리된다. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select o from Order o where o.id = :id")
	Optional<Order> findForUpdate(@Param("id") Long id);
}
