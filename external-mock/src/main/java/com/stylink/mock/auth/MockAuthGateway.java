package com.stylink.mock.auth;

import com.stylink.domain.entity.OutboundApiLog;
import com.stylink.domain.enums.ExternalApiType;
import com.stylink.domain.external.auth.AuthGateway;
import com.stylink.domain.external.auth.AuthVerifyResult;
import com.stylink.mock.support.OutboundApiLogWriter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static com.stylink.mock.support.MaskingUtils.maskPhone;

/**
 * 휴대폰 인증 Mock (1차/2차 공통) — 실제 문자 대신 콘솔에 인증번호 출력
 *
 * 흉내 내는 인증 업체 동작
 * - 6자리 난수 (SecureRandom) / 3분 유효 / 같은 번호 재요청 시 이전 번호 무효
 * - 틀리면 시도 횟수 +1, 5회째 틀리면 번호 폐기 (TOO_MANY_ATTEMPTS) → 재발송 필요
 * - 성공하면 번호 소진 (같은 번호로 두 번 인증 불가)
 *
 * 보관: 메모리(ConcurrentHashMap) — 서버 재시작 시 사라짐, 서버 여러 대면 공유 안 됨 (Mock이라 허용)
 *   실제 업체로 바꾸면 업체가 보관 / 우리가 직접 하면 Redis(TTL) 후보
 * 기록: outbound_api_log에 요청·결과 기록 — 전화번호 마스킹, 인증번호는 남기지 않음
 */
@Slf4j
@Component
public class MockAuthGateway implements AuthGateway {

    static final int CODE_LENGTH = 6;
    static final Duration CODE_TTL = Duration.ofMinutes(3);
    static final int MAX_ATTEMPTS = 5;

    private static final int STATUS_OK = 200;

    private final OutboundApiLogWriter apiLogWriter;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, IssuedCode> codes = new ConcurrentHashMap<>();

    @Autowired
    public MockAuthGateway(OutboundApiLogWriter apiLogWriter) {
        this(apiLogWriter, Clock.systemDefaultZone());
    }

    /** 테스트용 — 시간을 고정/이동시켜 만료 검증 */
    MockAuthGateway(OutboundApiLogWriter apiLogWriter, Clock clock) {
        this.apiLogWriter = apiLogWriter;
        this.clock = clock;
    }

    @Override
    public void sendCode(String phone) {
        requirePhone(phone);
        String code = generateCode();
        codes.put(phone, new IssuedCode(code, clock.instant().plus(CODE_TTL), 0));

        log.info("[MOCK SMS] to={} 인증번호={} (유효 {}분)", maskPhone(phone), code, CODE_TTL.toMinutes());
        writeLog("sendCode", phone, "SENT");
    }

    @Override
    public AuthVerifyResult verify(String phone, String code) {
        requirePhone(phone);
        Instant now = clock.instant();
        AuthVerifyResult[] result = new AuthVerifyResult[1];

        // compute: 같은 번호로 동시에 확인 요청이 와도 시도 횟수/소진이 꼬이지 않도록 원자적으로 처리
        codes.compute(phone, (key, issued) -> {
            if (issued == null) {
                result[0] = AuthVerifyResult.NOT_REQUESTED;
                return null;
            }
            if (!now.isBefore(issued.expiresAt())) {
                result[0] = AuthVerifyResult.EXPIRED;
                return null;
            }
            if (issued.code().equals(code)) {
                result[0] = AuthVerifyResult.VERIFIED;
                return null;
            }
            int attempts = issued.attempts() + 1;
            if (attempts >= MAX_ATTEMPTS) {
                result[0] = AuthVerifyResult.TOO_MANY_ATTEMPTS;
                return null;
            }
            result[0] = AuthVerifyResult.MISMATCH;
            return issued.withAttempts(attempts);
        });

        log.info("[MOCK AUTH] verify to={} result={}", maskPhone(phone), result[0]);
        writeLog("verify", phone, result[0].name());
        return result[0];
    }

    private String generateCode() {
        int bound = (int) Math.pow(10, CODE_LENGTH);
        return String.format("%0" + CODE_LENGTH + "d", random.nextInt(bound));
    }

    private void writeLog(String operation, String phone, String result) {
        String request = "{\"operation\":\"" + operation + "\",\"phone\":\"" + maskPhone(phone) + "\"}";
        String response = "{\"result\":\"" + result + "\"}";
        apiLogWriter.write(OutboundApiLog.of(ExternalApiType.AUTH, request, response, STATUS_OK));
    }

    private static void requirePhone(String phone) {
        if (phone == null || phone.isBlank()) {
            throw new IllegalArgumentException("phone은 필수입니다.");
        }
    }

    private record IssuedCode(String code, Instant expiresAt, int attempts) {
        IssuedCode withAttempts(int attempts) {
            return new IssuedCode(code, expiresAt, attempts);
        }
    }
}
