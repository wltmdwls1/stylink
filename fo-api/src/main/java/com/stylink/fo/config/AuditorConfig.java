package com.stylink.fo.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

/**
 * 작성자/수정자 자동 기록 (fo-api = 고객)
 * JwtAuthenticationFilter가 SecurityContext에 넣은 memberId → "MEMBER:{id}"
 * 로그인 전 동작(회원가입 등)은 "SYSTEM"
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
            return Optional.of("MEMBER:" + auth.getName());
        };
    }
}
