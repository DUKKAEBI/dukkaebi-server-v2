package com.ducami.gateway.config;

import org.springframework.http.HttpMethod;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.stereotype.Component;

@Component
public class PathConfig {

    public void configure(ServerHttpSecurity.AuthorizeExchangeSpec auth) {
        // Services authorize API requests. Resource Server still validates supplied tokens.
        auth.pathMatchers("/api/v1/**")
                .permitAll()
                .pathMatchers(
                        HttpMethod.GET, "/actuator/health", "/actuator/health/**", "/actuator/info")
                .permitAll()
                .anyExchange()
                .denyAll();
    }
}
