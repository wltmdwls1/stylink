package com.stylink.batch.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;

import java.util.Optional;

/**
 * 작성자/수정자 자동 기록 (batch)
 * 배치가 바꾸는 데이터(결제대기 만료, 구매확정 등)는 모두 "SYSTEM"
 */
@Configuration
public class AuditorConfig {

    @Bean
    public AuditorAware<String> auditorProvider() {
        return () -> Optional.of("SYSTEM");
    }
}
