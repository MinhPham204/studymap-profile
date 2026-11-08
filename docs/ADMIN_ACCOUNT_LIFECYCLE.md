# Admin user directory and account lifecycle

This document describes the administrator API added for the admin P0 workflow. Admin routes require a Keycloak access token with the `ADMIN` realm role.

## User directory

`GET /profile/admin/users?page=0&size=10&email=...&role=TEACHER&status=ACTIVE` filters in Profile and returns the existing `PageResponse` envelope with `currentPage`, `totalPages`, `pageSize`, `totalElements`, and `data`. Pages are zero-based, page size is 1–100, and the stable order is `joinAt DESC, userId ASC`. The email query also matches username and first/last name. The response uses Keycloak `userId` as the public account identifier and includes role, actual status, and `joinAt`; it contains no password or token.

`GET /profile/admin/users/{userId}` returns one account by Keycloak user ID. `GET /profile/admin/users/{userId}/audit?page=0&size=10` returns paginated lifecycle records for that target.

## Deactivation

`PATCH /profile/admin/users/{userId}/deactivate` and the legacy-shaped `PATCH /profile/users/remove/{userId}` use the same protected operation. The path segment is a Keycloak user ID (not the Profile table primary key). The API rejects self-deactivation and deactivation of the last `ACTIVE` administrator. PostgreSQL advisory transaction locking serializes the last-admin check and update.

On success, Profile disables the Keycloak identity, sets the Profile status to `REMOVED`, records the actor/target/status transition, commits, and publishes `user-account-disabled` on Redis. The event body is the plain Keycloak user ID. Repeating an already completed deactivation returns the existing removed state without creating another success audit record. A failed Keycloak update is recorded in a separate transaction without storing exception text, credentials, or tokens.

## Immediate access revocation

The Gateway checks `sub` against the Profile internal status endpoint for each authenticated protected HTTP request; there is no active-status cache. Non-`ACTIVE` subjects are denied, unknown subjects are denied, and Profile timeouts fail closed. Explicit public and bootstrap endpoints remain exempt.

`GET /profile/internal/users/{userId}/status` is service-to-service only and requires `X-Internal-Api-Key`. Configure the same high-entropy `INTERNAL_API_KEY` for Gateway, Hocuspocus, and Notification Service, and `SECURITY_INTERNAL_API_KEY` for Profile. Do not expose this secret to either frontend. An empty key deliberately rejects all status checks.

Hocuspocus queries status during authentication, checks disabled-user state before handling document updates, and closes matching current sockets on the Redis event. On Redis subscriber reconnect it reconciles active socket owners against Profile. Notification SSE closes all emitters for the user on the same Redis event and revalidates connected users against Profile every 15 seconds, closing access when Pub/Sub misses an event or status lookup fails.

## Database

The new `admin_account_audit` table is managed by the existing Profile schema setup in development. For an existing database, review and apply `src/main/resources/db/postgres/migrations/V20261107_01__admin_account_audit.sql` through the controlled deployment process. The implementation does not run this migration against an attached/live database.

Account restoration and role changes are out of scope. A `REMOVED` account remains deactivated; no admin UI action re-enables it.
