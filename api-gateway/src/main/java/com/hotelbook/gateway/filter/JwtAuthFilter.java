package com.hotelbook.gateway.filter;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

@Slf4j
@Component
public class JwtAuthFilter extends AbstractGatewayFilterFactory<JwtAuthFilter.Config> {

    private static final String JWT_SECRET = "MIIEpAIBAAKCAQEA0Z3VS5JJcds3xfn6/azKspk0Y6vU3OWqVOVT3Aqxm7n0jKvL/ajQpczx8R7hNzXk6dVRnc3K8hW/w8hQ7sPp5vMtO1LczXvGzF3k7rM9O2NqR8sP9V2qW3L5mN6oP8vD7qK3N9pO5rV8sT6uW9xR7sV8tU9vV2wX3xY4yZ5zA6bB7cC8dD9eE0fF1gG2hH3iI4jJ5kK6lL7mM8nN9oO0pP1qQ2rR3sS4tT5uU6vV7wW8xX9yY0zA1bB2cC3dD4eE5fF6gG7hH8iI9jJ0kK1lL2mM3nN4oO5pP6qQ7rR8sS9tU0vV1wW2xX3yY4z";
    private static final SecretKey KEY = Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8));

    public JwtAuthFilter() {
        super(Config.class);
    }

    @Override
    public GatewayFilter apply(Config config) {
        return (exchange, chain) -> {
            String token = extractToken(exchange);

            if (token == null) {
                log.debug("❌ No token found");
                exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
                return exchange.getResponse().setComplete();
            }

            try {
                var claims = Jwts.parserBuilder()
                    .setSigningKey(KEY)
                    .build()
                    .parseClaimsJws(token)
                    .getBody();

                String role = (String) claims.get("role");
                String username = claims.getSubject();

                log.info("✅ JWT validated - user: {}, role: {}", username, role);

                // ⭐ ПРАВИЛЬНО: используем ServerWebExchange.mutate()
                ServerWebExchange newExchange = exchange.mutate()
                    .request(r -> r
                        .header("X-User", username)
                        .header("X-Role", role)
                    )
                    .build();

                log.info("🔐 Headers added - X-User: {}, X-Role: {}", username, role);

                return chain.filter(newExchange);
            } catch (Exception e) {
                log.error("❌ JWT validation failed: {}", e.getMessage());
                exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
                return exchange.getResponse().setComplete();
            }
        };
    }

    private String extractToken(ServerWebExchange exchange) {
        String authHeader = exchange.getRequest().getHeaders().getFirst("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return authHeader.substring(7);
        }
        return null;
    }

    public static class Config {
    }
}
