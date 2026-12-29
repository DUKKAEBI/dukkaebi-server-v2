package com.ducami.common.security.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import com.ducami.common.security.authentication.SessionUnavailableException;
import com.ducami.common.security.jwt.DukkaebiJwtAuthenticationConverter;
import com.ducami.common.security.jwt.JwtValidator;
import com.ducami.common.security.reactive.ReactiveJwtExtractor;
import com.ducami.common.security.reactive.ReactiveSecurityExceptionHandler;
import com.ducami.common.security.servlet.JwtExtractor;
import com.ducami.common.security.servlet.ServletSecurityExceptionHandler;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ReactiveWebApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.server.SecurityWebFilterChain;
import tools.jackson.databind.json.JsonMapper;

class SecurityBeansTest {

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2025-01-01T00:00:00Z"), ZoneOffset.UTC);

    private static final AutoConfigurations SECURITY =
            AutoConfigurations.of(
                    ServletSecurityAutoConfiguration.class,
                    ReactiveSecurityAutoConfiguration.class);

    @Test
    void servletServiceOwnsItsFilterChain() {
        new WebApplicationContextRunner()
                .withConfiguration(SECURITY)
                .withBean(JsonMapper.class, () -> JsonMapper.builder().build())
                .run(context ->
                        assertThat(context)
                                .hasSingleBean(ServletSecurityExceptionHandler.class)
                                .hasSingleBean(JwtExtractor.class)
                                .hasSingleBean(JwtValidator.class)
                                .hasSingleBean(DukkaebiJwtAuthenticationConverter.class)
                                .doesNotHaveBean(ReactiveSecurityExceptionHandler.class)
                                .doesNotHaveBean(SecurityFilterChain.class));
    }

    @Test
    void reactiveServiceOwnsItsFilterChain() {
        new ReactiveWebApplicationContextRunner()
                .withConfiguration(SECURITY)
                .withBean(JsonMapper.class, () -> JsonMapper.builder().build())
                .run(context ->
                        assertThat(context)
                                .hasSingleBean(ReactiveSecurityExceptionHandler.class)
                                .hasSingleBean(ReactiveJwtExtractor.class)
                                .hasSingleBean(JwtValidator.class)
                                .hasSingleBean(DukkaebiJwtAuthenticationConverter.class)
                                .doesNotHaveBean(ServletSecurityExceptionHandler.class)
                                .doesNotHaveBean(SecurityWebFilterChain.class));
    }

    @Test
    void servletStoreFailureUsesServiceClockAndReturns503() {
        new WebApplicationContextRunner()
                .withConfiguration(SECURITY)
                .withBean(Clock.class, () -> CLOCK)
                .withBean(JsonMapper.class, () -> JsonMapper.builder().build())
                .run(context -> {
                    var response = new MockHttpServletResponse();
                    context.getBean(ServletSecurityExceptionHandler.class)
                            .commence(new MockHttpServletRequest(), response, unavailable());
                    assertThat(response.getStatus()).isEqualTo(503);
                    assertThat(response.getHeader("WWW-Authenticate")).isNull();
                    assertUnavailable(
                            context.getBean(JsonMapper.class), response.getContentAsString());
                });
    }

    @Test
    void reactiveStoreFailureUsesServiceClockAndReturns503() {
        new ReactiveWebApplicationContextRunner()
                .withConfiguration(SECURITY)
                .withBean(Clock.class, () -> CLOCK)
                .withBean(JsonMapper.class, () -> JsonMapper.builder().build())
                .run(context -> {
                    var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/"));
                    context.getBean(ReactiveSecurityExceptionHandler.class)
                            .commence(exchange, unavailable())
                            .block();
                    var response = exchange.getResponse();
                    assertThat(response.getStatusCode().value()).isEqualTo(503);
                    assertThat(response.getHeaders().getFirst("WWW-Authenticate")).isNull();
                    assertUnavailable(
                            context.getBean(JsonMapper.class), response.getBodyAsString().block());
                });
    }

    private static SessionUnavailableException unavailable() {
        return new SessionUnavailableException(new IllegalStateException("unavailable"));
    }

    private static void assertUnavailable(JsonMapper mapper, String json) {
        var error = mapper.readTree(json).path("error");
        assertThat(error.path("code").asString()).isEqualTo("SERVICE_UNAVAILABLE");
        assertThat(error.path("timestamp").asString()).isEqualTo(CLOCK.instant().toString());
    }
}
