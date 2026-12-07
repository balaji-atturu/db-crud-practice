# db-crud-practice

Customer CRUD service, set up the way a real company project is.
Stack: Java 21, Spring Boot 4.2, Spring Data JPA (Hibernate), MySQL 8.4 (Docker), Flyway, Bean Validation, Testcontainers.

## Project layout

```
compose.yaml                          local MySQL (Docker Compose)
src/main/resources/application.yml    configuration (env-variable overridable)
src/main/resources/db/migration/      Flyway migrations: V1__..., V2__...  (schema lives here, in Git)
src/main/java/com/example/app/
  customer/api/        Controller + DTOs (HTTP layer, thin)
  customer/service/    Business logic + @Transactional boundaries
  customer/domain/     JPA entity + Spring Data repository
  common/              Error handling (problem+json), auditing, clock
src/test/java/...      Integration tests on a real MySQL via Testcontainers
```

## 1. Start the database

```powershell
docker compose up -d          # start MySQL 8.4 in the background
docker compose ps             # STATUS should show (healthy)
docker compose logs -f mysql  # watch logs (Ctrl+C to exit)
docker compose down           # stop (data kept)
docker compose down -v        # stop AND delete all data (fresh start)
```

> Port **3307** on your laptop maps to MySQL's 3306 inside the container, because the
> `MySQL80` Windows service already uses 3306.

## 2. Connect with DBeaver

New Connection → MySQL →

| Field | Value |
|---|---|
| Host | `localhost` |
| Port | `3307` |
| Database | `customer_db` |
| Username / Password | `app_user` / `app_local_only` (root: `root` / `root_local_only`) |
| Driver properties | `allowPublicKeyRetrieval=true`, `useSSL=false` (local only) |

Tables: `customer` and `flyway_schema_history` (Flyway's record of applied migrations).

CLI alternative:

```powershell
docker exec -it crud-mysql mysql -u app_user -p customer_db
```

## 3. Run the app

- **IntelliJ**: File → Open → this folder → Project SDK = **JDK 21** → run `DbCrudPracticeApplication`.
- **Terminal**: `.\mvnw spring-boot:run`

On startup Flyway applies any new migrations, then Hibernate validates the entities against the tables (`ddl-auto: validate`).
Health: http://localhost:8080/actuator/health · Migrations: http://localhost:8080/actuator/flyway

To see every SQL statement, set `org.hibernate.SQL: DEBUG` (and `org.hibernate.orm.jdbc.bind: TRACE` for parameter values) in `application.yml`.

## 4. Call the API (Postman)

| Operation | Request | Success | Errors |
|---|---|---|---|
| Create | `POST /api/v1/customers` | 201 + `Location` | 400 validation, 409 duplicate email |
| Read one | `GET /api/v1/customers/{id}` | 200 | 404 |
| List | `GET /api/v1/customers?page=0&size=20&sortBy=createdAt&direction=desc&q=raj` | 200 (paginated) | |
| Update | `PUT /api/v1/customers/{id}` | 200 (version +1) | 404, 409 stale version |
| Delete | `DELETE /api/v1/customers/{id}` | 204 (soft delete) | 404 |

Create body:

```json
{ "firstName": "Balaji", "lastName": "Reddy", "email": "balaji@example.com", "phone": "+91 90000 00000" }
```

Update body (send the `version` you last read):

```json
{ "firstName": "Balaji", "lastName": "Reddy", "email": "balaji@example.com", "phone": "+91 90000 00000", "status": "INACTIVE", "version": 0 }
```

## 5. Run the tests

```powershell
.\mvnw test
```

Testcontainers starts a throwaway MySQL 8.4 container (Docker must be running), Flyway creates the schema, the tests run, and the container is removed.

## Company conventions used here

- **The schema is changed only through Flyway files in Git.** Never `ALTER TABLE` by hand on a shared DB, and never edit a migration that already ran: add `V2__...`.
- **`ddl-auto: validate`**, not `update` or `create`.
- **DTOs in, DTOs out.** Entities never leave the service layer.
- **`@Transactional` on the service** (read-only by default).
- **Optimistic locking (`@Version`)** stops two users from silently overwriting each other's changes (409).
- **Soft delete (`deleted_at`)**: rows are kept for audit; a generated column plus a unique index makes email unique among active rows only.
- **Audit columns** (`created_at`, `updated_at`) are filled automatically.
- **Paginated lists** with a capped page size and whitelisted sort fields.
- **Consistent errors** use RFC 9457 `application/problem+json`.
- **Config uses env-variable overrides** (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`); real passwords never go in Git.
- **Integration tests run on real MySQL** (Testcontainers), not H2.

## Practice exercises (do them like tickets)

1. **V2 migration**: add a `date_of_birth DATE NULL` column (new file `V2__add_customer_dob.sql`), then update the entity, DTOs and a test.
2. **PATCH**: add `PATCH /api/v1/customers/{id}` that updates only the fields sent.
3. **Restore**: add `POST /api/v1/customers/{id}/restore` that undoes a soft delete (what if the email is now taken by an active customer?).
4. **See the SQL**: turn on SQL logging, call each endpoint, and read the INSERT/SELECT/UPDATE statements Hibernate generates, especially `UPDATE ... WHERE id=? AND version=?`.
5. **Production data fix drill**: write `scripts/fix-001-deactivate-test-emails.sql` that first `SELECT`s the affected rows, then runs the `UPDATE` inside `START TRANSACTION; ... COMMIT;`. Check the row count before committing.
6. **JdbcClient version**: implement the same read query with `JdbcClient` (plain SQL) and compare it with JPA.
7. **Index check**: insert 100k rows, run `EXPLAIN` on the list and search queries, and add an index in a migration if one is needed.
