package com.stylink.domain.repository;

import com.stylink.domain.entity.ProductHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 상품 변경 이력 (append-only, 변경 전 값)
 */
public interface ProductHistoryRepository extends JpaRepository<ProductHistory, Long> {

    List<ProductHistory> findByProductIdOrderByIdDesc(Long productId);
}
