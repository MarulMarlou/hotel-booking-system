package com.hotelbook.booking.config;

import com.hotelbook.booking.entity.User;
import com.hotelbook.booking.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final BCryptPasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) throws Exception {
        // Создаём ADMIN пользователя
        if (!userRepository.existsByUsername("admin")) {
            User admin = User.builder()
                .username("admin")
                .password(passwordEncoder.encode("admin123"))
                .email("admin@example.com")
                .role("ADMIN")
                .build();
            userRepository.save(admin);
            log.info("Admin user created: username=admin, password=admin123");
        }

        // Создаём обычного USER пользователя для тестирования
        if (!userRepository.existsByUsername("user")) {
            User user = User.builder()
                .username("user")
                .password(passwordEncoder.encode("user123"))
                .email("user@example.com")
                .role("USER")
                .build();
            userRepository.save(user);
            log.info("User created: username=user, password=user123");
        }
    }
}
