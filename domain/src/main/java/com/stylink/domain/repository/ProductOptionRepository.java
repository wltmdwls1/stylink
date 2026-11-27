package com.stylink.domain.repository;

import com.stylink.domain.entity.ProductOption;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 상품 옵션 = SKU (상품 + 컬러 + 사이즈)
 */
public interface ProductOptionRepository extends JpaRepository<ProductOption, Long> {

    List<ProductOption> findByProductId(Long productId);
}
