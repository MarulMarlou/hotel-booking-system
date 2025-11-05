# Hotel Booking System - Микросервисная архитектура

Распределённая система управления бронированиями отелей с использованием микросервисов, двухфазной согласованности данных и компенсационной логики.

## 📋 Содержание

- [Архитектура](#архитектура)
- [Компоненты](#компоненты)
- [Требования](#требования)
- [Установка и запуск](#установка-и-запуск)
- [API документация](#api-документация)
- [Примеры использования](#примеры-использования)
- [Тестирование](#тестирование)
- [Структура проекта](#структура-проекта)

---

## Архитектура

### Диаграмма системы

```
┌──────────────────────────────────────────────────────────┐
│              API Gateway (Port 8080)                      │
│  ✅ JWT Validation                                        │
│  ✅ Role-Based Access Control                             │
│  ✅ Request Routing & Proxy                               │
└─────────────┬──────────────────────────┬──────────────────┘
              │                          │
              ▼                          ▼
   ┌──────────────────────┐   ┌──────────────────────┐
   │  Booking Service     │   │  Hotel Service       │
   │  (Port 8083)         │   │  (Port 8082)         │
   │  ✅ User Auth        │   │  ✅ Room Management  │
   │  ✅ Bookings CRUD    │◄──┤  ✅ Availability     │
   │  ✅ 2-Phase Flow     │   │  ✅ Idempotency      │
   │  ✅ Compensation     │   │  ✅ Compensation     │
   └──────────┬───────────┘   └────────┬─────────────┘
              │                        │
              └────────────┬───────────┘
                           │
                    ┌──────▼──────┐
                    │ Eureka      │
                    │ (8761)      │
                    │ Service     │
                    │ Discovery   │
                    └─────────────┘
```

### Паттерны и подходы

- **Two-Step Consistency Pattern**: PENDING → CONFIRMED/CANCELLED
- **Compensation Logic**: Откат при ошибке
- **Idempotency**: RequestId для защиты от дублирования
- **Service Discovery**: Eureka для динамического обнаружения
- **JWT Security**: HS512, 1 час TTL
- **Role-Based Access Control**: ADMIN/USER роли

---

## Компоненты

### 1. API Gateway (Spring Cloud Gateway)

**Порт**: 8080

**Функции**:
- Единая точка входа для всех запросов
- JWT валидация и передача в backend сервисы
- Разграничение доступа по ролям
- Маршрутизация запросов

**Основные компоненты**:
- `JwtAuthFilter` - валидация JWT токенов
- `AuthorizeAdmin` - проверка ADMIN роли

**Маршруты**:
```
POST   /api/user/auth              → Booking Service
POST   /api/booking                → Booking Service
GET    /api/bookings               → Booking Service
GET    /api/booking/{id}           → Booking Service
DELETE /api/booking/{id}           → Booking Service

GET    /api/rooms                  → Hotel Service
GET    /api/rooms/{id}             → Hotel Service
GET    /api/rooms/recommend        → Hotel Service
POST   /api/rooms (ADMIN only)     → Hotel Service
```

### 2. Booking Service

**Порт**: 8083

**Функции**:
- Регистрация и аутентификация пользователей
- Создание и управление бронированиями
- Двухшаговая согласованность с Hotel Service
- Компенсационная логика при ошибках

**Entities**:
- `User` - пользователи системы
- `Booking` - бронирования (status: PENDING/CONFIRMED/CANCELLED)

**Ключевые сервисы**:
- `UserService` - управление пользователями
- `BookingService` - бизнес-логика бронирований
- `IdempotencyService` - защита от дублирования
- `JwtTokenProvider` - работа с JWT

**Эндпойнты**:
```
POST   /api/user/auth              - Авторизация (возвращает JWT)
POST   /api/booking                - Создать бронирование (USER)
GET    /api/bookings               - История бронирований (USER)
GET    /api/booking/{id}           - Получить бронирование (USER)
DELETE /api/booking/{id}           - Отменить бронирование (USER)
```

### 3. Hotel Service

**Порт**: 8082

**Функции**:
- Управление отелями и номерами
- Проверка доступности номеров
- Статистика загруженности
- Временная блокировка слотов

**Entities**:
- `Hotel` - отели
- `Room` - номера (с счётчиком times_booked)
- `RoomReservation` - временные блокировки

**Ключевые сервисы**:
- `RoomService` - управление номерами
- `IdempotencyService` - защита от дублирования
- `JwtTokenProvider` - валидация JWT

**Эндпойнты**:
```
GET    /api/rooms                  - Список номеров (USER)
GET    /api/rooms/{id}             - Информация о номере (USER)
GET    /api/rooms/recommend        - Рекомендованные номера (USER)
POST   /api/rooms                  - Создать номер (ADMIN)
POST   /api/rooms/{id}/confirm-availability  - Подтверждение (INTERNAL)
POST   /api/rooms/{id}/release     - Отмена блокировки (INTERNAL)
```

### 4. Eureka Server

**Порт**: 8761

**Функции**:
- Service Registry для динамического обнаружения сервисов
- Health checks и регистрация инстансов

---

## Требования

### Система

- **Java**: 17+
- **Maven**: 3.8+
- **OS**: Windows/macOS/Linux

### Зависимости (автоматически загружаются через Maven)

- Spring Boot 3.4.5
- Spring Cloud 2024.0.0 (совместимая с Boot 3.4.5)
- Spring Data JPA + H2
- Spring Security + JWT (jjwt 0.11.5)
- Lombok
- Feign Client для inter-service communication

---

## Установка и запуск

### 1. Клонирование репозитория

```bash
git clone https://github.com/yourusername/hotel-booking-system.git
cd hotel-booking-system
```

### 2. Структура проекта

```
hotel-booking-system/
├── eureka-server/                    # Service Discovery
├── api-gateway/                      # API Gateway
├── booking-service/                  # Booking Microservice
├── hotel-service/                    # Hotel Management Microservice
├── pom.xml                           # Parent POM
└── README.md                         # Этот файл
```

### 3. Запуск всех компонентов

#### Вариант 1: Последовательный запуск (рекомендуется)

**Терминал 1 - Eureka Server**:
```bash
cd eureka-server
mvn clean install -DskipTests
mvn spring-boot:run
# Eureka доступен на http://localhost:8761
```

**Терминал 2 - API Gateway**:
```bash
cd api-gateway
mvn clean install -DskipTests
mvn spring-boot:run
# Gateway доступен на http://localhost:8080
```

**Терминал 3 - Hotel Service**:
```bash
cd hotel-service
mvn clean install -DskipTests
mvn spring-boot:run
# Service доступен на http://localhost:8082
# H2 Console: http://localhost:8082/h2-console
```

**Терминал 4 - Booking Service**:
```bash
cd booking-service
mvn clean install -DskipTests
mvn spring-boot:run
# Service доступен на http://localhost:8083
# H2 Console: http://localhost:8083/h2-console
```

#### Вариант 2: Запуск из главной директории

```bash
# Собрать все модули
mvn clean install -DskipTests

# Запустить все сервисы одновременно (разные терминалы)
mvn -pl eureka-server spring-boot:run
mvn -pl api-gateway spring-boot:run
mvn -pl hotel-service spring-boot:run
mvn -pl booking-service spring-boot:run
```

### 4. Проверка запуска

```bash
# Проверить Eureka
curl http://localhost:8761

# Проверить Gateway доступна
curl http://localhost:8080/api/user/auth \
  -X POST \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"admin123"}'
```

---

## API Документация

### Аутентификация

Все запросы (кроме `/api/user/auth`) требуют JWT токен в заголовке:

```
Authorization: Bearer <JWT_TOKEN>
```

### Роли

- **USER**: Создание бронирований, просмотр своих бронирований
- **ADMIN**: Создание номеров, управление отелями

### Эндпойнты Booking Service

#### 1. Авторизация

```http
POST /api/user/auth
Content-Type: application/json

{
  "username": "user",
  "password": "user123"
}

# Ответ 200 OK:
{
  "token": "eyJhbGciOiJIUzUxMiJ9...",
  "username": "user",
  "role": "USER"
}
```

#### 2. Создание бронирования

```http
POST /api/booking
Authorization: Bearer <TOKEN>
Content-Type: application/json

{
  "roomId": 1,
  "startDate": "2025-11-10",
  "endDate": "2025-11-15",
  "autoSelect": false
}

# Ответ 201 CREATED:
{
  "id": 1,
  "userId": 2,
  "roomId": 1,
  "startDate": "2025-11-10",
  "endDate": "2025-11-15",
  "status": "CONFIRMED",
  "createdAt": "2025-11-05T22:38:52"
}
```

#### 3. История бронирований

```http
GET /api/bookings
Authorization: Bearer <TOKEN>

# Ответ 200 OK:
[
  {
    "id": 1,
    "roomId": 1,
    "status": "CONFIRMED",
    "startDate": "2025-11-10",
    "endDate": "2025-11-15"
  }
]
```

#### 4. Получить бронирование

```http
GET /api/booking/{id}
Authorization: Bearer <TOKEN>

# Ответ 200 OK - см. выше структуру
```

#### 5. Отменить бронирование

```http
DELETE /api/booking/{id}
Authorization: Bearer <TOKEN>

# Ответ 204 No Content
```

### Эндпойнты Hotel Service

#### 1. Список номеров

```http
GET /api/rooms
Authorization: Bearer <TOKEN>

# Ответ 200 OK:
[
  {
    "id": 1,
    "number": "999",
    "available": true,
    "timesBooked": 5
  }
]
```

#### 2. Рекомендованные номера

```http
GET /api/rooms/recommend?startDate=2025-11-10&endDate=2025-11-15
Authorization: Bearer <TOKEN>

# Ответ 200 OK - номера отсортированы по timesBooked
```

#### 3. Информация о номере

```http
GET /api/rooms/{id}
Authorization: Bearer <TOKEN>

# Ответ 200 OK
```

#### 4. Создать номер (ADMIN)

```http
POST /api/rooms
Authorization: Bearer <ADMIN_TOKEN>
Content-Type: application/json

{
  "hotelId": 1,
  "number": "101"
}

# Ответ 201 CREATED
```

---

## Примеры использования

### PowerShell Script (Windows)

```powershell
# 1. Admin вход
$adminAuth = Invoke-RestMethod -Uri "http://localhost:8080/api/user/auth" `
    -Method POST `
    -ContentType "application/json" `
    -Body (@{username="admin";password="admin123"} | ConvertTo-Json)

$adminToken = $adminAuth.token

# 2. Создать номер
$room = Invoke-RestMethod -Uri "http://localhost:8080/api/rooms" `
    -Method POST `
    -ContentType "application/json" `
    -Body (@{hotelId=1;number="999"} | ConvertTo-Json) `
    -Headers @{Authorization="Bearer $adminToken"}

$roomId = $room.id

# 3. User вход
$userAuth = Invoke-RestMethod -Uri "http://localhost:8080/api/user/auth" `
    -Method POST `
    -ContentType "application/json" `
    -Body (@{username="user";password="user123"} | ConvertTo-Json)

$userToken = $userAuth.token

# 4. Создать бронирование
$booking = Invoke-RestMethod -Uri "http://localhost:8080/api/booking" `
    -Method POST `
    -ContentType "application/json" `
    -Body (@{roomId=$roomId;startDate="2025-11-10";endDate="2025-11-15";autoSelect=$false} | ConvertTo-Json) `
    -Headers @{Authorization="Bearer $userToken"}

Write-Host "✅ Booking created: $($booking.id), Status: $($booking.status)"
```

### cURL (Linux/macOS)

```bash
# 1. Admin вход
TOKEN=$(curl -s -X POST http://localhost:8080/api/user/auth \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"admin123"}' | jq -r '.token')

# 2. Создать номер
ROOM=$(curl -s -X POST http://localhost:8080/api/rooms \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"hotelId":1,"number":"999"}')

ROOM_ID=$(echo $ROOM | jq '.id')

# 3. User вход
USER_TOKEN=$(curl -s -X POST http://localhost:8080/api/user/auth \
  -H "Content-Type: application/json" \
  -d '{"username":"user","password":"user123"}' | jq -r '.token')

# 4. Создать бронирование
curl -X POST http://localhost:8080/api/booking \
  -H "Authorization: Bearer $USER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"roomId":'$ROOM_ID',"startDate":"2025-11-10","endDate":"2025-11-15","autoSelect":false}'
```

---

## Тестирование

### Встроенные тестовые данные

При запуске `hotel-service` автоматически создаётся:
- Hotel с ID=1 (Test Hotel)

### Тестовые пользователи (Booking Service)

| Роль | Username | Password | Статус |
|------|----------|----------|--------|
| ADMIN | admin | admin123 | Активен |
| USER | user | user123 | Активен |

### Сценарии тестирования

#### ✅ Успешный сценарий (Happy Path)

1. Admin создаёт номер
2. User авторизуется
3. User создаёт бронирование
4. Booking переходит в CONFIRMED
5. Hotel Service подтверждает доступность

**Ожидаемый результат**: Booking.status = "CONFIRMED"

#### ✅ Конфликт доступности

1. User1 бронирует номер на 2025-11-10 to 2025-11-15
2. User2 пытается забронировать же номер на пересекающиеся даты
3. Hotel Service возвращает ошибку

**Ожидаемый результат**: 409 Conflict

#### ✅ Компенсационная логика

1. User пытается забронировать несуществующий номер
2. Booking создаётся в PENDING
3. Hotel Service возвращает ошибку
4. Booking переходит в CANCELLED

**Ожидаемый результат**: Booking.status = "CANCELLED"

#### ✅ Идемпотентность

1. User отправляет запрос на бронирование с requestId="abc-123"
2. Запрос обрабатывается успешно
3. User повторно отправляет ТОЧНО ТАКОЙ ЖЕ запрос
4. Система возвращает ТА ЖЕ ответ (без дублирования)

**Ожидаемый результат**: Одно бронирование, не два

### Запуск Unit Tests

```bash
# Все тесты
mvn test

# Только booking-service
mvn -pl booking-service test

# Только hotel-service
mvn -pl hotel-service test

# С покрытием
mvn test jacoco:report
```

### Логирование отладки

**Booking Service** (`application.yml`):
```yaml
logging:
  level:
    com.hotelbook: DEBUG
    org.springframework.security: DEBUG
```

**Hotel Service** (`application.yml`):
```yaml
logging:
  level:
    com.hotelbook: DEBUG
    org.springframework.security: DEBUG
```

---

## Структура проекта

```
hotel-booking-system/
│
├── eureka-server/
│   ├── src/main/java/com/hotelbook/eureka/
│   │   └── EurekaServerApplication.java
│   ├── src/main/resources/
│   │   └── application.yml
│   └── pom.xml
│
├── api-gateway/
│   ├── src/main/java/com/hotelbook/gateway/
│   │   ├── GatewayApplication.java
│   │   └── filter/
│   │       ├── JwtAuthFilter.java
│   │       └── AuthorizeAdmin.java
│   ├── src/main/resources/
│   │   └── application.yml
│   └── pom.xml
│
├── booking-service/
│   ├── src/main/java/com/hotelbook/booking/
│   │   ├── BookingServiceApplication.java
│   │   ├── controller/
│   │   │   ├── AuthController.java
│   │   │   └── BookingController.java
│   │   ├── service/
│   │   │   ├── UserService.java
│   │   │   ├── BookingService.java
│   │   │   ├── IdempotencyService.java
│   │   │   └── JwtTokenProvider.java
│   │   ├── entity/
│   │   │   ├── User.java
│   │   │   └── Booking.java
│   │   ├── repository/
│   │   │   ├── UserRepository.java
│   │   │   ├── BookingRepository.java
│   │   │   └── RequestIdempotencyRepository.java
│   │   ├── dto/
│   │   │   ├── BookingDto.java
│   │   │   └── CreateBookingRequest.java
│   │   ├── feign/
│   │   │   └── HotelServiceClient.java
│   │   ├── config/
│   │   │   └── SecurityConfig.java
│   │   ├── security/
│   │   │   ├── JwtAuthenticationFilter.java
│   │   │   └── JwtAuthenticationToken.java
│   │   └── exception/
│   │       ├── BookingException.java
│   │       └── ResourceNotFoundException.java
│   ├── src/main/resources/
│   │   └── application.yml
│   └── pom.xml
│
├── hotel-service/
│   ├── src/main/java/com/hotelbook/hotel/
│   │   ├── HotelServiceApplication.java
│   │   ├── controller/
│   │   │   └── RoomController.java
│   │   ├── service/
│   │   │   ├── RoomService.java
│   │   │   ├── IdempotencyService.java
│   │   │   └── JwtTokenProvider.java
│   │   ├── entity/
│   │   │   ├── Hotel.java
│   │   │   ├── Room.java
│   │   │   └── RoomReservation.java
│   │   ├── repository/
│   │   │   ├── HotelRepository.java
│   │   │   ├── RoomRepository.java
│   │   │   ├── RoomReservationRepository.java
│   │   │   └── RequestIdempotencyRepository.java
│   │   ├── dto/
│   │   │   ├── RoomDto.java
│   │   │   ├── ConfirmAvailabilityRequest.java
│   │   │   ├── ConfirmAvailabilityResponse.java
│   │   │   └── ReleaseReservationRequest.java
│   │   ├── config/
│   │   │   └── SecurityConfig.java
│   │   ├── security/
│   │   │   ├── JwtAuthenticationFilter.java
│   │   │   └── JwtTokenProvider.java
│   │   ├── mapper/
│   │   │   └── HotelMapper.java
│   │   └── exception/
│   │       ├── RoomNotAvailableException.java
│   │       └── ResourceNotFoundException.java
│   ├── src/main/resources/
│   │   └── application.yml
│   └── pom.xml
│
├── pom.xml (Parent POM)
└── README.md
```

---

## Ключевые особенности реализации

### 1. Two-Step Consistency Pattern

```
Шаг 1: Booking Service создаёт PENDING бронирование локально
        ↓
Шаг 2: Booking Service запрашивает подтверждение в Hotel Service
        ├─ Успех → PENDING → CONFIRMED ✅
        └─ Ошибка → PENDING → CANCELLED + компенсация 🔄
```

### 2. Компенсационная логика

При ошибке на Шаге 2:
- Booking переходит в CANCELLED
- Hotel Service получает запрос `/release` для отмены блокировки
- Система остаётся в согласованном состоянии

### 3. Idempotency через RequestId

```
1. Client отправляет: POST /api/booking with requestId="abc-123"
2. Service обрабатывает: сохраняет результат
3. Client повторяет (из-за тайм-аута): POST с ТЕМ ЖЕ requestId
4. Service возвращает: КЭШИРОВАННЫЙ результат (без дублирования)
```

### 4. JWT Security

- **Algorithm**: HS512
- **Key Size**: 512+ bits
- **TTL**: 1 hour (3600000 ms)
- **Claims**: `sub`, `userId`, `role`

### 5. Service Discovery

- Все сервисы регистрируются в Eureka
- Gateway использует Eureka для маршрутизации
- Автоматический health check каждые 30 секунд

---

## Возможные ошибки и их решение

### 1. "Hotel not found with id: 1"

**Причина**: Hotel не инициализирован при запуске

**Решение**: 
```java
// RoomService автоматически создаёт Hotel при @PostConstruct
// Если нет — проверьте логи hotel-service
```

### 2. "JWT token validation failed: key size is 408 bits"

**Причина**: SECRET слишком короткий для HS512

**Решение**: 
```yaml
# Используйте SECRET >= 512 bits (как в коде)
jwt.secret: "MIIEpAIBAAKCAQEA0Z3VS5JJcds3xfn6/azKspk0Y6vU3OWqVOVT3Aqxm7n0jKvL..."
```

### 3. "401 Unauthorized"

**Причина**: JWT токен невалиден или истёк

**Решение**:
```bash
# Получите новый токен
curl -X POST http://localhost:8080/api/user/auth \
  -H "Content-Type: application/json" \
  -d '{"username":"user","password":"user123"}'
```

### 4. "409 Conflict"

**Причина**: Номер забронирован на эти даты

**Решение**: Выберите другой номер или другие даты

### 5. "Name for argument not specified, -parameters flag needed"

**Причина**: Maven compiler не использует `-parameters` флаг

**Решение**: Пересоберите проект
```bash
mvn clean install -DskipTests
```

---

## Развёртывание в production

### Docker (рекомендуется)

Для каждого сервиса создайте `Dockerfile`:

```dockerfile
FROM openjdk:17-jdk-slim

WORKDIR /app

COPY target/*.jar app.jar

ENTRYPOINT ["java", "-jar", "app.jar"]
```

Постройте image:
```bash
mvn clean install -DskipTests
docker build -f eureka-server/Dockerfile -t eureka-server:latest eureka-server
docker build -f api-gateway/Dockerfile -t api-gateway:latest api-gateway
docker build -f booking-service/Dockerfile -t booking-service:latest booking-service
docker build -f hotel-service/Dockerfile -t hotel-service:latest hotel-service
```

### Docker Compose

```yaml
version: '3.8'

services:
  eureka-server:
    image: eureka-server:latest
    ports:
      - "8761:8761"

  api-gateway:
    image: api-gateway:latest
    ports:
      - "8080:8080"
    depends_on:
      - eureka-server

  booking-service:
    image: booking-service:latest
    ports:
      - "8083:8083"
    depends_on:
      - eureka-server

  hotel-service:
    image: hotel-service:latest
    ports:
      - "8082:8082"
    depends_on:
      - eureka-server
```

---

## Контрибьютинг

Если вы хотите улучшить проект:

1. Fork репозиторий
2. Создайте feature branch (`git checkout -b feature/AmazingFeature`)
3. Commit changes (`git commit -m 'Add some AmazingFeature'`)
4. Push to branch (`git push origin feature/AmazingFeature`)
5. Open Pull Request

---

## Лицензия

MIT License - см. LICENSE файл

---

## Справка по версиям

| Компонент | Версия |
|-----------|--------|
| Java | 17+ |
| Spring Boot | 3.4.5 |
| Spring Cloud | 2024.0.0 |
| Maven | 3.8+ |
| H2 | 2.3.232 |
| JWT (jjwt) | 0.11.5 |

---

## Полезные ссылки

- [Spring Boot Documentation](https://spring.io/projects/spring-boot)
- [Spring Cloud Documentation](https://spring.io/projects/spring-cloud)
- [JWT Introduction](https://jwt.io)
- [Eureka Service Discovery](https://github.com/Netflix/eureka)
- [Spring Cloud Gateway](https://spring.io/projects/spring-cloud-gateway)


