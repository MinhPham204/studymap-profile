# Profile Service

StudyMap's Profile service manages application profiles, invitation-based onboarding, Keycloak user administration, profile lookup, and related integrations.

HTTP: **8082**, context path **`/profile`**. gRPC: **9082**. This README was checked against the current workspace source on 2026-11-07.

## Stack and data ownership

- Java 21, Spring Boot 3.5.4, Maven wrapper, Spring Data JPA/Hibernate, OpenFeign, gRPC, Spring Security, Redis, JavaMailSender, MapStruct, and SpringDoc.
- PostgreSQL database **`profile-db`** in **`memap-postgres`** (`pgvector/pgvector:pg17`). Host port **5433** maps to PostgreSQL port **5432**.
- Profile owns **`public.users`** and **`public.invitation`**. Keycloak owns login identities/passwords; local Profile rows reference identities through `User.userId`.
- Roadmap AI shares `profile-db`, using schema `ai` plus `public.spring_ai_chat_memory`. Those AI tables are not owned or defined by Profile's SQL baseline.
- Redis supports client-token/profile caches and notification stream publishing. The configured cache manager uses a default TTL of 10 minutes, `client_token` 50 minutes, and `user_data` 30 minutes.

The current service uses PostgreSQL, not MySQL or MongoDB. `User.password` is `@Transient`; it is not a stored password column. Entity IDs are generated UUID strings, and entity timestamps use `LocalDateTime`. Current entity enums use ordinal persistence rather than universally storing enum names.

## Application profiles

| File / mechanism | Responsibility |
| --- | --- |
| [application.yaml](src/main/resources/application.yaml) | Shared server/gRPC settings, `.env` import, PostgreSQL connection, Actuator/Admin, cookie properties, Payment URL, and OpenAPI defaults |
| [application-dev.yaml](src/main/resources/application-dev.yaml) | Keycloak admin-client settings, Hikari pool, Redis/cache settings, Hibernate `ddl-auto: update`, Gmail SMTP, multipart limits, and file-client URL |
| Maven `dev` profile | Active by default in `pom.xml`; sets the filtered `spring.profiles.active` value to `dev` |
| Dockerfile | Builds with `mvn clean package -Pdev -DskipTests` |

The dev file supplements the shared file; it inherits the datasource URL/credentials. It also overrides OpenAPI labels with stale Roadmap wording in the current YAML, so those generated labels do not indicate a different running service.

The `.env` import is relative to the process working directory. Start Maven from the Profile source directory. A runtime profile can also be overridden explicitly; the Maven profile and Spring runtime profile are distinct mechanisms.

## API reference

Direct host/root-stack base URL: `http://localhost:8082/profile`. Gateway base: `http://localhost:8090/profile`. Paths below are relative to that base.

| Method | Path | Access / behavior |
| --- | --- | --- |
| POST | `/users/register` | Currently blocked with `@PreAuthorize("denyAll()")`; not an available public signup flow |
| GET | `/users/my-profile` | TEACHER, STUDENT, or ADMIN; current profile |
| PUT | `/users` | TEACHER, STUDENT, or ADMIN; update current profile |
| PATCH | `/users/remove/{userId}` | ADMIN; disable Keycloak identity and mark local user REMOVED; `userId` is the Keycloak ID and follows lifecycle protections/audit |
| POST | `/users/change-password` | TEACHER, STUDENT, or ADMIN; change password through Keycloak |
| POST | `/users/forgot-password` | Public; request Keycloak password-reset email |
| POST | `/users/update-avatar` | Authenticated; multipart field `file`, delegated through `FileRepository` |
| GET | `/users` | Authenticated; search by email/role or look up by Keycloak `userId` |
| POST | `/users/bulk` | Authenticated; request `{"userIds":["keycloak-user-id"]}` |
| POST | `/invitations` | ADMIN; create invitation |
| GET | `/invitations` | ADMIN; list/filter invitations |
| PATCH | `/invitations/{id}/revoke` | ADMIN; revoke a pending invitation |
| POST | `/invitations/{id}/resend` | ADMIN; resend invitation |
| GET | `/invitations/validate` | Public; query parameter `token` |
| POST | `/invitations/accept` | Public; accept token and set account details/password |
| POST | `/invitations/accept-oauth` | Authenticated; accept token for the matching invited Keycloak identity |
| POST | `/email/test` | Public in the current service filter; sends a test email to a hardcoded recipient |

Admin directory and lifecycle routes are separate from the legacy user-search response:

| Method | Path | Access / behavior |
| --- | --- | --- |
| GET | `/admin/users?page=0&size=10&email=&role=&status=` | ADMIN; server paging/filtering; `size` 1–100; returns actual role/status/join date |
| GET | `/admin/users/{userId}` | ADMIN; detail by Keycloak user ID |
| PATCH | `/admin/users/{userId}/deactivate` | ADMIN; refuses self-disable and disabling the last active admin; disables current sessions at Gateway/Realtime |
| GET | `/admin/users/{userId}/audit?page=0&size=10` | ADMIN; paginated append-only account lifecycle history |
| GET | `/admin/operations/metrics` | ADMIN; persisted user/invitation totals and email-delivery error count with `asOf` |
| GET | `/admin/operations/metrics/failed-email-deliveries?page=0&size=20` | ADMIN; paginated retry metadata and safe error codes (no recipient or raw exception) |
| GET | `/admin/operations/audit?actor=&targetType=&target=&action=&outcome=&from=&to=&page=0&size=20` | ADMIN; idempotent cross-service audit projection with safe before/after fields |
| GET | `/internal/users/{userId}/status` | Trusted services only; requires `X-Internal-Api-Key`; never expose key to clients |

See [Admin account lifecycle contract](docs/ADMIN_ACCOUNT_LIFECYCLE.md) for the gateway/realtime contract, environment key names, and the controlled migration for `admin_account_audit`.

The unified audit projection is stored in `public.admin_audit_events`. Apply [V20261107_02](src/main/resources/db/postgres/migrations/V20261107_02__admin_audit_projection.sql) during a controlled database deployment; it idempotently seeds existing P0 account audit rows. New service-owned events arrive through the durable `profile-admin-audit-events` RabbitMQ queue and are deduplicated by `event_id`.

Với PostgreSQL đã có dữ liệu, áp dụng [V20261129_01](src/main/resources/db/postgres/migrations/V20261129_01__subscription_email_deliveries.sql) trước khi khởi động tác vụ gửi lại email hết hạn gói. Migration tạo bảng và index nếu chưa có. Schema khởi tạo mới đã bao gồm cả hai.

User search defaults to `page=0`, `size=10`, `role=TEACHER`, with optional `email` / `userId`. Invitation listing defaults to page 0 / size 10 and supports `status` / `email` filters. Responses normally use `ApiResponse<T>` with success code `1000` and payload field **`result`**; paginated application responses use `PageResponse<T>`, whose item list is `data`.

Update-profile request fields are `firstName`, `lastName`, `gender`, and optional `avatarUrl`. The endpoint updates the local application row; reading the current profile also synchronizes selected values from JWT claims, so token-backed names/role/email can subsequently replace local values.

## Identity and onboarding behavior

### Existing and missing profiles

Keycloak login does not imply a matching `public.users` row already exists. Current-user operations find a row by the authenticated Keycloak subject, then synchronize relevant token claims.

- An ADMIN without a local row can be provisioned from JWT claims.
- A missing TEACHER/STUDENT profile requires a matching pending invitation, checked by invited user ID or email, with the expected role and a valid expiry. The service creates the local profile and marks the invitation accepted.
- Profiles are not imported wholesale from Keycloak on application startup.

For StudyMap's local realm, the root `keycloak/seed-dev-profiles.ps1` script explicitly adds matching profiles for `student.dev`, `teacher.dev`, and `admin.dev`. This is separate from the Keycloak realm import.

### Invitation lifecycle

1. An ADMIN creates an invitation with email and role TEACHER or STUDENT. ADMIN is not an invitable role.
2. The service provisions a Keycloak identity/realm role, generates an invitation token, stores its SHA-256 hash, and saves a pending invitation expiring in 24 hours.
3. It sends an invitation email through this service's JavaMailSender configuration. The invitation URL is currently hardcoded to `https://roadmap.memap.id.vn/invite?token=...`; it does not automatically become a localhost URL.
4. Password acceptance validates the token, updates the invited identity, sets its password, creates the local Profile row if absent, and marks acceptance.
5. OAuth acceptance requires the authenticated subject to match the invited identity. A configured external identity provider is separate from this endpoint; the local realm import alone does not establish Google SSO.

Create request:

```json
{"email":"student@example.test","role":"STUDENT"}
```

Password acceptance requires `token`, `username` (5–50 characters), `password`, `firstName`, `lastName`, and `gender`. Password validation requires at least 8 characters with uppercase, lowercase, a digit, and a supported special character. OAuth acceptance requires `token`, with optional names/gender.

The invitation methods use local JPA transactions, but Keycloak changes and SMTP delivery are external effects; a database transaction does not make all three systems atomic.

### Passwords, tokens, and access control

- Change-password calls the Keycloak admin reset-password API for the current subject.
- Forgot-password requests Keycloak's `UPDATE_PASSWORD` action email. **Keycloak SMTP** must be configured for that flow; Profile's SMTP configuration serves invitation/test emails instead.
- Profile uses `TrustedGatewayJwtDecoder`, which parses JWT claims without independently verifying signature, issuer, or expiry. External requests rely on Gateway's validation.
- Role authorities come from Keycloak `realm_access.roles` and are used as `ADMIN`, `TEACHER`, `STUDENT`, without a `ROLE_` prefix.
- `KEYCLOAK_IDP_URL` and client credentials configure outgoing Keycloak calls. Profile does not currently read `KEYCLOAK_ISSUER_URI` / `KEYCLOAK_JWK_SET_URI` for its decoder.
- Cookie utilities/properties and Redis blacklist helpers exist, but the current controller set has no login/refresh/logout endpoints wiring them into a complete cookie authentication flow. Current frontend login is handled by Keycloak's adapter.

## Integration behavior and current limits

| Integration | Current behavior |
| --- | --- |
| Keycloak | OpenFeign admin/token calls using `KEYCLOAK_IDP_URL`, realm, and confidential client credentials; the client requires suitable realm-admin permissions |
| Redis notifications | The legacy `UserService.register` path publishes `PROFILE_WELCOME` to `notification_stream` with publisher fields `template_key`, `origin_service`, `receiver_user_id`, references, and JSON metadata |
| Password/profile notifications | Current change-password/forgot-password/update-profile implementations do not publish notification events; invitation publishing is commented out |
| Payment provisioning | The legacy register method makes a best-effort POST to `/api/v1/subscriptions/provision-free`, logging and continuing on failure. That route is absent from the current Payment controller set. Invitation/JWT provisioning does not call this legacy register method. |
| Avatar upload | `FILE_SERVICE_URL` + `/media/upload` through `FileRepository`. Current Storage exposes `/file/upload` under `/storage`, so setting its base URL alone does not make these paths compatible. |
| Redis caches | `UserCacheService` caches user lookup and provides eviction used by updates/removal/provisioning. `TokenExchangeService` caches client tokens. |

These are the current source contracts; the README does not imply that mismatched integrations have been repaired.

### gRPC

[profile_lookup.proto](src/main/proto/profile/profile_lookup.proto) defines `ProfileLookupService` with `GetUserProfile`, `GetUserProfiles`, and `GetUserByEmail`. Lookups query local PostgreSQL rows, returning display name/email/avatar/role. Single lookups use `found=false` for a missing record; batch lookup returns a map of found profiles.

The server listens on 9082 with gRPC transport security disabled by current configuration. StudyMap root Compose does not publish 9082 to the host; containers can use `profile-service:9082`. The standalone Profile Compose file publishes it.

## Configuration reference

| Variable | Default / requirement | Meaning |
| --- | --- | --- |
| `POSTGRES_DATASOURCE_URL` | `jdbc:postgresql://localhost:5433/profile-db` | Host-run JDBC URL |
| `POSTGRES_USERNAME` | `profile_user` | Database user |
| `POSTGRES_PASSWORD` | Required | Database password |
| `KEYCLOAK_IDP_URL` | `http://localhost:8080` in dev | Outgoing Keycloak base |
| `KEYCLOAK_REALM` | `tech_map` | Realm |
| `KEYCLOAK_CLIENT_ID` | Required in dev | Confidential admin/service-account client |
| `KEYCLOAK_CLIENT_SECRET` | Required in dev | Client secret |
| `REDIS_HOST` | `localhost` in dev | Redis host |
| `REDIS_PORT` | `6379` in dev | Override to `6382` when running on host against StudyMap Redis |
| `EMAIL` | Required placeholder in dev | Gmail SMTP username |
| `EMAIL_PASSWORD` | Required placeholder in dev | SMTP credential |
| `FILE_SERVICE_URL` | Required placeholder in dev | Avatar client's base URL; see current path mismatch above |
| `PAYMENT_SERVICE_URL` | `http://localhost:8087/payment` | Payment client base |
| `GATEWAY_URL` | `http://localhost:8090` | OpenAPI advertised server base |
| `SPRING_BOOT_ADMIN_URL` | `http://localhost:8095` | Admin registration |
| `PROFILE_SERVICE_URL` | `http://localhost:8082/profile` | Advertised instance URL |

The dev SMTP host/port are `smtp.gmail.com:587` with STARTTLS; `MAIL_HOST`, `MAIL_USERNAME`, and `MAIL_PASSWORD` are not the variable names read by this dev YAML. `STORAGE_SERVICE_URL` is not the avatar client's configuration variable.

For a host-run service against StudyMap infrastructure, set the JDBC URL above, `REDIS_HOST=localhost`, `REDIS_PORT=6382`, `KEYCLOAK_IDP_URL=http://localhost:8080`, realm `tech_map`, and appropriate client/mail/file settings. Keep database credentials consistent with the actual PostgreSQL instance.

For container deployment, use `memap-postgres:5432`, `redis:6379`, and `http://keycloak:8080`. Root Compose's dev override sets the Keycloak client/realm for the imported local realm. Root `.env` supplies PostgreSQL Compose interpolation separately from the service's runtime `env_file`.

## Run locally

### StudyMap stack

From **StudyMap root**, with environment files and initial infrastructure setup prepared according to the [StudyMap README](https://github.com/MinhPham204/studymap-platform#readme):

```powershell
docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d --build profile-service
docker compose -f docker-compose.yml -f docker-compose.dev.yml logs --tail 100 profile-service
```

After Profile is healthy and its tables exist, seed local demo profiles if needed:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File keycloak/seed-dev-profiles.ps1
```

Local Keycloak application accounts `student.dev`, `teacher.dev`, and `admin.dev` use `DevPassword123!` in the imported development realm. Keycloak identities and application profiles persist separately.

### Maven on the host

Use Java 21, PostgreSQL, Redis, and Keycloak. Configure this service's `.env` with host-reachable addresses and required settings, then run from **profile-service**:

```powershell
./mvnw.cmd -Pdev spring-boot:run
```

On Unix use `./mvnw -Pdev spring-boot:run`. The dev Hibernate setting creates/updates tables in the existing database; it does not create the PostgreSQL database itself.

### Service-specific Compose files

- [docker-compose.db.yml](docker-compose.db.yml) provisions `memap-postgres` / database `profile-db`, publishing `127.0.0.1:5433`. It has its own named volume when used under a different Compose project.
- [docker-compose.yml](docker-compose.yml) includes that database and Profile, joining external network `studymap_memap-network`. It expects Redis/Keycloak to be available separately and loads their settings from `.env`/explicit overrides.
- **Standalone Profile publishes host port 8084 -> 8082**, plus gRPC 9082. Its host HTTP base is `http://localhost:8084/profile`; StudyMap root publishes HTTP 8082 instead.
- Choose one deployment owner for the fixed container names `memap-postgres` and `profile-service`; starting root and standalone deployments together can conflict.

The older [PostgreSQL setup notes](docs/postgresql-local-setup.md) still mention `profile_service`; the current database name is `profile-db`. Use the current Compose/YAML values above.

## Database definition

[profile-db.sql](src/main/resources/db/postgres/profile-db.sql) is a readable baseline for Profile's `users` and `invitation` tables, constraints, and indexes. It is not a data backup or the full shared AI schema.

The database must already exist before executing the baseline. It targets empty objects, runs in a transaction, and is not an incremental migration for existing tables. Spring Boot does not automatically execute it. The dev application currently uses Hibernate `ddl-auto: update`; no Flyway migration pipeline is configured.

Changing `POSTGRES_DB` or the JDBC URL does not rename/migrate an existing database. The original `profile_service` database in this workspace was renamed to `profile-db` with its existing data preserved; a fresh volume follows Compose's configured name.

## API docs, health, and tests

- [Health](http://localhost:8082/profile/actuator/health)
- [Swagger UI](http://localhost:8082/profile/swagger-ui.html)
- [OpenAPI JSON](http://localhost:8082/profile/api-docs)
- [Gateway Swagger UI](http://localhost:8090/swagger-ui.html)

Swagger advertises `${GATEWAY_URL}/profile`. Set `GATEWAY_URL=http://localhost:8082` for direct host calls, or use port 8084 for standalone Compose. The current OpenAPI group name still contains `roadmap-service-docs`.

From the service directory (Windows; use `./mvnw` on Unix):

```powershell
./mvnw.cmd -Dtest=UserServicePaymentProvisionTest test
./mvnw.cmd test
./mvnw.cmd -Pdev package -DskipTests
```

Current tests include Mockito service tests (`UserServicePaymentProvisionTest`, `UserServiceNotificationStreamTest`) and Spring context/controller tests. The latter activate `test`, but this repository has no `application-test.yaml`/test infrastructure bootstrap; they require configuration beyond assuming the dev profile loads automatically. Some tests retain older behavior assumptions, including password notifications and a `/test/{message}` controller that is absent from current source. Their presence does not establish that those features exist or that the full suite passes.

See [ErrorCode.java](src/main/java/com/techmap/profileservice/exception/ErrorCode.java) for mappings. For example, `USER_NOT_FOUND` is 2006 / HTTP 400, and invitation errors occupy 2017–2024; do not infer HTTP status from the numeric application code.

## StudyMap submodule updates

The [notification workflow](.github/workflows/notify-studymap.yml) runs on pushes to `main` or manually. With `STUDYMAP_DISPATCH_TOKEN`, it sends `profile-service-main-updated` to StudyMap; without the secret it warns and skips sending.

StudyMap's updater resolves Profile `main`, updates its gitlink on StudyMap's default branch, and supports scheduled checks every 15 minutes or manual runs. Publish the sender and updater/helper on their corresponding branches to activate them. [Profile main](https://github.com/MinhPham204/studymap-profile/tree/main) opens the branch directly; the StudyMap submodule entry opens the recorded commit.
