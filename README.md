# SeatNova

SeatNova is a movie ticket booking platform built as a set of Spring Boot microservices. It handles movie catalog management, theatre/screen/show management, seat booking with distributed locking, and payments via Razorpay — all wired together through service discovery and asynchronous messaging.

## Architecture

The system is split into seven independently deployable Spring Boot services. Runtime configuration is served centrally, while the gateway and domain services register with Eureka:

| Service | Port | Responsibility |
|---|---|---|
| **config-server** | `8888` | Centralized non-secret configuration for all services |
| **eureka** | `9000` | Service registry / discovery server (Netflix Eureka) |
| **api-gateway** | `8080` | Unified public entry point and Eureka-based request routing |
| **Keycloak** | `8180` | OAuth 2.0/OpenID Connect identity provider |
| **movie-service** | `8081` | Movie catalog: create, update, search, and filter movies, genres, and languages |
| **theatre-service** | `8083` | Theatres, screens, seats, and shows |
| **booking-service** | `8082` | Seat reservation, seat locking, booking lifecycle |
| **payment-service** | `8085` | Payment orders, refunds, and Razorpay webhook handling |

### How the pieces fit together

- **Service discovery** — every service registers itself with **eureka** on startup and looks up peer services through it instead of hardcoded URLs.
- **Centralized configuration** — every service loads non-secret settings from **config-server**. Environment-backed values and secrets remain in each service's runtime environment.
- **API gateway** — public requests use `/api/{service-name}/...`; the gateway removes that prefix and load-balances the request to the matching Eureka service.
- **Authentication** — Keycloak authenticates users with OAuth 2.0 Authorization Code + PKCE (S256). The API gateway validates JWT signature, issuer, audience, and expiry before forwarding requests.
- **Booking flow** — `booking-service` validates the theatre/seat/show via `theatre-service` and the user via a (currently stubbed) `UserValidationService`, then places a short-lived hold on the requested seats in **Redis** (via a Lua script, `hold-seat.lua`) before persisting the booking.
- **Async messaging** — `booking-service` and `payment-service` communicate over **RabbitMQ**. Booking events (created/expired/confirmed/released) and payment events (succeeded/failed/refunded) are published and consumed asynchronously to keep booking and payment state in sync.
- **Payments** — `payment-service` creates orders and processes refunds through **Razorpay**, and exposes a webhook endpoint to receive asynchronous payment confirmations.
- **Persistence** — each domain service (movie, theatre, booking, payment) owns its own **PostgreSQL** schema.

## Tech stack

- **Java 21**, **Spring Boot 4.1.0** (Spring Cloud `2025.1.2`)
- Spring Web (MVC), Spring Data JPA, Spring WebFlux (`WebClient` for service-to-service calls)
- Spring Cloud Netflix **Eureka** (service discovery)
- **PostgreSQL** (primary datastore, one schema per service)
- **Redis** (seat holds / distributed locking in `booking-service`)
- **RabbitMQ** (event-driven communication between `booking-service` and `payment-service`)
- **Razorpay** (payment gateway integration in `payment-service`)
- **Lombok**, **Jakarta Validation**
- **Maven** (each service has its own `mvnw` wrapper)
- **Bruno** API client collections for manual API testing (`/bruno`)

## Project structure

```
seatnova/
├── config-server/      # Centralized Spring Cloud Config server
├── eureka/            # Service discovery server
├── api-gateway/        # Unified public API entry point
├── movie-service/      # Movie catalog service
├── theatre-service/     # Theatre, screen, and show management
├── booking-service/     # Seat booking and locking
├── payment-service/     # Payments and Razorpay integration
├── infra/               # Local infrastructure and Keycloak realm import
└── bruno/              # Bruno API collections for testing each service
```

Each service follows a standard layered Spring Boot layout: `controller` → `service` (interface + `impl`) → `repository` → `entity`, with request/response objects under `dto`.

## Prerequisites

- Java 21+
- Maven (or use the bundled `./mvnw` wrapper in each service)
- Docker with Docker Compose (for the local Keycloak instance)
- PostgreSQL instance (one schema per service)
- Redis instance (used by `booking-service`)
- RabbitMQ instance (used by `booking-service` and `payment-service`)
- A Razorpay account/API keys (for `payment-service`)

## Configuration

Each service keeps its environment-variable mappings in its local `application.properties` and loads non-secret settings from `config-server`. Typical variables you'll need to set:

**Common (api-gateway, movie-service, theatre-service, booking-service, payment-service)**
```
DB_URL=jdbc:postgresql://<host>:5432/<database>
DB_SCHEMA=<schema_name>
DB_USERNAME=<username>
DB_PASSWORD=<password>
EUREKA_DEFAULT_ZONE=http://localhost:9000/eureka
CONFIG_SERVER_URL=http://localhost:8888
```

**api-gateway (Keycloak)**
```
KEYCLOAK_ISSUER_URI=http://localhost:8180/realms/seatnova
KEYCLOAK_JWK_SET_URI=http://localhost:8180/realms/seatnova/protocol/openid-connect/certs
KEYCLOAK_AUDIENCE=seatnova-api
```

**booking-service and payment-service (RabbitMQ)**
```
RABBIT_MQ_HOST=<host>
RABBIT_MQ_PORT=<port>
RABBIT_MQ_USERNAME=<username>
RABBIT_MQ_PASSWORD=<password>
RABBIT_MQ_VHOST=<vhost>
```

**booking-service (Redis)**
```
REDIS_HOST=<host>
REDIS_PORT=<port>
REDIS_USERNAME=<username>
REDIS_PASSWORD=<password>
```

**payment-service (Razorpay)**
```
RAZORPAY_KEY_ID=<key_id>
RAZORPAY_KEY_SECRET=<key_secret>
RAZORPAY_WEBHOOK_SECRET=<webhook_secret>
```

`theatre-service` and `payment-service` support loading these from a local `.env` file (see `theatre-service/.env.example` for the expected format); `theatre-service` and `payment-service` set `spring.config.import=optional:file:.env[.properties]` so a `.env` file dropped in the service root is picked up automatically.

## Running locally

Start Keycloak first. The development configuration imports the `seatnova` realm, the
`seatnova-web` public client with mandatory PKCE S256, the `seatnova-api` audience,
and the `user`, `admin`, and `theatre` realm roles.

```bash
cd infra
docker compose up -d keycloak
```

The local admin console is `http://localhost:8180/admin` and uses `admin` / `admin`
by default. Override `KEYCLOAK_ADMIN_USERNAME` and `KEYCLOAK_ADMIN_PASSWORD` before
starting Compose if needed. These defaults are for local development only.

Then start services in this order. The Config Server can start before Eureka; it will register once Eureka becomes available:

```bash
# 1. Start the configuration server
cd config-server && mvn spring-boot:run

# 2. Start the discovery server
cd eureka && ./mvnw spring-boot:run

# 3. Start the domain services (in any order, once eureka is up)
cd api-gateway && mvn spring-boot:run
cd movie-service && ./mvnw spring-boot:run
cd theatre-service && ./mvnw spring-boot:run
cd booking-service && ./mvnw spring-boot:run
cd payment-service && ./mvnw spring-boot:run
```

Each service needs its environment variables set (see [Configuration](#configuration)) before starting. Configuration can be inspected at `http://localhost:8888/{service-name}/default`. Once `eureka` is running, you can view registered services, including `config-server` and `api-gateway`, at `http://localhost:9000`.

### Authentication flow

Configure the browser application with:

- Issuer: `http://localhost:8180/realms/seatnova`
- Client ID: `seatnova-web`
- Flow: Authorization Code
- PKCE method: `S256`
- Redirect URI: `http://localhost:3000/*`

Send the resulting access token as `Authorization: Bearer <token>` to the gateway.
All gateway routes require a valid token except
`POST /api/payment-service/payments/webhook`, which remains public because Razorpay
authenticates it using the `X-Razorpay-Signature` header. Realm roles are converted
to Spring authorities (`user` becomes `ROLE_USER`, for example), ready for later
route-level authorization rules; this setup does not enforce role-specific routes yet.

## API overview

Public clients should call the gateway on port `8080`. The gateway URL keeps the target Eureka service explicit:

- `GET /api/movie-service/movies`
- `GET /api/theatre-service/api/v1/shows`
- `POST /api/booking-service/bookings`
- `POST /api/payment-service/payments/order`

The controller paths below are appended after `/api/{service-name}`.

### movie-service (`/movies`)
- `POST /movies` — create a movie
- `GET /movies` — list movies (filter by `status`, `language`, `genre`)
- `GET /movies/{id}` — get a movie
- `GET /movies/search?title=` — search movies by title
- `PUT /movies/{id}` — update a movie
- `PATCH /movies/{id}/status?status=` — update movie status
- `DELETE /movies/{id}` — delete a movie

### theatre-service
- `POST/GET/PUT/DELETE /api/v1/theatres` — theatre CRUD
- `POST /api/v1/screens`, `GET /api/v1/screens/{id}` — screen management
- `POST /api/v1/screens/{screenId}/seats`, `GET /api/v1/screens/{screenId}/seats` — seat management
- `GET /api/v1/screens/{seatId}/validate` — validate a seat
- `POST /api/v1/shows`, `GET /api/v1/shows`, `GET /api/v1/shows/{id}` — show management
- `GET /api/v1/shows/movie/{movieId}`, `GET /api/v1/shows/city/{city}` — filtered show lookups
- `GET /api/v1/shows/{id}/validate`, `PUT /api/v1/shows/{id}/cancel` — show validation / cancellation

### booking-service (`/bookings`)
- `POST /bookings` — reserve seats for a show
- `GET /bookings/{id}` — get a booking
- `GET /bookings/user/{userId}` — get a user's bookings
- `PATCH /bookings/{id}` — cancel a booking

### payment-service (`/payments`)
- `POST /payments/order` — create a payment order
- `GET /payments/{bookingId}` — get payment status for a booking
- `POST /payments/refund` — issue a refund
- `POST /payments/webhook` — Razorpay webhook receiver (verifies `X-Razorpay-Signature`)

Full request/response examples for every endpoint are available as ready-to-run [Bruno](https://www.usebruno.com/) collections under `/bruno`.

## Testing

Each service ships with its own Spring Boot test scaffold and can be run independently:

```bash
cd <service-name> && ./mvnw test
```

## License

This project is licensed under the MIT License — see [LICENSE](./LICENSE) for details.
