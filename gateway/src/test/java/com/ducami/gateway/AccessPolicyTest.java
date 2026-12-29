package com.ducami.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ducami.common.security.jwt.JwtSession;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.ReactiveHashOperations;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import reactor.core.publisher.Mono;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AccessPolicyTest {
    private static HttpServer upstream;

    @LocalServerPort int port;
    @MockitoBean ReactiveJwtDecoder decoder;
    @MockitoBean ReactiveStringRedisTemplate redis;
    private final ReactiveHashOperations<String, String, String> sessions = mock();

    @BeforeEach
    void setUp() {
        when(redis.<String, String>opsForHash()).thenReturn(sessions);
    }

    final HttpClient client = HttpClient.newHttpClient();

    @DynamicPropertySource
    static void registerUpstream(DynamicPropertyRegistry properties) throws IOException {
        upstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        upstream.createContext(
                "/api/v1/",
                exchange -> {
                    try (exchange) {
                        var headers = exchange.getRequestHeaders();
                        boolean spoofed =
                                List.of("X-User-Id", "X-User-Role", "X-User-Roles").stream()
                                        .anyMatch(headers::containsKey);
                        String bearer = headers.getFirst("Authorization");
                        int status =
                                switch (exchange.getRequestURI().getPath()) {
                                    case "/api/v1/users/me" -> bearer == null ? 401 : 200;
                                    case "/api/v1/users/restricted" -> 403;
                                    default -> 204;
                                };
                        if (spoofed || (bearer != null && !"Bearer member-token".equals(bearer))) {
                            status = 400;
                        }
                        exchange.getResponseHeaders().add("X-Test-Upstream", "service");
                        exchange.sendResponseHeaders(status, -1);
                    }
                });
        upstream.start();
        String url = "http://127.0.0.1:" + upstream.getAddress().getPort();
        properties.add("AUTH_SERVICE_URL", () -> url);
    }

    @AfterAll
    static void stopUpstream() {
        if (upstream != null) {
            upstream.stop(0);
        }
    }

    HttpRequest.Builder at(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/" + path));
    }

    HttpResponse<String> send(HttpRequest.Builder r) throws Exception {
        return client.send(r.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void anonymousRequestsAreAuthorizedByTheService() throws Exception {
        var publicResponse = send(at("users/public").GET());
        assertThat(publicResponse.statusCode()).isEqualTo(204);
        var protectedResponse = send(at("users/me").GET());
        assertThat(protectedResponse.statusCode()).isEqualTo(401);
        assertThat(protectedResponse.headers().firstValue("X-Test-Upstream")).contains("service");
    }

    @Test
    void forwardsOriginalBearerAndStripsUntrustedIdentityHeaders() throws Exception {
        allowToken("member-token", "MEMBER");
        var response =
                send(
                        withIdentityHeaders(at("users/me"))
                                .header("Authorization", "Bearer member-token"));
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(send(withIdentityHeaders(at("users/me"))).statusCode()).isEqualTo(401);
    }

    private HttpRequest.Builder withIdentityHeaders(HttpRequest.Builder request) {
        return request.header("x-user-id", "123")
                .header("X-User-Role", "ADMIN")
                .header("X-User-Roles", "ADMIN");
    }

    @Test
    void downstreamForbiddenResponseIsPreserved() throws Exception {
        allowToken("member-token", "MEMBER");
        var response = send(at("users/restricted").header("Authorization", "Bearer member-token"));
        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.headers().firstValue("X-Test-Upstream")).contains("service");
    }

    @Test
    void invalidBearerNeverReachesPublicRoute() throws Exception {
        when(decoder.decode("invalid"))
                .thenReturn(Mono.error(new BadJwtException("Invalid token")));
        var response = send(at("users/public").header("Authorization", "Bearer invalid"));
        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("X-Test-Upstream")).isEmpty();
    }

    @Test
    void unregisteredApiHasNoRoute() throws Exception {
        assertThat(send(at("unknown/resource")).statusCode()).isEqualTo(404);
    }

    @Test
    void currentUser_inactiveSession_returnsUnauthorized() throws Exception {
        allowToken("inactive-token", "MEMBER");
        when(sessions.get(eq(JwtSession.key(1)), anyString())).thenReturn(Mono.empty());
        var res = send(at("users/me").GET().header("Authorization", "Bearer inactive-token"));
        assertThat(res.statusCode()).isEqualTo(401);
        assertThat(res.body()).contains("UNAUTHORIZED");
    }

    @Test
    void browserPreflight_localFrontend_canSendBearer() throws Exception {
        var res =
                send(
                        at("users/me")
                                .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
                                .header("Origin", "http://localhost:5173")
                                .header("Access-Control-Request-Method", "GET")
                                .header("Access-Control-Request-Headers", "Authorization"));
        assertThat(res.statusCode()).isEqualTo(200);
        assertThat(res.headers().firstValue("Access-Control-Allow-Origin"))
                .contains("http://localhost:5173");
    }

    @Test
    void redisFailureBlocksAuthenticatedRequestsWithoutForcingLogout() throws Exception {
        allowToken("admin-token", "ADMIN");
        when(sessions.get(eq(JwtSession.key(1)), anyString()))
                .thenReturn(Mono.error(new IllegalStateException("Unavailable")));
        var res = send(at("users/me").GET().header("Authorization", "Bearer admin-token"));
        assertThat(res.statusCode()).isEqualTo(503);
        assertThat(res.body()).contains("SERVICE_UNAVAILABLE");
        assertThat(send(at("users/public").GET()).statusCode()).isEqualTo(204);
    }

    @Test
    void staleAdminRoleIsRejectedBeforeAuthorization() throws Exception {
        allowToken("admin-token", "ADMIN");
        when(sessions.get(eq(JwtSession.key(1)), anyString())).thenReturn(Mono.just("MEMBER"));
        var response = send(at("users/me").GET().header("Authorization", "Bearer admin-token"));
        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).contains("UNAUTHORIZED");
    }

    private void allowToken(String value, String... roles) {
        Jwt jwt = token(value, roles);
        when(decoder.decode(value)).thenReturn(Mono.just(jwt));
    }

    private Jwt token(String value, String... roles) {
        String sid = UUID.randomUUID().toString();
        when(sessions.get(JwtSession.key(1), sid))
                .thenReturn(Mono.just(JwtSession.roles(List.of(roles))));
        return Jwt.withTokenValue(value)
                .header("alg", "RS256")
                .subject("1")
                .expiresAt(Instant.now().plusSeconds(300))
                .audience(List.of("dukkaebi-api"))
                .claim("sid", sid)
                .claim("jti", UUID.randomUUID().toString())
                .issuedAt(Instant.now())
                .claim("roles", List.of(roles))
                .build();
    }
}
