# DutyDesk API Contract Tests

Black-box tests of the public REST API. They only talk HTTP to `BASE_URL`, so the same suite validates the
monolith and any microservices implementation behind a gateway. They check behavior (status codes, business
rules) and exact response shapes (JSON Schemas in `src/test/resources/schemas`, `additionalProperties: false`).

## Run

```bash
# 1. Start a disposable monolith (fresh DB, test accounts) - from contract-tests/
docker compose -f env/docker-compose.monolith.yml up -d --build --wait

# 2. Run the suite
sh ../mvnw test                                   # monolith on http://localhost:8080
sh ../mvnw test -DbaseUrl=http://localhost:80     # e.g. microservices gateway

# 3. Stop
docker compose -f env/docker-compose.monolith.yml down
```

Settings (system property or environment variable):

| Property | Env | Default |
|---|---|---|
| `baseUrl` | `BASE_URL` | `http://localhost:8080` |
| `adminEmail` / `adminPassword` | `ADMIN_EMAIL` / `ADMIN_PASSWORD` | `admin@dutydesk.com` / `Admin1-` |
| `guestEmail` / `guestPassword` | `GUEST_EMAIL` / `GUEST_PASSWORD` | `guest@dutydesk.com` / `Guest1-` (guest tests skip if login fails) |
| `eventualTimeoutMs` | `EVENTUAL_TIMEOUT_MS` | `5000` |

Every test creates its own data with unique names, so the suite can run against a non-empty database and be
re-run without a reset.

## The contract in short

| Topic | Rule |
|---|---|
| Errors | `application/problem+json` (RFC 7807): `{type, title, status, detail, instance}`, plus `errors: [{field, message}]` for validation. `status` equals the HTTP status |
| Status codes | 400 invalid input, 401 no/invalid token or wrong credentials, 403 role or ownership, 404 unknown id in path, 409 conflict with current state, 422 unknown id in body (see `support/Expect.java`) |
| Create | `201 {"id": "..."}` with a relative `Location` header (testimonies have no `Location`) |
| Commands without result | `204`, empty body |
| Lists | `{items, page, pageSize, totalItems, totalPages}`; `page` from 0, `pageSize` 1..200, default 50 |
| Order | participants by full name, templates by name (fuzzy search: most similar first), facts newest start first, testimonies oldest first |
| Ids | `/{id}` takes UUIDs only; `/participants/by-email/{email}`, `/templates/by-name/{name}` |
| Login | `{token, expiresAt, participant}` |
| Times | Stored in UTC. Range parameters are local date-times (`2026-11-28T09:00:00`) read in the `Time-Zone` header zone; response times are shown in that zone. No header means UTC |
| Guests | Read-only; names, emails and descriptions are masked (`Jo******`) |

Reads that combine data from different contexts (participant names, template names on facts) may lag in an
event-driven implementation; tests that read them retry for `eventualTimeoutMs` (`support/Eventually.java`).

## Business rules

| Rule | Violation |
|---|---|
| Only admins create, update and delete templates | 403 |
| Template names are unique (create and rename) | 409 |
| Participants record, finish and delete only their own facts; admins may do it for anyone | 403 |
| A testified fact can not be deleted | 409 |
| A fact can be finished once | 409 |
| Nobody testifies their own fact, and each witness testifies a fact once | 403 / 409 |
| Participants change only their own password (admins: anyone's), with the correct old password | 403 / 400 |
| Guests only read | 403 |

## Layout

```
env/                                   disposable monolith stack + test accounts
src/test/java/.../support              HTTP client, schema check, fixtures, expected status codes
src/test/java/.../*ContractTest.java   one class per resource
src/test/resources/schemas             response contract
```
