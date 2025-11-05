# Eureka Server - Документация

## Описание

Eureka Server — сервер регистрации и динамического обнаружения микросервисов (Service Discovery). 
Позволяет всем микросервисам регистрироваться и находить друг друга без жёсткой привязки к портам/хостам.

## Порт

**8761**

## Архитектура

```
┌─────────────────────────────────┐
│      Eureka Server              │
│      (Service Registry)         │
│                                 │
│  API Gateway      (8080)        │
│    ├─ status: UP                │
│    └─ instances: 1              │
│                                 │
│  Booking Service  (8083)        │
│    ├─ status: UP                │
│    └─ instances: 1              │
│                                 │
│  Hotel Service    (8082)        │
│    ├─ status: UP                │
│    └─ instances: 1              │
└─────────────────────────────────┘

Каждый сервис:
1. Регистрируется в Eureka при запуске
2. Отправляет heartbeat каждые 30 сек
3. Получает информацию о других сервисах
4. Может обнаруживать сервисы по имени (вместо hardcoded URLs)
```

## URL

**Dashboard**: http://localhost:8761

## Компоненты

### Eureka Server Application

```java
@SpringBootApplication
@EnableEurekaServer
public class EurekaServerApplication {
    public static void main(String[] args) {
        SpringApplication.run(EurekaServerApplication.class, args);
    }
}
```

## Конфигурация

### application.yml

```yaml
server:
  port: 8761

spring:
  application:
    name: eureka-server

eureka:
  instance:
    hostname: localhost
  
  client:
    # Eureka Server сам себя НЕ регистрирует!
    register-with-eureka: false
    fetch-registry: false
    service-url:
      defaultZone: http://localhost:8761/eureka/
  
  server:
    # Отключить периодическую очистку мёртвых инстансов (для разработки)
    enable-self-preservation: false
    eviction-interval-timer-in-ms: 5000
```

## Регистрация сервисов

Каждый микросервис должен иметь в `pom.xml`:

```xml
<dependency>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-starter-netflix-eureka-client</artifactId>
</dependency>
```

И в `application.yml`:

```yaml
eureka:
  client:
    service-url:
      defaultZone: http://localhost:8761/eureka/
    register-with-eureka: true
    fetch-registry: true
  
  instance:
    prefer-ip-address: true
    instance-id: ${spring.application.name}:${server.port}
```

## Процесс регистрации

```
Микросервис (API Gateway, Booking Service, Hotel Service)
         │
         ├─→ Инициализация Spring Boot
         ├─→ Eureka Client активируется
         ├─→ POST /eureka/apps/{APP_NAME}
         │   с инстансом информацией
         │
         └─→ Eureka Server
             ├─ Регистрирует инстанс
             ├─ Запускает health check (каждые 30 сек)
             └─ Публикует инстанс в реестре
```

## Health Check

Каждый сервис отправляет heartbeat каждые 30 секунд:

```
2025-11-05T22:38:52.100+03:00 INFO - DiscoveryClient: Sending heartbeat to Eureka
2025-11-05T22:38:52.150+03:00 INFO - DiscoveryClient: Heartbeat status: 204 (OK)
```

Если heartbeat не пришёл 3 раза подряд (90 сек), инстанс отмечается как **OUT_OF_SERVICE**.

## REST API Eureka

### 1. Получить все инстансы

```bash
curl http://localhost:8761/eureka/apps

# Ответ (XML):
<applications>
  <application>
    <name>API-GATEWAY</name>
    <instance>
      <instanceId>api-gateway:8080</instanceId>
      <hostName>localhost</hostName>
      <ipAddr>127.0.0.1</ipAddr>
      <port enabled="true">8080</port>
      <status>UP</status>
    </instance>
  </application>
  
  <application>
    <name>BOOKING-SERVICE</name>
    <instance>
      <instanceId>booking-service:8083</instanceId>
      <status>UP</status>
    </instance>
  </application>
  
  <application>
    <name>HOTEL-SERVICE</name>
    <instance>
      <instanceId>hotel-service:8082</instanceId>
      <status>UP</status>
    </instance>
  </application>
</applications>
```

### 2. Получить инстансы конкретного приложения

```bash
curl http://localhost:8761/eureka/apps/BOOKING-SERVICE
```

### 3. Получить информацию о инстансе

```bash
curl http://localhost:8761/eureka/apps/BOOKING-SERVICE/booking-service:8083
```

## Dashboard

**URL**: http://localhost:8761

### Скрин Dashboard

```
┌─────────────────────────────────────────────────┐
│ Eureka Server (Running)                         │
│                                                 │
│ System Status                                   │
│ ├─ Environment: test                            │
│ ├─ Data center: MyOwn                           │
│ ├─ Current time: ...                            │
│ └─ Uptime: ...                                  │
│                                                 │
│ General Info                                    │
│ ├─ registered-replicas: []                      │
│ ├─ available-replicas: []                       │
│ ├─ unavailable-replicas: []                     │
│ └─ ...                                          │
│                                                 │
│ Instances currently registered with Eureka:    │
│                                                 │
│ API-GATEWAY                         Instances  │
│   api-gateway:8080           UP (1)             │
│                                                 │
│ BOOKING-SERVICE                     Instances  │
│   booking-service:8083       UP (1)             │
│                                                 │
│ HOTEL-SERVICE                       Instances  │
│   hotel-service:8082         UP (1)             │
└─────────────────────────────────────────────────┘
```

## Использование в Code (Service Discovery)

### Feign Client с Eureka

Вместо жёсткого URL:

```java
// ❌ Плохо - hardcoded URL
@FeignClient(
  name = "hotel-service",
  url = "http://localhost:8082"  // Бах! Если порт изменится, всё сломается
)
public interface HotelServiceClient {
    ...
}
```

Используем имя сервиса:

```java
// ✅ Хорошо - использует Eureka
@FeignClient(name = "hotel-service")  // Eureka найдёт инстанс автоматически
public interface HotelServiceClient {
    ...
}
```

Eureka **автоматически** найдёт HOTEL-SERVICE в реестре и перенаправит запрос на правильный адрес!

### RestTemplate с Eureka

```java
@Bean
public RestTemplate restTemplate(RestTemplateBuilder builder) {
    return builder.build();
}

// В Service:
@Autowired
private RestTemplate restTemplate;

// Использование:
String response = restTemplate.getForObject(
    "http://hotel-service/api/rooms",  // Eureka подставит реальный адрес
    String.class
);
```

## Масштабирование

### Запуск нескольких инстансов одного сервиса

```bash
# Инстанс 1
java -jar booking-service-1.0.0.jar --server.port=8083

# Инстанс 2 (в другом терминале)
java -jar booking-service-1.0.0.jar --server.port=8084

# Eureka Dashboard покажет:
# BOOKING-SERVICE
#   ├─ booking-service:8083  UP
#   └─ booking-service:8084  UP
```

Eureka будет **load-balance** запросы между инстансами!

## Обработка ошибок

### 1. Сервис не регистрируется в Eureka

**Проблема**: В логах видно, что сервис запустился, но на Dashboard его нет

**Решение**:
- Проверьте `eureka.client.register-with-eureka=true` в `application.yml`
- Проверьте `eureka.client.service-url.defaultZone=http://localhost:8761/eureka/`
- Убедитесь Eureka Server запущен и доступен

### 2. "UnknownHostException: eureka-server"

**Проблема**: Сервис не может найти Eureka Server

**Решение**:
```bash
# Проверьте что Eureka доступен
curl http://localhost:8761/eureka/apps
```

### 3. Status: DOWN

**Проблема**: На Dashboard сервис показывается как DOWN

**Причина**: 
- Сервис не отправляет heartbeat
- Health check фейлится
- Сервис перегруженный

**Решение**:
```yaml
# Увеличьте таймауты в application.yml
eureka:
  client:
    eureka-server-read-timeout-seconds: 10
    eureka-server-connect-timeout-seconds: 5
```

### 4. Инстанс внезапно исчезает

**Проблема**: На Dashboard был UP, потом исчез

**Причина**: 
- Сервис не отправил 3 heartbeat подряд (90 сек)
- Сервис был перезагружен
- Eureka отключил self-preservation mode

**Решение**:
```yaml
eureka:
  server:
    enable-self-preservation: true  # Включить самосохранение
```

## Производство (High Availability)

### Кластер Eureka

Для надёжности используйте несколько Eureka серверов:

```yaml
# Eureka Server 1 (8761)
eureka:
  instance:
    hostname: eureka1.example.com
  client:
    service-url:
      defaultZone: http://eureka2.example.com:8761/eureka/,http://eureka3.example.com:8761/eureka/
  register-with-eureka: true

# Eureka Server 2 (8761)
eureka:
  instance:
    hostname: eureka2.example.com
  client:
    service-url:
      defaultZone: http://eureka1.example.com:8761/eureka/,http://eureka3.example.com:8761/eureka/
```

## Логирование

### Включить DEBUG

```yaml
logging:
  level:
    com.netflix.eureka: DEBUG
    com.netflix.discovery: DEBUG
```

### Примеры логов

```
2025-11-05T22:38:52.100+03:00 INFO - Starting Eureka Server
2025-11-05T22:38:52.500+03:00 INFO - Eureka server is running at http://localhost:8761/eureka/

2025-11-05T22:38:53.200+03:00 INFO - DiscoveryClient: Registering service BOOKING-SERVICE
2025-11-05T22:38:53.250+03:00 INFO - DiscoveryClient: Registered service BOOKING-SERVICE
2025-11-05T22:38:53.300+03:00 INFO - Eureka Server received instance registration from booking-service:8083
```

## Зависимости

```xml
<dependency>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-starter-netflix-eureka-server</artifactId>
</dependency>

<!-- Для клиентов -->
<dependency>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-starter-netflix-eureka-client</artifactId>
</dependency>
```

## Запуск

```bash
cd eureka-server
mvn clean install -DskipTests
mvn spring-boot:run

# Или
java -jar target/eureka-server-1.0.0.jar
```

## Проверка

```bash
# Проверить что Eureka запущен
curl http://localhost:8761/eureka/apps | head -20

# Должно быть:
# <applications>
#   <versions__delta>1</versions__delta>
#   <apps__hashcode>UP_1_</apps__hashcode>
# </applications>
```

## Performance

- Регистрация нового инстанса: ~500-1000 ms
- Heartbeat: ~50-100 ms
- Service lookup: ~10-50 ms
- Dashboard load: ~200-500 ms
- Реакция на отключение сервиса: ~30-90 сек (зависит от heartbeat интервала)
