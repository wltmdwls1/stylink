package com.stylink.domain.config;

import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * JPA 설정 — Entity/Repository 스캔 + Auditing
 *
 * [스캔] 앱의 scanBasePackages("com.stylink")는 빈(@Component/@Configuration) 스캔에만 적용되고,
 * Entity/Repository 스캔은 기본값이 메인 클래스 패키지(com.stylink.fo 등)라 domain 패키지를 못 봄
 * → domain 위치를 여기서 직접 지정 (fo-api/bo-api/batch 모두 이 클래스를 빈 스캔으로 읽음)
 *
 * [Auditing] 작성일자/수정일자 + 작성자/수정자 자동 기록
 * 작성자/수정자는 "지금 누가 요청했나"를 알아야 하는데, 그 정보(Spring Security)는 앱 모듈에만 있음
 * → domain은 Security에 의존하지 않고, 각 앱 모듈이 "auditorProvider" 빈(AuditorAware)을 제공
 *   - fo-api: MEMBER:id
 *   - bo-api: ADMIN:id / STYLIST:id
 *   - batch:  SYSTEM
 *   - 로그인 정보가 없으면(회원가입 등) SYSTEM
 */
@Configuration
@EnableJpaAuditing(auditorAwareRef = "auditorProvider")
@EntityScan("com.stylink.domain.entity")
@EnableJpaRepositories("com.stylink.domain.repository")
public class JpaConfig {
}
