package com.stylink.mock.support;

import com.stylink.domain.entity.OutboundApiLog;
import com.stylink.domain.repository.OutboundApiLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Mock 공통 — outbound_api_log 기록 (모든 Mock 구현체가 이걸로 기록)
 *
 * REQUIRES_NEW: 호출한 Service 트랜잭션이 롤백돼도 "외부에 요청을 보냈다"는 사실은 남겨야 함
 *   (예: PG 승인은 났는데 주문 저장이 실패 → 로그가 있어야 대사/환불 추적 가능)
 * 로그 저장 실패가 본 업무를 깨뜨리지 않도록 예외는 삼키고 에러 로그만 남김
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OutboundApiLogWriter {

    private final OutboundApiLogRepository outboundApiLogRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void write(OutboundApiLog apiLog) {
        try {
            outboundApiLogRepository.save(apiLog);
        } catch (RuntimeException e) {
            log.error("outbound_api_log 저장 실패 - apiType={}", apiLog.getApiType(), e);
        }
    }
}
