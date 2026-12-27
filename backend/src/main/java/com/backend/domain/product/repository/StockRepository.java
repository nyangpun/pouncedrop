package com.backend.domain.product.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.backend.domain.product.entity.Stock;

public interface StockRepository extends JpaRepository<Stock, Long> {

	Optional<Stock> findByProductId(Long productId);

	/**
	 * 재고 복구는 조건이 없어 한 문장으로 끝낸다. 재시도가 필요 없고,
	 * version도 올려서 동시에 진행 중인 낙관적 락 차감이 이 변경을 알아채게 한다.
	 */
	@Modifying(flushAutomatically = true)
	@Query("""
		update Stock s set s.quantity = s.quantity + :amount, s.version = s.version + 1
		where s.product.id = :productId
		""")
	int restore(@Param("productId") Long productId, @Param("amount") int amount);
}
