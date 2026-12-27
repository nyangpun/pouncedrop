package com.backend.domain.payment.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.backend.domain.payment.entity.Payment;
import com.backend.domain.payment.entity.PaymentStatus;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

	Optional<Payment> findByIdempotencyKey(String idempotencyKey);

	boolean existsByOrderIdAndStatusIn(Long orderId, Collection<PaymentStatus> statuses);

	Optional<Payment> findByOrderIdAndStatusIn(Long orderId, Collection<PaymentStatus> statuses);

	List<Payment> findByOrderIdOrderById(Long orderId);

	@Query("select p.order.id from Payment p where p.id = :id")
	Optional<Long> findOrderId(@Param("id") Long id);

	@Query("""
		select p from Payment p
		where p.status in :statuses and p.updatedAt <= :before
		order by p.updatedAt
		""")
	List<Payment> findStale(@Param("statuses") Collection<PaymentStatus> statuses, @Param("before") Instant before,
		Limit limit);
}
