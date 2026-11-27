package com.stylink.domain.repository;

import com.stylink.domain.entity.InventoryLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 재고 변경 이력 (append-only)
 */
public interface InventoryLogRepository extends JpaRepository<InventoryLog, Long> {

    List<InventoryLog> findByInventoryIdOrderByIdDesc(Long inventoryId);
    List<InventoryLog> findByOrderId(Long orderId);
    List<InventoryLog> findByReservationId(Long reservationId);
}
