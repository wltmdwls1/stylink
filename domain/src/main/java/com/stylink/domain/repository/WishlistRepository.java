package com.stylink.domain.repository;

import com.stylink.domain.entity.Wishlist;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 찜 (1차/2차 공통 — 2차 출장 옷 선택의 출발점)
 */
public interface WishlistRepository extends JpaRepository<Wishlist, Long> {

    List<Wishlist> findByMemberId(Long memberId);
    boolean existsByMemberIdAndProductId(Long memberId, Long productId);
    void deleteByMemberIdAndProductId(Long memberId, Long productId);
}
