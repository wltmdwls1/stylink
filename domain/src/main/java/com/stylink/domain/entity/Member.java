package com.stylink.domain.entity;

import com.stylink.domain.entity.base.BaseEntity;
import com.stylink.domain.enums.AuthStatus;
import com.stylink.domain.enums.MemberGrade;
import com.stylink.domain.enums.MemberStatus;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "member")
public class Member extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "email", nullable = false, unique = true, length = 100)
    private String email;

    // BCrypt 암호화 (단방향)
    @Column(name = "password", nullable = false, length = 255)
    private String password;

    // AES256(CBC/GCM) 암호화 — 복호화 가능, 화면 표시용
    @Column(name = "phone", nullable = false, length = 255)
    private String phone;

    // SHA-256 해시 — 단방향, 중복체크/검색/인증용
    @Column(name = "phone_hash", nullable = false, unique = true, length = 64)
    private String phoneHash;

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private MemberStatus status;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "auth_status", nullable = false, length = 20)
    private AuthStatus authStatus;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "grade", nullable = false, length = 20)
    private MemberGrade grade;

    // 누적 구매 금액 (VIP 등급 판단 기준)
    @Column(name = "total_purchase_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal totalPurchaseAmount;

    // VIP 출장비 1회 무료 사용 여부 (V8) — 24시간 전 고객 취소 / 회사 사정 취소 시에만 false로 복구
    @Column(name = "free_travel_used", nullable = false)
    private boolean freeTravelUsed = false;
}
