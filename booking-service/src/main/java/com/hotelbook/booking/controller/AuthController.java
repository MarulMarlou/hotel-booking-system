package com.hotelbook.booking.controller;

import com.hotelbook.booking.dto.AuthResponse;
import com.hotelbook.booking.dto.UserLoginRequest;
import com.hotelbook.booking.dto.UserRegisterRequest;
import com.hotelbook.booking.entity.User;
import com.hotelbook.booking.security.JwtTokenProvider;
import com.hotelbook.booking.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;
    private final JwtTokenProvider jwtTokenProvider;

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@RequestBody UserRegisterRequest request) {
        log.info("POST /api/user/register - Registering user: {}", request.getUsername());
        User user = userService.registerUser(request);
        
        String token = jwtTokenProvider.generateToken(user.getId(), user.getUsername(), user.getRole());
        AuthResponse response = AuthResponse.builder()
            .userId(user.getId())
            .username(user.getUsername())
            .token(token)
            .role(user.getRole())
            .expiresIn(jwtTokenProvider.getExpirationTime())
            .build();

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/auth")
    public ResponseEntity<AuthResponse> authenticate(@RequestBody UserLoginRequest request) {
        log.info("POST /api/user/auth - Authenticating user: {}", request.getUsername());
        User user = userService.authenticateUser(request.getUsername(), request.getPassword());

        String token = jwtTokenProvider.generateToken(user.getId(), user.getUsername(), user.getRole());
        AuthResponse response = AuthResponse.builder()
            .userId(user.getId())
            .username(user.getUsername())
            .token(token)
            .role(user.getRole())
            .expiresIn(jwtTokenProvider.getExpirationTime())
            .build();

        return ResponseEntity.ok(response);
    }
}
