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
re-run without a reset. Every request sends `Time-Zone: UTC` unless the test sets another zone (see B7).

## What a new implementation must do to pass

- Same paths, methods, bodies and status codes (see `support/Expect.java` for the codes in one place).
- Same response shapes (the schemas).
- Reads that combine data from different contexts (participant names, template names on facts) may lag; tests
  that read them retry for `eventualTimeoutMs` (`support/Eventually.java`).

## Quirks: current behavior the tests reproduce

These are odd but deterministic. To change one, change the constant or schema named here and the implementation.

| Id | Quirk | Where in tests |
|---|---|---|
| Q1 | Errors from business rules always return HTTP 400, even when the body says `NOT_FOUND` or `FORBIDDEN` | `Expect.NOT_FOUND`, `Expect.NOT_OWNER` |
| Q2 | A role that may not call an endpoint gets 401, not 403 (the `/error` forward is not whitelisted) | `Expect.FORBIDDEN` |
| Q3 | `role` is the raw DB entity: `{id, name, authority}` | `schemas/common.json` |
| Q4 | Error `date` has no time zone; messages expose Java method names (`registerParticipant.registerParticipantDTO.email: ...`) | `schemas/error.json` |
| Q5 | Every participant read has `"jwt": null` | `schemas/participant.json` |
| Q6 | Renaming a template to a taken name answers 200 and keeps the old name | `TemplateContractTest` |
| Q7 | Any participant may record a fact for another participant | `ExecutionFactContractTest` |
| Q8 | Deleting someone else's fact answers 200 but deletes nothing | `ExecutionFactContractTest` |
| Q9 | The executor may testify their own fact | `TestimonyContractTest` |
| Q10 | Testimonies of an unknown fact: 200 with `[]` | `TestimonyContractTest` |

## Bugs: intended behavior, tests disabled

`KnownBugsContractTest` holds the correct behavior for each bug, `@Disabled` with its id. All of them fail on
the monolith today (checked). Remove `@Disabled` once fixed.

| Id | Bug |
|---|---|
| B1 | A malformed JWT gets 200 with an empty body |
| B2 | Participants can create, update and delete templates (admin rules shadowed by matcher order in `SecurityConfig`) |
| B3 | A body missing required fields crashes (NPE in `PasswordValidator`) and is reported as 401 |
| B4 | Recording with an unknown `templateId` crashes and is reported as 401 |
| B5 | Listing testimonies of a fact without a template crashes (NPE) and is reported as 401 |
| B6 | `GET /api/v1/templates` without both `page` and `pageSize` returns 401 |
| B7 | `TimeZoneFilter` never clears its ThreadLocal: requests without `Time-Zone` reuse a previous request's zone |
| B8 | The new password is not validated on password change |
| B9 | Anyone who knows the old password can change another participant's password |
| B10 | Database errors (SQL text, constraint names) are returned to the client |

Any crash in the monolith is reported as 401 "You are not logged in" (same cause as Q2), so a 401 in a test
failure does not always mean an auth problem.

## Layout

```
env/                     disposable monolith stack + test accounts
src/test/java/.../support  HTTP client, schema check, fixtures, expected status codes
src/test/java/.../*ContractTest.java   one class per resource
src/test/resources/schemas            response contract
```
