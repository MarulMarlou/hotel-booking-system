package com.hotelbook.booking.security;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;

public class JwtAuthenticationToken extends AbstractAuthenticationToken {

    private final String username;
    private final String role;
    private final Long userId;

    public JwtAuthenticationToken(String username, String role, Long userId) {
        super(AuthorityUtils.createAuthorityList("ROLE_" + role));
        this.username = username;
        this.role = role;
        this.userId = userId;
        setAuthenticated(true);
    }

    @Override
    public Object getCredentials() {
        return null;
    }

    @Override
    public Object getPrincipal() {
        return username;
    }

    public String getUsername() {
        return username;
    }

    public String getRole() {
        return role;
    }

    public Long getUserId() {
        return userId;
    }
}
