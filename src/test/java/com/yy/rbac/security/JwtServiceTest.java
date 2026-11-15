package com.yy.rbac.security;

import com.yy.rbac.common.BusinessException;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    private final JwtService jwtService = new JwtService(SECRET, Duration.ofMinutes(30), Duration.ofDays(7));

    @Test
    void shouldCreateAndParseAccessToken() {
        String token = jwtService.createAccessToken(1L, "admin", 3);

        JwtService.JwtPayload payload = jwtService.parse(token);

        assertThat(payload.userId()).isEqualTo(1L);
        assertThat(payload.username()).isEqualTo("admin");
        assertThat(payload.version()).isEqualTo(3);
        assertThat(payload.type()).isEqualTo("access");
        assertThat(payload.jti()).hasSize(32);
        assertThat(payload.expiresAt()).isGreaterThan(System.currentTimeMillis() / 1000);
    }

    @Test
    void shouldKeepRefreshType() {
        String token = jwtService.createRefreshToken(2L, "tester", 0);

        assertThat(jwtService.parse(token).type()).isEqualTo("refresh");
    }

    @Test
    void shouldRejectTamperedPayload() {
        String token = jwtService.createAccessToken(1L, "admin", 0);
        String tampered = token.substring(0, token.lastIndexOf('.') + 1) + "AAAA";

        assertThatThrownBy(() -> jwtService.parse(tampered))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("签名");
    }

    @Test
    void shouldRejectExpiredToken() {
        JwtService expired = new JwtService(SECRET, Duration.ofSeconds(-1), Duration.ofDays(7));
        String token = expired.createAccessToken(1L, "admin", 0);

        assertThatThrownBy(() -> jwtService.parse(token))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("过期");
    }

    @Test
    void shouldRejectMalformedToken() {
        assertThatThrownBy(() -> jwtService.parse("a.b"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("格式");
    }
}
