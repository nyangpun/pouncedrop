package com.backend.domain.product.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.backend.domain.product.entity.Stock;

public interface StockRepository extends JpaRepository<Stock, Long> {

	/** 재고를 쓰는 곳은 모두 상품도 함께 읽는다. */
	@Query("select s from Stock s join fetch s.product where s.product.id = :productId")
	Optional<Stock> findByProductId(@Param("productId") Long productId);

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
