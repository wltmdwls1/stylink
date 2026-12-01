package com.stylink.mock.auth;

import com.stylink.domain.entity.OutboundApiLog;
import com.stylink.domain.enums.ExternalApiType;
import com.stylink.domain.external.auth.AuthVerifyResult;
import com.stylink.mock.support.OutboundApiLogWriter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class MockAuthGatewayTest {

    private static final String PHONE = "01012345678";

    private OutboundApiLogWriter writer;
    private MutableClock clock;
    private MockAuthGateway gateway;

    @BeforeEach
    void setUp() {
        writer = mock(OutboundApiLogWriter.class);
        clock = new MutableClock(Instant.parse("2026-12-01T00:00:00Z"));
        gateway = new MockAuthGateway(writer, clock);
    }

    @Test
    void 발송한_번호로_확인하면_성공하고_번호는_소진된다() {
        gateway.sendCode(PHONE);
        String code = issuedCode(PHONE);

        assertThat(code).hasSize(6).containsOnlyDigits();
        assertThat(gateway.verify(PHONE, code)).isEqualTo(AuthVerifyResult.VERIFIED);
        assertThat(gateway.verify(PHONE, code)).isEqualTo(AuthVerifyResult.NOT_REQUESTED);
    }

    @Test
    void 발송_없이_확인하면_NOT_REQUESTED() {
        assertThat(gateway.verify(PHONE, "123456")).isEqualTo(AuthVerifyResult.NOT_REQUESTED);
    }

    @Test
    void 삼분이_지나면_EXPIRED() {
        gateway.sendCode(PHONE);
        String code = issuedCode(PHONE);

        clock.advance(Duration.ofMinutes(3));

        assertThat(gateway.verify(PHONE, code)).isEqualTo(AuthVerifyResult.EXPIRED);
    }

    @Test
    void 만료_직전에는_성공() {
        gateway.sendCode(PHONE);
        String code = issuedCode(PHONE);

        clock.advance(Duration.ofMinutes(3).minusSeconds(1));

        assertThat(gateway.verify(PHONE, code)).isEqualTo(AuthVerifyResult.VERIFIED);
    }

    @Test
    void 다섯번째_틀리면_TOO_MANY_ATTEMPTS_후_맞는_번호도_무효() {
        gateway.sendCode(PHONE);
        String code = issuedCode(PHONE);
        String wrong = code.equals("000000") ? "111111" : "000000";

        for (int i = 1; i < MockAuthGateway.MAX_ATTEMPTS; i++) {
            assertThat(gateway.verify(PHONE, wrong)).isEqualTo(AuthVerifyResult.MISMATCH);
        }
        assertThat(gateway.verify(PHONE, wrong)).isEqualTo(AuthVerifyResult.TOO_MANY_ATTEMPTS);
        assertThat(gateway.verify(PHONE, code)).isEqualTo(AuthVerifyResult.NOT_REQUESTED);
    }

    @Test
    void 재발송하면_이전_번호는_무효() {
        gateway.sendCode(PHONE);
        String first = issuedCode(PHONE);
        String second;
        do {
            gateway.sendCode(PHONE);
            second = issuedCode(PHONE);
        } while (second.equals(first));

        assertThat(gateway.verify(PHONE, first)).isEqualTo(AuthVerifyResult.MISMATCH);
        assertThat(gateway.verify(PHONE, second)).isEqualTo(AuthVerifyResult.VERIFIED);
    }

    @Test
    void 로그에는_전화번호_마스킹_인증번호_미포함() {
        gateway.sendCode(PHONE);
        String code = issuedCode(PHONE);

        ArgumentCaptor<OutboundApiLog> captor = ArgumentCaptor.forClass(OutboundApiLog.class);
        verify(writer).write(captor.capture());
        OutboundApiLog saved = captor.getValue();

        assertThat(saved.getApiType()).isEqualTo(ExternalApiType.AUTH);
        assertThat(saved.getOrderId()).isNull();
        assertThat(saved.getRequestBody()).contains("010****5678").doesNotContain(PHONE);
        assertThat(saved.getRequestBody() + saved.getResponseBody()).doesNotContain(code);
    }

    @Test
    void 전화번호가_비면_예외() {
        assertThatThrownBy(() -> gateway.sendCode(" ")).isInstanceOf(IllegalArgumentException.class);
    }

    /** 발송된 번호 꺼내기 (실제 업체는 번호를 돌려주지 않으므로 Gateway에 조회 메서드를 두지 않고 리플렉션 사용) */
    @SuppressWarnings("unchecked")
    private String issuedCode(String phone) {
        try {
            Field field = MockAuthGateway.class.getDeclaredField("codes");
            field.setAccessible(true);
            Object issued = ((Map<String, ?>) field.get(gateway)).get(phone);
            Method codeAccessor = issued.getClass().getDeclaredMethod("code");
            codeAccessor.setAccessible(true);
            return (String) codeAccessor.invoke(issued);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
