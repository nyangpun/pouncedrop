package com.backend.domain.order.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.backend.domain.order.entity.Order;
import com.backend.domain.order.entity.OrderStatus;
import com.backend.domain.payment.entity.PaymentStatus;

import jakarta.persistence.LockModeType;

public interface OrderRepository extends JpaRepository<Order, Long>, OrderQueryRepository {

	long countByProductId(Long productId);

	@Query("""
		select coalesce(sum(o.quantity), 0) from Order o
		where o.user.id = :userId and o.product.id = :productId and o.status not in :released
		""")
	long sumPurchased(@Param("userId") Long userId, @Param("productId") Long productId,
		@Param("released") Collection<OrderStatus> released);

	/** 결과가 정해지지 않은 결제가 있는 주문은 뺀다. */
	@Query("""
		select o.id from Order o
		where o.status = :status and o.paymentDeadline <= :now
			and not exists (select 1 from Payment p where p.order = o and p.status in :unsettled)
		order by o.paymentDeadline
		""")
	List<Long> findOverdueIds(@Param("status") OrderStatus status, @Param("now") Instant now,
		@Param("unsettled") Collection<PaymentStatus> unsettled, Limit limit);

	/** 상태를 바꾸기 전에 주문 행을 잠근다. 결제, 만료, 취소가 겹쳐도 하나씩 처리된다. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select o from Order o where o.id = :id")
	Optional<Order> findForUpdate(@Param("id") Long id);
}
