package com.ducami.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.route.RouteLocator;

@SpringBootTest
class RoutesTest {

    @Autowired RouteLocator routeLocator;

    @Test
    void standaloneGatewayRoutesToAuthByDefault() {
        Map<String, String> uris =
                routeLocator
                        .getRoutes()
                        .collectMap(r -> r.getId(), r -> r.getUri().toString())
                        .block();

        assertThat(uris).containsEntry("auth-service", "http://localhost:8088");
    }
}
