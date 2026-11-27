package com.stylink.domain.repository;

import com.stylink.domain.entity.OrderHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 주문 상태 이력 (append-only)
 */
public interface OrderHistoryRepository extends JpaRepository<OrderHistory, Long> {

    List<OrderHistory> findByOrderIdOrderByIdAsc(Long orderId);
}
