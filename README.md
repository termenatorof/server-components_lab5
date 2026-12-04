# Expense Tracker — Microservices (Spring Boot + gRPC + JSON-RPC)

Мікросервісний бекенд для обліку витрат і категорій, реалізований на базі **Spring Boot 4.1.2**, **Java 21**, **PostgreSQL 16**, **gRPC** та **JSON-RPC 2.0**.

## Архітектура

| Сервіс | Порти | База даних | Основна відповідальність |
| :--- | :--- | :--- | :--- |
| `user-service` | `8081` (HTTP), `50051` (gRPC) | PostgreSQL (`user_db`, порт `5433`) | Реєстрація, Argon2-хешування, JWT-автентифікація, керування ролями, gRPC-сервер `AuthService` |
| `expense-service` | `8080` (HTTP + JSON-RPC) | PostgreSQL (`expense_db`, порт `5432`) | Персональні та глобальні категорії, записи витрат, валідація користувачів через gRPC |

## Технологічний стек

- **Мова та фреймворк:** Java 21, Spring Boot 4.1.2 (WebMVC, Data JPA, Validation, Security)
- **БД та міграції:** PostgreSQL 16, Hibernate 7, Flyway
- **Безпека:** JWT (`jjwt 0.12.6`), Argon2 (`bcprov-jdk18on`)
- **Міжсервісна взаємодія:** gRPC `1.68.1`, Protobuf `3.25.5` (`auth.proto`)
- **API-протоколи:** REST, JSON-RPC 2.0 (включно з batch-запитами), gRPC
- **Інфраструктура:** Docker, Docker Compose

##
  - Глобальні категорії (`user_id = NULL`) видимі всім користувачам; створення через `POST /category/global` (або `create_global_category` у `/rpc`) доступне лише користувачу з роллю `admin`.
  - Персональні категорії (`POST /category`) прив'язуються до `user_id` і доступні лише власнику.
  - `GET /category` повертає лише глобальні категорії; `GET /category?user_id=1` повертає глобальні + персональні категорії користувача `1`.
  - `POST /record` повертає `400 Bad Request` при спробі використати чужу персональну категорію.
  - `DELETE /category/{category_id}` видаляє категорію.

## Запуск через Docker Compose

```bash
docker compose up -d --build.