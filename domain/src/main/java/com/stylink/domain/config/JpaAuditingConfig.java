package com.stylink.domain.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * JPA Auditing — 작성일자/수정일자 + 작성자/수정자 자동 기록
 *
 * 작성자/수정자는 "지금 누가 요청했나"를 알아야 하는데, 그 정보(Spring Security)는 앱 모듈에만 있음
 * → domain은 Security에 의존하지 않고, 각 앱 모듈이 "auditorProvider" 빈(AuditorAware)을 제공
 *   - fo-api: MEMBER:id
 *   - bo-api: ADMIN:id / STYLIST:id
 *   - batch:  SYSTEM
 *   - 로그인 정보가 없으면(회원가입 등) SYSTEM
 */
@Configuration
@EnableJpaAuditing(auditorAwareRef = "auditorProvider")
public class JpaAuditingConfig {
}
