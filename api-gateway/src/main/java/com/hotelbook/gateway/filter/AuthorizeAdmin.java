package com.hotelbook.gateway.filter;

import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class AuthorizeAdmin extends AbstractGatewayFilterFactory<AuthorizeAdmin.Config> {

    public AuthorizeAdmin() {
        super(Config.class);
    }

    @Override
    public GatewayFilter apply(Config config) {
        return (exchange, chain) -> {
            String role = exchange.getRequest().getHeaders().getFirst("X-Role");
            
            log.info(" AuthorizeAdmin filter - X-Role header: {}", role);

            if (!"ADMIN".equals(role)) {
                log.warn(" FORBIDDEN - need ADMIN role, got: {}", role);
                exchange.getResponse().setStatusCode(HttpStatus.FORBIDDEN);
                return exchange.getResponse().setComplete();
            }

            log.info(" ADMIN access granted");
            return chain.filter(exchange);
        };
    }

    public static class Config {
    }
}
