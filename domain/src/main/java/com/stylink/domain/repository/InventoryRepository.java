package com.stylink.domain.repository;

import com.stylink.domain.entity.Inventory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * 재고 — SKU당 1행 + 상태별 수량 칸
 * 조건부 UPDATE(동시성)는 InventoryService 구현 시 사용자가 @Query로 추가
 */
public interface InventoryRepository extends JpaRepository<Inventory, Long> {

    Optional<Inventory> findByOptionId(Long optionId);
}
