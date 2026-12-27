package com.backend.domain.payment.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.backend.domain.payment.entity.Refund;
import com.backend.domain.payment.entity.RefundStatus;

public interface RefundRepository extends JpaRepository<Refund, Long> {

	Optional<Refund> findByPaymentId(Long paymentId);

	boolean existsByPaymentOrderIdAndStatus(Long orderId, RefundStatus status);

	@Query("""
		select r.payment.order.id from Refund r
		where r.status = :status and r.updatedAt <= :before
		order by r.updatedAt
		""")
	List<Long> findStaleOrderIds(@Param("status") RefundStatus status, @Param("before") Instant before, Limit limit);
}
