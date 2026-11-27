package com.stylink.bo.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

/**
 * 작성자/수정자 자동 기록 (bo-api = 관리자 / 스타일리스트)
 * ROLE_STYLIST면 "STYLIST:{id}", 그 외(SUPER_ADMIN / MANAGER)는 "ADMIN:{id}"
 * 로그인 정보가 없으면 "SYSTEM"
 *
 * TODO: Stylist 로그인 구현 시 JWT에 계정 유형(ADMIN/STYLIST) claim을 넣기로 함(A-2) → 그 claim 기준으로 교체
 */
@Configuration
public class AuditorConfig {

    private static final String SYSTEM = "SYSTEM";

    @Bean
    public AuditorAware<String> auditorProvider() {
        return () -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
                return Optional.of(SYSTEM);
            }
            boolean isStylist = auth.getAuthorities().stream()
                    .anyMatch(a -> "ROLE_STYLIST".equals(a.getAuthority()));
            return Optional.of((isStylist ? "STYLIST:" : "ADMIN:") + auth.getName());
        };
    }
}
