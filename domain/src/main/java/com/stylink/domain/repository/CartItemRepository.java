package com.stylink.domain.repository;

import com.stylink.domain.entity.CartItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 장바구니 상품 (1차) — 같은 SKU는 수량만 증가
 */
public interface CartItemRepository extends JpaRepository<CartItem, Long> {

    List<CartItem> findByCartId(Long cartId);
    Optional<CartItem> findByCartIdAndOptionId(Long cartId, Long optionId);
}
