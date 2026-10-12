# PostgreSQL local setup

The service uses PostgreSQL 17, the `users` and `invitation` tables, and Hibernate
`ddl-auto: update` in the `dev` profile. No data migration is needed for a new DB.

Set these variables in `profile-service/.env` (keep the other service variables):

```dotenv
SPRING_PROFILES_ACTIVE=dev
POSTGRES_DATASOURCE_URL=jdbc:postgresql://localhost:5433/profile_service
POSTGRES_USERNAME=profile_user
POSTGRES_PASSWORD=replace_with_a_local_password
```

Run these commands from the repository root with Docker Desktop running:

```powershell
docker compose --env-file profile-service/.env -f profile-service/docker-compose.db.yml up -d --wait
docker compose --env-file profile-service/.env -f profile-service/docker-compose.db.yml ps
docker compose --env-file profile-service/.env -f profile-service/docker-compose.db.yml exec profile-db psql -U profile_user -d profile_service -c "\dt"
```

Connection from an IDE/database client: `localhost:5433`, database
`profile_service`, username/password from `.env`. The tables are created when
the application starts, not when the database container starts.

## Run the application on the host

Use JDK 21. Configure the IDE to load `.env`, or export its variables to the
process environment before running `profile-service/mvnw.cmd spring-boot:run`.
Spring Boot does not automatically load this `.env` file. Redis, Keycloak, mail,
and the other configured service settings are still required as before.

## Run the application in Docker

For the full repository Compose stack:

```powershell
docker compose --env-file profile-service/.env up -d --build profile-service
```

For the service's own Compose file, first ensure the existing external network
`memap-shared-network` exists, and that the other configured services are reachable:

```powershell
docker network create memap-shared-network
docker compose --env-file profile-service/.env -f profile-service/docker-compose.yml up -d --build
```

Both application Compose configurations override the JDBC URL with
`jdbc:postgresql://profile-db:5432/profile_service` and wait for a healthy DB.
Always pass `--env-file profile-service/.env` so Compose interpolation uses the
same database credentials as the application. Root Compose may start other
dependencies; its default project/volume differs from the service Compose files.
Choose one Compose project for regular use to avoid creating separate databases.
Stop a DB already running on port 5433 before starting a different project there.

```powershell
docker compose --env-file profile-service/.env -f profile-service/docker-compose.db.yml stop profile-db
```

The named volume persists the DB. PostgreSQL initialization variables apply
only to an empty volume; editing `.env` does not change an existing DB password.
Use versioned migrations and `ddl-auto: validate` for production.
