# Booking Service - Документация

## Описание

Booking Service — микросервис управления бронированиями и авторизацией пользователей. Реализует:
- Регистрацию и аутентификацию (JWT)
- Создание и управление бронированиями
- Two-Step Consistency Pattern
- Компенсационную логику при ошибках
- Идемпотентность через requestId

## Порт

**8083**

## Архитектура

```
POST /api/user/auth
   ├─→ UserService.authenticate(username, password)
   └─→ JwtTokenProvider.generateToken(user)
       └─→ Return JWT token

POST /api/booking
   ├─→ Шаг 1: BookingService.createBooking() → PENDING
   ├─→ Шаг 2: HotelServiceClient.confirmAvailability()
   │           ├─ Успех → CONFIRMED ✅
   │           └─ Ошибка → CANCELLED + release() 🔄
   └─→ IdempotencyService.storeResponse(requestId)

GET /api/bookings
   └─→ BookingService.getUserBookings(userId)

DELETE /api/booking/{id}
   └─→ BookingService.cancelBooking(id, userId)
```

## Базы данных

### H2 In-Memory

**URL**: `jdbc:h2:mem:booking_db`  
**Console**: `http://localhost:8083/h2-console`

### Таблицы

#### users
```sql
CREATE TABLE users (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  username VARCHAR(255) UNIQUE NOT NULL,
  password VARCHAR(255) NOT NULL,
  role VARCHAR(50) NOT NULL DEFAULT 'USER'
);
```

#### bookings
```sql
CREATE TABLE bookings (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  room_id BIGINT NOT NULL,
  start_date DATE NOT NULL,
  end_date DATE NOT NULL,
  status VARCHAR(50) NOT NULL DEFAULT 'PENDING',
  created_at TIMESTAMP NOT NULL,
  FOREIGN KEY (user_id) REFERENCES users(id)
);
```

#### request_idempotency
```sql
CREATE TABLE request_idempotency (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  request_id VARCHAR(255) UNIQUE NOT NULL,
  response VARCHAR(4000) NOT NULL,
  created_at TIMESTAMP NOT NULL
);
```

## Entities

### User

```java
@Entity
@Table(name = "users")
public class User {
    @Id @GeneratedValue
    private Long id;
    
    @Column(unique = true, nullable = false)
    private String username;
    
    @Column(nullable = false)
    private String password;
    
    @Column(nullable = false)
    private String role; // USER or ADMIN
}
```

### Booking

```java
@Entity
@Table(name = "bookings")
public class Booking {
    @Id @GeneratedValue
    private Long id;
    
    @ManyToOne
    private User user;
    
    @Column(nullable = false)
    private Long roomId;
    
    @Column(nullable = false)
    private LocalDate startDate;
    
    @Column(nullable = false)
    private LocalDate endDate;
    
    @Column(nullable = false)
    private String status; // PENDING, CONFIRMED, CANCELLED
    
    @Column(nullable = false)
    private LocalDateTime createdAt;
}
```

## Services

### UserService

**Методы**:
```java
public User authenticate(String username, String password)
public User getUserById(Long id)
public User createUser(String username, String password, String role)
```

**Логика**:
1. findByUsername(username)
2. comparePassword(input, stored)
3. Возврат User если совпадает

### BookingService

**Методы**:
```java
public BookingDto createBooking(Long userId, CreateBookingRequest request)
public List<BookingDto> getUserBookings(Long userId)
public BookingDto getBookingById(Long id, Long userId)
public void cancelBooking(Long id, Long userId)
```

**Two-Step Flow**:
```
Шаг 1 - Локальная транзакция:
  Booking.status = PENDING
  bookingRepository.save(booking)

Шаг 2 - Удалённый вызов:
  hotelServiceClient.confirmAvailability(
    roomId, 
    ConfirmAvailabilityRequest(bookingId, startDate, endDate, requestId)
  )
  
  Если успех (200 OK):
    Booking.status = CONFIRMED
    bookingRepository.save(booking)
  
  Если ошибка (4xx, 5xx, timeout):
    Booking.status = CANCELLED
    bookingRepository.save(booking)
    hotelServiceClient.releaseReservation(...)
    throw BookingException
```

### IdempotencyService

**Методы**:
```java
public boolean isAlreadyProcessed(String requestId)
public void storeResponse(String requestId, Object response)
public <T> T getStoredResponse(String requestId, Class<T> type)
```

**Логика**:
1. Проверить requestIdempotencyRepository.findByRequestId(requestId)
2. Если найден — возвернуть кэшированный response
3. Если нет — обработать и сохранить результат

### JwtTokenProvider

**Методы**:
```java
public String generateToken(User user)
public String getUsernameFromToken(String token)
public Long getUserIdFromToken(String token)
public String getRoleFromToken(String token)
public boolean validateToken(String token)
```

**Конфиг**:
```
Algorithm: HS512
Key: "MIIEpAIBAAKCAQEA0Z3VS5JJcds..." (512+ bits)
TTL: 3600000 ms (1 hour)
```

## Feign Client

### HotelServiceClient

```java
@FeignClient(
  name = "hotel-service",
  url = "http://localhost:8082"
)
public interface HotelServiceClient {
    
    @PostMapping("/api/rooms/{id}/confirm-availability")
    ResponseEntity<?> confirmAvailability(
      @PathVariable Long id,
      @RequestBody Map<String, Object> request
    );
    
    @PostMapping("/api/rooms/{id}/release")
    ResponseEntity<?> releaseReservation(
      @PathVariable Long id,
      @RequestBody Map<String, Object> request
    );
}
```

## Controllers

### AuthController

```java
@PostMapping("/api/user/auth")
public ResponseEntity<?> authenticate(@RequestBody AuthRequest request)

// Request:
{
  "username": "user",
  "password": "user123"
}

// Response 200 OK:
{
  "token": "eyJhbGciOiJIUzUxMiJ9...",
  "username": "user",
  "role": "USER"
}
```

### BookingController

```java
@PostMapping("/api/booking")
@PreAuthorize("hasRole('USER')")
public ResponseEntity<BookingDto> createBooking(
  Authentication authentication,
  @RequestBody CreateBookingRequest request
)

@GetMapping("/api/bookings")
public ResponseEntity<List<BookingDto>> getUserBookings(Authentication authentication)

@GetMapping("/api/booking/{id}")
public ResponseEntity<BookingDto> getBookingById(
  Authentication authentication,
  @PathVariable Long id
)

@DeleteMapping("/api/booking/{id}")
public ResponseEntity<Void> cancelBooking(
  Authentication authentication,
  @PathVariable Long id
)
```

## DTOs

### CreateBookingRequest

```java
@Data
public class CreateBookingRequest {
    private Long roomId;
    private LocalDate startDate;
    private LocalDate endDate;
    private Boolean autoSelect;
}
```

### BookingDto

```java
@Data
public class BookingDto {
    private Long id;
    private Long userId;
    private Long roomId;
    private LocalDate startDate;
    private LocalDate endDate;
    private String status;
    private String createdAt;
}
```

## Security Configuration

### JwtAuthenticationFilter

```java
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    
    protected void doFilterInternal(
      HttpServletRequest request,
      HttpServletResponse response,
      FilterChain chain
    ) throws ServletException, IOException {
        
        String token = extractToken(request);
        if (token != null && jwtTokenProvider.validateToken(token)) {
            String username = jwtTokenProvider.getUsernameFromToken(token);
            Long userId = jwtTokenProvider.getUserIdFromToken(token);
            String role = jwtTokenProvider.getRoleFromToken(token);
            
            // Создать Authentication и установить в Security Context
            JwtAuthenticationToken auth = new JwtAuthenticationToken(
              username, userId, role
            );
            SecurityContextHolder.getContext().setAuthentication(auth);
        }
        
        chain.doFilter(request, response);
    }
}
```

## Примеры запросов

### 1. Авторизация

```bash
curl -X POST http://localhost:8080/api/user/auth \
  -H "Content-Type: application/json" \
  -d '{
    "username": "user",
    "password": "user123"
  }'
```

### 2. Создание бронирования

```bash
curl -X POST http://localhost:8080/api/booking \
  -H "Authorization: Bearer eyJhbGc..." \
  -H "Content-Type: application/json" \
  -d '{
    "roomId": 1,
    "startDate": "2025-11-10",
    "endDate": "2025-11-15",
    "autoSelect": false
  }'
```

### 3. История бронирований

```bash
curl -X GET http://localhost:8080/api/bookings \
  -H "Authorization: Bearer eyJhbGc..."
```

### 4. Отмена бронирования

```bash
curl -X DELETE http://localhost:8080/api/booking/1 \
  -H "Authorization: Bearer eyJhbGc..."
```

## Обработка ошибок

| Код | Ошибка | Причина |
|-----|--------|---------|
| 200 | OK | Успешный запрос |
| 201 | Created | Бронирование создано |
| 204 | No Content | Бронирование отменено |
| 400 | Bad Request | Невалидные данные |
| 401 | Unauthorized | Токен отсутствует/истёк |
| 403 | Forbidden | Недостаточно прав |
| 404 | Not Found | Бронирование не найдено |
| 409 | Conflict | Номер забронирован на эти даты |
| 500 | Internal Error | Ошибка на сервере |

## Логирование

### Включить DEBUG

```yaml
logging:
  level:
    com.hotelbook.booking: DEBUG
    org.springframework.security: DEBUG
```

### Примеры логов

```
2025-11-05T22:38:52.123+03:00 INFO - Authenticating user: user
2025-11-05T22:38:52.150+03:00 INFO - Creating booking for user: 2, roomId: 1, requestId: abc-123
2025-11-05T22:38:52.200+03:00 DEBUG - Idempotency check for requestId: abc-123 - exists: false
2025-11-05T22:38:52.250+03:00 INFO - Calling Hotel Service: POST /api/rooms/1/confirm-availability
2025-11-05T22:38:52.350+03:00 INFO - Booking CONFIRMED with id: 1
```

## Конфигурация

### application.yml

```yaml
spring:
  application:
    name: booking-service
  
  datasource:
    url: jdbc:h2:mem:booking_db
    driverClassName: org.h2.Driver
  
  jpa:
    hibernate:
      ddl-auto: create-drop
    show-sql: false

server:
  port: 8083

eureka:
  client:
    service-url:
      defaultZone: http://localhost:8761/eureka/

jwt:
  secret: "MIIEpAIBAAKCAQEA0Z3VS5JJcds3xfn6/azKspk0Y6vU3OWqVOVT3Aqxm7n0jKvL/ajQpczx8R7hNzXk6dVRnc3K8hW/w8hQ7sPp5vMtO1LczXvGzF3k7rM9O2NqR8sP9V2qW3L5mN6oP8vD7qK3N9pO5rV8sT6uW9xR7sV8tU9vV2wX3xY4yZ5zA6bB7cC8dD9eE0fF1gG2hH3iI4jJ5kK6lL7mM8nN9oO0pP1qQ2rR3sS4tT5uU6vV7wW8xX9yY0zA1bB2cC3dD4eE5fF6gG7hH8iI9jJ0kK1lL2mM3nN4oO5pP6qQ7rR8sS9tU0vV1wW2xX3yY4z"
  expiration: 3600000
```

## Тестовые сценарии

### Happy Path

```
1. POST /api/user/auth (username=user, password=user123)
   ✅ 200 OK, token='eyJhbGc...'

2. POST /api/booking (roomId=1, dates=2025-11-10 to 2025-11-15)
   ✅ 201 Created, status='CONFIRMED'

3. GET /api/bookings
   ✅ 200 OK, список содержит бронирование
```

### Error Path

```
1. POST /api/booking с невалидными датами (endDate < startDate)
   ❌ 400 Bad Request

2. POST /api/booking для заброниованного номера
   ❌ 409 Conflict, status='CANCELLED', compensation выполнена
```

## Performance

- Создание бронирования (успех): ~200-300 ms
- Создание бронирования (ошибка с компенсацией): ~500-700 ms
- Аутентификация: ~50-100 ms
- Парсинг JWT: ~1-2 ms
