package com.stylink.domain.repository;

import com.stylink.domain.entity.InboundApiLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 외부 API 수신 로그 (PG/배송 → 우리, 웹훅)
 */
public interface InboundApiLogRepository extends JpaRepository<InboundApiLog, Long> {

    List<InboundApiLog> findByOrderId(Long orderId);
}
