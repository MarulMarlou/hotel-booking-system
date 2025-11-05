# API Gateway - Документация

## Описание

API Gateway (Spring Cloud Gateway) — единая точка входа для всех запросов в систему. Выполняет:
- JWT валидацию
- Разграничение доступа по ролям
- Маршрутизацию запросов к микросервисам
- Прокси-передачу токенов

## Порт

**8080**

## Архитектура

```
Client
   │
   ├─→ JWT валидация (JwtAuthFilter)
   │      ├─ Извлечение токена из Authorization header
   │      ├─ Валидация подписи (HS512)
   │      ├─ Проверка срока действия
   │      └─ Добавление X-User, X-Role в headers
   │
   ├─→ Авторизация (AuthorizeAdmin для protected routes)
   │      └─ Проверка роли ADMIN для POST /api/rooms
   │
   └─→ Маршрутизация
        ├─ /api/booking/** → Booking Service (8083)
        ├─ /api/rooms/** → Hotel Service (8082)
        └─ /api/user/auth → Booking Service (прямо)
```

## Компоненты

### JwtAuthFilter

**Файл**: `src/main/java/com/hotelbook/gateway/filter/JwtAuthFilter.java`

**Функции**:
1. Извлечение JWT токена из Authorization заголовка
2. Валидация подписи с SECRET KEY
3. Парсинг claims (subject, role, userId)
4. Добавление X-User и X-Role в header запроса
5. Передача запроса следующему фильтру

**Алгоритм**:
```java
1. extractToken(exchange) → "eyJhbGci..."
2. Jwts.parser().setSigningKey(KEY).parseClaimsJws(token)
3. Получить: subject, role, userId
4. exchange.mutate().request(r → r.header("X-User", subject).header("X-Role", role)).build()
5. chain.filter(newExchange)
```

### AuthorizeAdmin

**Файл**: `src/main/java/com/hotelbook/gateway/filter/AuthorizeAdmin.java`

**Функции**:
- Проверка X-Role = "ADMIN"
- Отклонение с 403 Forbidden если роль не ADMIN

**Применяется к**:
- `POST /api/rooms` (создание номера)

## Routes Configuration

**Файл**: `src/main/resources/application.yml`

```yaml
spring.cloud.gateway.routes:
  - id: hotel-get-rooms
    uri: http://localhost:8082
    predicates:
      - Path=/api/rooms
      - Method=GET
    filters:
      - JwtAuthFilter

  - id: hotel-create-room
    uri: http://localhost:8082
    predicates:
      - Path=/api/rooms
      - Method=POST
    filters:
      - JwtAuthFilter
      - AuthorizeAdmin

  - id: booking-create
    uri: http://localhost:8083
    predicates:
      - Path=/api/booking
      - Method=POST
    filters:
      - JwtAuthFilter

  - id: booking-auth
    uri: http://localhost:8083
    predicates:
      - Path=/api/user/auth
      - Method=POST
    # БЕЗ фильтров! Это публичный endpoint
```

## JWT Token Structure

### Header
```json
{
  "alg": "HS512"
}
```

### Payload
```json
{
  "sub": "username",
  "userId": 1,
  "role": "USER",
  "exp": 1762365915,
  "iat": 1762362315
}
```

### Signature
```
HMACSHA512(
  base64UrlEncode(header) + "." +
  base64UrlEncode(payload),
  SECRET_KEY
)
```

## Примеры запросов

### 1. Авторизация (без токена)

```bash
curl -X POST http://localhost:8080/api/user/auth \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"admin123"}'

# Ответ:
{
  "token": "eyJhbGciOiJIUzUxMiJ9.eyJzdWIiOiJhZG1pbiIsInVzZXJJZCI6MSwicm9sZSI6IkFETUluIiwiZXhwIjoxNzYyMzY1OTE1LCJpYXQiOjE3NjIzNjIzMTV9...",
  "username": "admin",
  "role": "ADMIN"
}
```

### 2. Создание номера (требует ADMIN токен)

```bash
TOKEN="eyJhbGc..." # из шага 1

curl -X POST http://localhost:8080/api/rooms \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"hotelId":1,"number":"101"}'

# Если токен не ADMIN или отсутствует:
# 403 Forbidden
# 401 Unauthorized
```

## Обработка ошибок

| HTTP | Описание | Причина |
|------|---------|---------|
| 401 | Unauthorized | Токен отсутствует, невалиден или истёк |
| 403 | Forbidden | Роль не подходит (нужен ADMIN) |
| 404 | Not Found | Маршрут не найден |
| 500 | Internal Server Error | Backend сервис недоступен |

## Конфигурация

### application.yml

```yaml
server:
  port: 8080

spring:
  application:
    name: api-gateway
  cloud:
    gateway:
      routes: [...]

eureka:
  client:
    service-url:
      defaultZone: http://localhost:8761/eureka/
```

## Зависимости

```xml
<dependency>
  <groupId>org.springframework.cloud</groupId>
  <artifactId>spring-cloud-starter-gateway</artifactId>
</dependency>

<dependency>
  <groupId>io.jsonwebtoken</groupId>
  <artifactId>jjwt-api</artifactId>
  <version>0.11.5</version>
</dependency>

<dependency>
  <groupId>io.jsonwebtoken</groupId>
  <artifactId>jjwt-impl</artifactId>
  <version>0.11.5</version>
  <scope>runtime</scope>
</dependency>
```

## Логирование

### Включить DEBUG логи

```yaml
logging:
  level:
    org.springframework.cloud.gateway: DEBUG
    com.hotelbook.gateway: DEBUG
```

### Примеры логов

```
2025-11-05T22:38:52.123+03:00 INFO JwtAuthFilter - JWT validated - user: admin, role: ADMIN
2025-11-05T22:38:52.125+03:00 INFO AuthorizeAdmin - ADMIN access granted
2025-11-05T22:38:52.500+03:00 INFO RouteDefinitionRouteLocator - Route matched: hotel-create-room
```

## Troubleshooting

### 1. "401 Unauthorized" на всех запросах

**Проблема**: JWT токен не валидируется

**Решение**:
- Проверьте SECRET KEY совпадает в gateway и backend сервисах
- Проверьте размер KEY >= 512 бит
- Проверьте срок действия токена (exp)

### 2. "403 Forbidden" при POST /api/rooms с USER токеном

**Это нормально!** AuthorizeAdmin фильтр требует ADMIN роль.

**Решение**:
```bash
# Используйте ADMIN токен:
curl -X POST http://localhost:8080/api/user/auth \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"admin123"}'
```

### 3. Gateway возвращает 503 Service Unavailable

**Проблема**: Backend сервис недоступен

**Решение**:
```bash
# Проверьте статус сервисов:
curl http://localhost:8761  # Eureka dashboard
```

## Развёртывание

### Docker

```dockerfile
FROM openjdk:17-jdk-slim
WORKDIR /app
COPY target/api-gateway-1.0.0.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]
```

### Запуск

```bash
mvn clean install -DskipTests
mvn spring-boot:run
```

## Метрики производительности

- Время парсинга JWT: ~1-2 ms
- Время добавления headers: <1 ms
- Routing overhead: ~5-10 ms
- **Общий overhead Gateway**: ~10-15 ms на запрос
