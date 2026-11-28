# Microservices: Entity Split (current) vs DDD Context Split (proposed)

**A - current:** `auth-service`, `participant-service`, `duty-service`. Services split by entity, synchronous REST between them.
**B - proposed:** `identity-service`, `catalog-service`, `execution-service`. Services split by bounded context, data replicated through async events.

---

## 1. Boundaries

| | A - current | B - proposed |
|---|---|---|
| Identity | Split in two: `credentials` (auth) + `participants` (participant). `role` stored in both, never synced | One context, one `accounts` table: id, email, password_hash, full_name, role, status |
| Templates | Inside `duty-service` | Own context `catalog-service` (admin actor, rare writes, read-heavy) |
| Execution facts + testimonies | `duty-service`, holds only `executor_id` / `witness_id` | `execution-service` (core domain) + local read-only copies `participant_view`, `template_view` |
| JWT | HS256 shared secret, `sub = email` | RS256, only identity has the private key, `sub = participantId`, claims: email, name, role |

Why B is the correct DDD split: a credential and a profile are one aggregate with one lifecycle, so splitting them creates a distributed write. Templates and executions share no invariant, have different actors and different load, so they separate cleanly.

---

## 2. Synchronous calls per user operation

N = facts on the page, T = testimonies per fact.

| Operation | A - current | B - proposed |
|---|---|---|
| Login | 1 (auth -> participant) | 0 |
| Register | 1 (participant -> auth), not atomic | 0, one local transaction |
| Change password | 1 (participant -> auth) | 0 |
| Record execution fact | 1 (validate executor) | 0 (`participant_view` / JWT) |
| Get fact by id | 1 + T | 0 |
| List facts | N x (1 + T) | 0 (local SQL join) |
| Get testimonies | N | 0 |
| Finish / delete (non-admin) | 1 (email -> id for ownership) | 0 (`fact.executorId == jwt.sub`) |
| Testify | 1 (email -> id) | 0 (`witnessId = jwt.sub`) |

Note: `ParticipantServiceClient` in A is annotated with `@Cacheable`, but `@EnableCaching` is not present in any service, so the cache is inactive and every call goes over the network.

B replaces all of this with async events, sent only on rare writes:

| Publisher | Events | Consumer |
|---|---|---|
| identity | ParticipantRegistered, ProfileChanged, RoleChanged, Deactivated | execution -> `participant_view` |
| catalog | TemplatePublished, TemplateChanged, TemplateRetired | execution -> `template_view` |

Rules: transactional outbox on the publisher, events carry full state + version, consumers upsert idempotently and ignore older versions. Broker: RabbitMQ.

---

## 3. Data duplication in B

| Copy | Owner | Why execution needs it | Refreshed by |
|---|---|---|---|
| `participant_view(id, full_name, email, active)` | identity | Show executor and witness names, validate executor | Identity events |
| `template_view(id, name, description, active)` | catalog | Validate template, show name | Catalog events |
| `execution_facts.description` | execution | Historical snapshot of what was done at record time | Never (by design) |

---

## 4. Consistency and failure

| | A - current | B - proposed |
|---|---|---|
| Consistency | Strong on reads, but registration can leave an orphan credential | Eventual: replicas lag by milliseconds, every command is a local transaction |
| participant/identity down | Login fails, all fact reads and writes fail | Login and registration fail; fact reads and writes keep working |
| auth down | Login and registration fail | (merged into identity) |
| Scaling hot path | Scaling `duty-service` also loads `participant-service` | `execution-service` scales alone |
| Token minting | Any service holding the secret can mint tokens | Only identity can sign |

---

## 5. What B costs

- One more container (RabbitMQ), plus outbox table and relay in each publisher.
- Stale reads for a short window: a renamed participant can show the old name, and a just-registered user can be missing from `participant_view` (self-actions are covered by JWT claims; an admin acting on that user gets 422 until the event arrives).
- With several replicas, the outbox relay needs `SELECT ... FOR UPDATE SKIP LOCKED`.
- More concepts to explain and debug: events, versions, lag.

---

## 6. Effect on measurements

| Metric | A - current | B - proposed |
|---|---|---|
| `participant_service_call_seconds` on request path | Main overhead, grows with N and T | Absent |
| Read latency of fact lists | DB query + N x (1 + T) HTTP calls | DB query with local join, same shape as monolith |
| New metric | - | Replication lag (`consumer apply time - event publishedAt`) |
| Extra resources | 3 services, 3 DBs | 3 services, 3 DBs, broker |

Comparing monolith, A and B separates the cost of splitting into services (B vs monolith) from the cost of poorly chosen boundaries (A vs B).
