package com.ducami.common.security.servlet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ducami.common.security.authentication.SessionUnavailableException;
import com.ducami.common.security.jwt.DukkaebiJwtAuthenticationConverter;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

class RedisJwtAuthenticationConverterTest {
    private static final String KEY = "auth:sessions:{42}";
    private static final String SID = UUID.randomUUID().toString();
    private final HashOperations<String, String, String> sessions = mock();
    private final StringRedisTemplate redis = mock();
    private final RedisJwtAuthenticationConverter converter =
            new RedisJwtAuthenticationConverter(new DukkaebiJwtAuthenticationConverter(), redis);
    private final Jwt jwt =
            Jwt.withTokenValue("access")
                    .header("alg", "RS256")
                    .subject("42")
                    .claim("sid", SID)
                    .claim("roles", List.of("MEMBER", "ADMIN"))
                    .build();

    @BeforeEach
    void setUp() {
        when(redis.<String, String>opsForHash()).thenReturn(sessions);
    }

    @Test
    void activeSessionAcceptsCanonicalRoleOrder() {
        when(sessions.get(KEY, SID)).thenReturn("ADMIN,MEMBER");

        var token = converter.convert(jwt);

        assertThat(token.isAuthenticated()).isTrue();
        assertThat(token.getPrincipal().userId()).isEqualTo(42);
        assertThat(token.getPrincipal().sessionId()).hasToString(SID);
    }

    @Test
    void missingSessionRejectsToken() {
        assertThatThrownBy(() -> converter.convert(jwt))
                .isInstanceOf(InvalidBearerTokenException.class);
    }

    @Test
    void revokedRoleRejectsStaleToken() {
        when(sessions.get(KEY, SID)).thenReturn("MEMBER");

        assertThatThrownBy(() -> converter.convert(jwt))
                .isInstanceOf(InvalidBearerTokenException.class);
    }

    @Test
    void redisFailureIsDistinctFromAnInvalidToken() {
        var failure = new DataAccessResourceFailureException("unavailable");
        when(sessions.get(KEY, SID)).thenThrow(failure);

        assertThatThrownBy(() -> converter.convert(jwt))
                .isInstanceOf(SessionUnavailableException.class)
                .hasCause(failure);
    }
}
