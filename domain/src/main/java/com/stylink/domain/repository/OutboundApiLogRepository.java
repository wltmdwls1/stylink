package com.stylink.domain.repository;

import com.stylink.domain.entity.OutboundApiLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 외부 API 호출 로그 (우리 → PG/배송/알림/인증)
 */
public interface OutboundApiLogRepository extends JpaRepository<OutboundApiLog, Long> {

    List<OutboundApiLog> findByOrderId(Long orderId);
}
