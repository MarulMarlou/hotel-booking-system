# Hotel Service - Документация

## Описание

Hotel Service — микросервис управления отелями и номерами. Реализует:
- CRUD операции для номеров
- Проверку доступности на заданные даты
- Временную блокировку слотов (reservations)
- Компенсационную логику (release)
- Идемпотентность через requestId

## Порт

**8082**

## Архитектура

```
POST /api/rooms/{id}/confirm-availability
   ├─→ Получить Room
   ├─→ Проверить пересечения RoomReservation
   ├─→ Если конфликт → throw RoomNotAvailableException
   ├─→ Если свободен → создать RESERVED резервацию
   └─→ Return ConfirmAvailabilityResponse(confirmed=true)

POST /api/rooms/{id}/release
   ├─→ Найти RoomReservation с bookingId
   ├─→ Изменить status на RELEASED
   └─→ Сохранить

GET /api/rooms?startDate=X&endDate=Y
   ├─→ Найти номера БЕЗ конфликтов на даты X-Y
   └─→ Return список RoomDto
```

## Базы данных

### H2 In-Memory

**URL**: `jdbc:h2:mem:hotel_db`  
**Console**: `http://localhost:8082/h2-console`

### Таблицы

#### hotels
```sql
CREATE TABLE hotels (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  name VARCHAR(255) NOT NULL,
  city VARCHAR(255),
  address VARCHAR(255)
);
```

#### rooms
```sql
CREATE TABLE rooms (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  hotel_id BIGINT NOT NULL,
  number VARCHAR(50) NOT NULL,
  available BOOLEAN DEFAULT TRUE,
  times_booked INT DEFAULT 0,
  FOREIGN KEY (hotel_id) REFERENCES hotels(id),
  UNIQUE KEY unique_room (hotel_id, number)
);
```

#### room_reservations
```sql
CREATE TABLE room_reservations (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  room_id BIGINT NOT NULL,
  booking_id BIGINT NOT NULL,
  start_date DATE NOT NULL,
  end_date DATE NOT NULL,
  status VARCHAR(50) NOT NULL,
  FOREIGN KEY (room_id) REFERENCES rooms(id)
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

### Hotel

```java
@Entity
@Table(name = "hotels")
public class Hotel {
    @Id @GeneratedValue
    private Long id;
    
    @Column(nullable = false)
    private String name;
    
    @Column
    private String city;
    
    @Column
    private String address;
    
    @OneToMany(mappedBy = "hotel")
    private List<Room> rooms;
}
```

### Room

```java
@Entity
@Table(name = "rooms")
public class Room {
    @Id @GeneratedValue
    private Long id;
    
    @ManyToOne
    private Hotel hotel;
    
    @Column(nullable = false)
    private String number;
    
    @Column(nullable = false)
    private Boolean available; // operational availability
    
    @Column(nullable = false)
    private Integer timesBooked; // booking statistics
    
    @OneToMany(mappedBy = "room")
    private List<RoomReservation> reservations;
}
```

**Важно**: `available` флаг показывает **операционную** доступность (ремонт/вывод из эксплуатации), 
а НЕ занятость по датам. Занятость проверяется по `RoomReservation` таблице.

### RoomReservation

```java
@Entity
@Table(name = "room_reservations")
public class RoomReservation {
    @Id @GeneratedValue
    private Long id;
    
    @ManyToOne
    private Room room;
    
    @Column(nullable = false)
    private Long bookingId; // ID из Booking Service
    
    @Column(nullable = false)
    private LocalDate startDate;
    
    @Column(nullable = false)
    private LocalDate endDate;
    
    @Column(nullable = false)
    private String status; // RESERVED, RELEASED, CONFIRMED
}
```

## Services

### RoomService

**Методы**:
```java
public RoomDto createRoom(RoomDto roomDto)
public List<RoomDto> getAllRooms()
public List<RoomDto> getAvailableRooms(LocalDate startDate, LocalDate endDate)
public RoomDto getRoomById(Long id)
public ConfirmAvailabilityResponse confirmAvailability(Long roomId, ConfirmAvailabilityRequest request)
public void releaseReservation(Long roomId, ReleaseReservationRequest request)
public void incrementTimesBooked(Long roomId)
```

**createRoom()**:
```
1. Получить Hotel по hotelId
2. Если не найден → throw ResourceNotFoundException
3. Создать Room с available=true, timesBooked=0
4. Сохранить и вернуть RoomDto
```

**getAvailableRooms(startDate, endDate)**:
```
1. SELECT rooms WHERE
   - available = true
   - room_id NOT IN (
       SELECT room_id FROM room_reservations
       WHERE status = 'RESERVED'
       AND start_date < endDate
       AND end_date > startDate
     )
2. Вернуть список
```

**confirmAvailability()**:
```
Шаг 1: Проверить идемпотентность
  if (isAlreadyProcessed(requestId))
    return getStoredResponse(requestId)

Шаг 2: Получить комнату
  Room room = roomRepository.findById(roomId)
  if (room == null)
    throw ResourceNotFoundException
  if (!room.available)
    throw RoomNotAvailableException

Шаг 3: Проверить конфликты
  conflicts = roomReservationRepository.findByRoomIdAndStatusAndDateRange(
    roomId, "RESERVED", startDate, endDate
  )
  if (!conflicts.isEmpty())
    throw RoomNotAvailableException

Шаг 4: Создать временную резервацию
  RoomReservation reservation = new RoomReservation(
    room, bookingId, startDate, endDate, "RESERVED"
  )
  roomReservationRepository.save(reservation)

Шаг 5: Сохранить результат
  response = ConfirmAvailabilityResponse(confirmed=true)
  idempotencyService.storeResponse(requestId, response)

Шаг 6: Вернуть ответ
  return response
```

**releaseReservation()**:
```
Шаг 1: Проверить идемпотентность
  if (isAlreadyProcessed(requestId))
    return

Шаг 2: Найти резервацию
  reservation = roomReservationRepository.findByBookingIdAndStatus(
    bookingId, "RESERVED"
  )
  if (reservation.isPresent())
    reservation.setStatus("RELEASED")
    roomReservationRepository.save(reservation)

Шаг 3: Сохранить результат
  idempotencyService.storeResponse(requestId, "OK")
```

### IdempotencyService

**Методы**:
```java
public boolean isAlreadyProcessed(String requestId)
public void storeResponse(String requestId, Object response)
public <T> T getStoredResponse(String requestId, Class<T> type)
```

**Логика**:
1. Проверить RequestIdempotency table
2. Если найден — вернуть кэшированный response
3. Если нет — обработать запрос

### JwtTokenProvider

**Методы**:
```java
public String getUsernameFromToken(String token)
public String getRoleFromToken(String token)
public Long getUserIdFromToken(String token)
public boolean validateToken(String token)
```

## Controllers

### RoomController

```java
@PostMapping
@PreAuthorize("hasRole('ADMIN')")
public ResponseEntity<RoomDto> createRoom(@RequestBody RoomDto roomDto)

@GetMapping
public ResponseEntity<List<RoomDto>> getAllRooms()

@GetMapping("/{id}")
public ResponseEntity<RoomDto> getRoomById(@PathVariable Long id)

@GetMapping("/recommend")
public ResponseEntity<List<RoomDto>> getRecommendedRooms(
  @RequestParam LocalDate startDate,
  @RequestParam LocalDate endDate
)

@PostMapping("/{id}/confirm-availability")
public ResponseEntity<ConfirmAvailabilityResponse> confirmAvailability(
  @PathVariable Long id,
  @RequestBody ConfirmAvailabilityRequest request
)

@PostMapping("/{id}/release")
public ResponseEntity<Void> releaseReservation(
  @PathVariable Long id,
  @RequestBody ReleaseReservationRequest request
)
```

## DTOs

### RoomDto

```java
@Data
public class RoomDto {
    private Long id;
    private String number;
    private Boolean available;
    private Integer timesBooked;
}
```

### ConfirmAvailabilityRequest

```java
@Data
public class ConfirmAvailabilityRequest {
    private Long bookingId;
    private LocalDate startDate;
    private LocalDate endDate;
    private String requestId;
}
```

### ConfirmAvailabilityResponse

```java
@Data
public class ConfirmAvailabilityResponse {
    private Long roomId;
    private Boolean confirmed;
    private String message;
}
```

### ReleaseReservationRequest

```java
@Data
public class ReleaseReservationRequest {
    private Long bookingId;
    private String requestId;
}
```

## Security Configuration

### JwtAuthenticationFilter

Аналогично Booking Service, использует JwtTokenProvider для валидации токенов.

## Примеры запросов

### 1. Создать номер (ADMIN)

```bash
curl -X POST http://localhost:8080/api/rooms \
  -H "Authorization: Bearer <ADMIN_TOKEN>" \
  -H "Content-Type: application/json" \
  -d '{
    "hotelId": 1,
    "number": "101"
  }'

# Ответ 201 Created:
{
  "id": 1,
  "number": "101",
  "available": true,
  "timesBooked": 0
}
```

### 2. Список номеров

```bash
curl -X GET http://localhost:8080/api/rooms \
  -H "Authorization: Bearer <TOKEN>"

# Ответ 200 OK:
[
  {
    "id": 1,
    "number": "101",
    "available": true,
    "timesBooked": 0
  }
]
```

### 3. Рекомендованные номера (отсортированные по timesBooked)

```bash
curl -X GET "http://localhost:8080/api/rooms/recommend?startDate=2025-11-10&endDate=2025-11-15" \
  -H "Authorization: Bearer <TOKEN>"

# Ответ 200 OK - номера отсортированы по timesBooked (меньше → свободнее)
```

### 4. Подтверждение доступности (INTERNAL - из Booking Service)

```bash
curl -X POST http://localhost:8082/api/rooms/1/confirm-availability \
  -H "Content-Type: application/json" \
  -d '{
    "bookingId": 1,
    "startDate": "2025-11-10",
    "endDate": "2025-11-15",
    "requestId": "abc-123-def"
  }'

# Ответ 200 OK:
{
  "roomId": 1,
  "confirmed": true,
  "message": "Room is available and reserved"
}
```

### 5. Отмена резервации (INTERNAL - компенсация)

```bash
curl -X POST http://localhost:8082/api/rooms/1/release \
  -H "Content-Type: application/json" \
  -d '{
    "bookingId": 1,
    "requestId": "abc-123-def"
  }'

# Ответ 200 OK
```

## Обработка ошибок

| Код | Ошибка | Причина |
|-----|--------|---------|
| 200 | OK | Успешный запрос |
| 201 | Created | Номер создан |
| 400 | Bad Request | Невалидные данные |
| 401 | Unauthorized | Токен отсутствует/истёк |
| 403 | Forbidden | Нужна ADMIN роль |
| 404 | Not Found | Номер/отель не найден |
| 409 | Conflict | Номер забронирован на эти даты |
| 500 | Internal Error | Ошибка сервера |

## Логирование

### Включить DEBUG

```yaml
logging:
  level:
    com.hotelbook.hotel: DEBUG
    org.springframework.security: DEBUG
```

### Примеры логов

```
2025-11-05T22:38:52.123+03:00 INFO - Creating room: 101 in hotel: 1
2025-11-05T22:38:52.150+03:00 INFO - Room created with id: 1
2025-11-05T22:38:52.200+03:00 INFO - Confirming availability for room: 1, bookingId: 1
2025-11-05T22:38:52.210+03:00 INFO - Room reservation created: id=5, roomId=1
2025-11-05T22:38:52.350+03:00 INFO - Releasing reservation for room: 1, bookingId: 1
```

## Конфигурация

### application.yml

```yaml
spring:
  application:
    name: hotel-service
  
  datasource:
    url: jdbc:h2:mem:hotel_db
    driverClassName: org.h2.Driver
  
  jpa:
    hibernate:
      ddl-auto: create-drop
    show-sql: false

server:
  port: 8082

eureka:
  client:
    service-url:
      defaultZone: http://localhost:8761/eureka/

jwt:
  secret: "MIIEpAIBAAKCAQEA0Z3VS5JJcds3xfn6/azKspk0Y6vU3OWqVOVT3Aqxm7n0jKvL/ajQpczx8R7hNzXk6dVRnc3K8hW/w8hQ7sPp5vMtO1LczXvGzF3k7rM9O2NqR8sP9V2qW3L5mN6oP8vD7qK3N9pO5rV8sT6uW9xR7sV8tU9vV2wX3xY4yZ5zA6bB7cC8dD9eE0fF1gG2hH3iI4jJ5kK6lL7mM8nN9oO0pP1qQ2rR3sS4tT5uU6vV7wW8xX9yY0zA1bB2cC3dD4eE5fF6gG7hH8iI9jJ0kK1lL2mM3nN4oO5pP6qQ7rR8sS9tU0vV1wW2xX3yY4z"
  expiration: 3600000
```

## Дата инициализация

При запуске `hotel-service` автоматически создаётся (в `RoomService.initializeData()`):
- Hotel с ID=1, name="Test Hotel", city="Moscow"

## Query Примеры

### Найти доступные номера

```sql
SELECT r.* FROM rooms r
LEFT JOIN room_reservations rr ON r.id = rr.room_id
  AND rr.status = 'RESERVED'
  AND rr.start_date < '2025-11-15'
  AND rr.end_date > '2025-11-10'
WHERE r.available = true
  AND rr.id IS NULL
ORDER BY r.times_booked ASC, r.id ASC;
```

### Проверить конфликты

```sql
SELECT * FROM room_reservations
WHERE room_id = ?
  AND status = 'RESERVED'
  AND start_date < ?
  AND end_date > ?;
```

## Performance

- Создание номера: ~50-100 ms
- Подтверждение доступности: ~100-150 ms
- Release резервации: ~50-100 ms
- Поиск доступных номеров: ~200-300 ms
