# Blog API

A production-oriented REST API built with Java and Spring Boot.

The project started as a simple Blog API and was progressively extended to practice backend engineering concerns beyond basic CRUD:

- layered Spring architecture
- PostgreSQL persistence
- database migrations
- transactions and optimistic locking
- session-based authentication
- resource ownership authorization
- Redis caching
- failure degradation
- configuration validation
- health probes
- structured production logging
- unit, MVC, and integration testing with real infrastructure

It runs the writing section and the project list of [my website](https://hhaaon.github.io/personal-website/), and it comes with an editor for writing and publishing both in the browser:

![The editor with an article open: its title, its Markdown text, and buttons to preview, save, unpublish and delete it](docs/editor.png)

The [playbook](docs/playbook.md) shows how to use it.

The goal of the project is not to model every feature of a real blogging platform. It is to demonstrate the design, testing, security, persistence, and operational concerns of a backend service.

---

## Tech Stack

- Java 21
- Spring Boot 4.1.4
- Spring MVC
- Spring Security
- Spring Data JPA / Hibernate
- PostgreSQL
- Flyway
- Redis
- Spring Cache
- Spring Boot Actuator
- Maven
- JUnit 5
- Mockito
- Testcontainers
- Docker
- GitHub Actions

---

## Architecture

The application follows a layered structure:

```text
HTTP Client
    |
    v
Spring Security Filter Chain
    |
    v
Controller
    |
    v
Application Service
    |
    +------> Cache
    |
    v
Repository
    |
    v
PostgreSQL
```

Main responsibilities:

### Controller

Owns the HTTP boundary.

Responsibilities include:

- reading path/query/body data
- request validation
- obtaining the authenticated principal
- invoking application services
- translating results into HTTP responses

Controllers do not own persistence or authorization business rules.

### Application Service

Owns use-case behavior.

Examples:

- creating a post
- retrieving a post
- updating a post
- checking ownership
- coordinating transactions
- interacting with the caching boundary

### Repository

Provides persistence operations without exposing HTTP concerns to the application layer.

PostgreSQL remains the authoritative source of data.

### DTO Boundary

API request/response models are kept separate from persistence entities so database changes do not automatically become public API changes.

---

## Main Request Flow

Example:

```text
GET /posts/42
```

```text
Client
  |
  v
Spring Security
  |
  v
PostController
  |
  v
PostService
  |
  v
PostCacheService
  |
  +---- cache HIT ----> Redis ----> PostView
  |
  +---- cache MISS
             |
             v
        PostRepository
             |
             v
         PostgreSQL
             |
             v
           Redis
             |
             v
          PostView
```

PostgreSQL is the source of truth. Redis is an optimization.

---

## API

| Request | Allowed for | Purpose |
|---|---|---|
| `GET /posts` | everyone | list published posts |
| `GET /posts/{id}` | everyone | read a published post |
| `GET /admin/posts` | ADMIN | list all posts, drafts included |
| `POST /posts` | ADMIN | publish a post or save a draft |
| `PUT /posts/{id}` | owner or ADMIN | change, publish or unpublish a post |
| `DELETE /posts/{id}` | owner or ADMIN | delete a post |
| `GET /projects` | everyone | list published projects in the author's order |
| `GET /admin/projects` | ADMIN | list all projects, drafts included |
| `POST /projects` | ADMIN | publish a project or save a draft |
| `PUT /projects/{id}` | ADMIN | change, publish or unpublish a project |
| `DELETE /projects/{id}` | ADMIN | delete a project |
| `PUT /admin/projects/order` | ADMIN | change the order |
| `GET /auth/csrf` | everyone | get the token that `POST`, `PUT` and `DELETE` need |
| `POST /auth/register` | everyone, unless closed | create an account |
| `POST /auth/login` | everyone | sign in |
| `POST /auth/logout` | everyone | sign out |
| `GET /auth/me` | signed-in users | see the current account |
| `PUT /auth/password` | signed-in users | change the password |

### Register

```http
POST /auth/register
```

Creates a new user. A blog with a single author can close registration with `APP_AUTH_REGISTRATION_ENABLED=false`.

Important behavior:

- email is normalized
- passwords are encoded before persistence
- duplicate email is rejected
- clients cannot assign themselves privileged roles
- passwords need at least 8 characters, and at most the 72 bytes that BCrypt accepts
- CSRF protection applies

---

### Login

```http
POST /auth/login
```

Authenticates credentials and creates session-backed authentication.

The authenticated identity comes from server-side user data, not from values supplied by the client.

`POST /auth/logout` ends the session.

---

### Current User

```http
GET /auth/me
```

Returns information about the currently authenticated user.

Requires authentication.

---

### Change Password

```http
PUT /auth/password
```

```json
{"currentPassword": "...", "newPassword": "..."}
```

Requires authentication and the current password, so an unattended browser is not enough to take over the account.

Every other session of the account ends.

---

### Create Post

```http
POST /posts
```

```json
{"title": "My title", "content": "Text in **Markdown**", "published": false}
```

Requires the ADMIN role.

With `"published": false` the post is a draft. Without `published`, it is public at once.

The post author is derived from the authenticated principal.

Clients cannot choose another user as the authoritative owner.

---

### Get Post

```http
GET /posts/{id}
```

Public read endpoint.

A draft answers with `404`, like a post that does not exist.

Successful reads are cached in Redis.

---

### List Posts

```http
GET /posts?page={page}&size={size}
```

Returns paginated posts, the newest publication first. Drafts are left out.

Pagination prevents an unbounded API response.

`GET /admin/posts` works the same way for admins, but includes drafts and starts with the last change.

This endpoint is intentionally not part of the current individual-post Redis caching strategy.

---

### Update Post

```http
PUT /posts/{id}
```

```json
{"title": "My title", "content": "New text", "published": true, "version": 3}
```

Requires authentication.

- `published` publishes the post or turns it back into a draft. Left out, it does not change.
- `version` is the version the writer started from. If the post has changed since, the answer is `409` and nothing is overwritten. Left out, this check is skipped.

Authorization policy:

```text
owner OR ADMIN
```

A normal authenticated user cannot modify another user's post.

Admin override allows the modification but does not transfer ownership.

---

### Delete Post

```http
DELETE /posts/{id}
```

Follows the same authorization policy as an update.

---

### Projects

```http
POST /projects
PUT /projects/{id}
```

```json
{
  "name": "URL Shortener",
  "summary": "Redirects survive a Redis outage.",
  "technologies": "Java 21, PostgreSQL, Redis",
  "codeUrl": "https://github.com/hhaaon/URL-Shortener",
  "article": "## Why I built it"
}
```

Only `name` and `summary` are required. The other texts are `status`, `imageUrl`, `imageDescription` and `articleUrl`, a page to link to when there is no `article`. `published` and `version` work as they do for posts.

`PUT /admin/projects/order` takes the ids of all projects in their new order, such as `{"ids": [3, 1, 2]}`. If a project was added or deleted in the meantime, the answer is `409`. Moving a project does not change its version, so it never gets in the way of an edit.

---

### Errors

Errors have a code for programs and a message for people:

```json
{"code": "POST_NOT_FOUND", "message": "Post not found: 42"}
```

Invalid input names each field:

```json
{"code": "VALIDATION_FAILED", "errors": {"title": "must not be blank"}}
```

| Status | Codes |
|---|---|
| 400 | `VALIDATION_FAILED`, `WRONG_PASSWORD`, `BAD_REQUEST` |
| 401 | `NOT_SIGNED_IN`, `INVALID_CREDENTIALS` |
| 403 | `ACCESS_DENIED`, `POST_ACCESS_DENIED`, `INVALID_CSRF_TOKEN`, `REGISTRATION_CLOSED` |
| 404 | `POST_NOT_FOUND`, `PROJECT_NOT_FOUND`, `NOT_FOUND` |
| 409 | `POST_CONFLICT`, `PROJECT_CONFLICT`, `DUPLICATE_EMAIL` |
| 429 | `TOO_MANY_ATTEMPTS`, with a `Retry-After` header |
| 500 | `INTERNAL_ERROR` |

---

## Editor

The API serves an editor at its own address, `/`. Because the page and the API share one origin, the session cookie and the CSRF token work without cross-site cookies.

- drafts and published posts in one list
- the projects on the website, their order, and an article for each
- a preview that renders Markdown the way the website does
- text that is not saved yet survives a closed tab and an expired session
- a warning before replacing a post that was changed on another device

The page itself is public. The posts it loads need an admin's session.

Articles may contain HTML, so the preview removes anything that could run code. A strict `Content-Security-Policy` blocks what could still slip through.

---

## Authentication

The project uses session-based authentication.

Simplified flow:

```text
POST /auth/login
        |
        v
AuthenticationManager
        |
        v
AuthenticationProvider
        |
        v
UserDetailsService
        |
        v
Password verification
        |
        v
authenticated Authentication
        |
        v
SecurityContext
        |
        v
HTTP session
```

Subsequent requests load authentication from the session.

Each of them also compares the session with the stored account. A new password or role therefore ends every session that still holds the old one.

---

## Password Guessing

Ten attempts from one client address within 15 minutes lead to `429 Too Many Requests`. Failed sign-ins, failed password changes and registrations count.

The limit counts addresses rather than accounts. Otherwise anyone who knows an email address could lock its owner out.

---

## Authentication vs Authorization

These are treated as separate decisions.

Authentication asks:

```text
Who is making this request?
```

Authorization asks:

```text
Is that user allowed to perform this operation?
```

For example:

```text
authenticated Bob
        |
        v
PUT /posts/42
        |
        v
post 42 belongs to Alice
        |
        v
403 Forbidden
```

Being authenticated does not automatically grant access to another user's resources.

---

## Ownership / BOLA Protection

Resource ownership is checked using authoritative server-side data.

The application does not trust a client-provided owner ID.

Conceptually:

```text
authenticated user ID
        +
post owner loaded from PostgreSQL
        |
        v
compare
        |
        +---- same owner ----> allow
        |
        +---- ADMIN ---------> allow
        |
        +---- otherwise -----> 403
```

This prevents a client from modifying another user's resource simply by changing an ID in the request.

---

## 401 vs 403

The API deliberately distinguishes:

```text
401 Unauthorized
```

The request does not have valid authentication.

```text
403 Forbidden
```

The user is authenticated, but the requested operation is not permitted.

---

## CSRF

Because authentication is stored in a browser session/cookie, state-changing requests are protected against CSRF.

Authentication and CSRF solve different problems:

```text
Authentication
→ Who is the user?

CSRF protection
→ Was this authenticated browser intentionally making this state-changing request?
```

---

## Persistence

PostgreSQL is the system of record.

Persistence uses:

- JPA
- Hibernate
- PostgreSQL
- Flyway migrations

The application does not rely on Hibernate automatically creating the production schema.

Schema evolution is represented explicitly through Flyway migrations.

Current migrations cover areas including:

- posts
- comments
- optimistic-lock versioning
- users
- post ownership
- drafts and publication dates
- projects

---

## Transactions

Application operations that must behave as one unit are executed within transaction boundaries.

Conceptually:

```text
begin transaction
    |
    +-- database operations
    |
success
    |
commit
```

or:

```text
begin transaction
    |
    +-- database operations
    |
exception
    |
rollback
```

Transaction placement is intentional rather than adding `@Transactional` simply until a test passes.

---

## Optimistic Locking

Posts contain a version used for optimistic concurrency control.

This protects against a stale writer silently overwriting a newer update.

Conceptually:

```text
Client A reads version 1
Client B reads version 1

Client A updates
→ database becomes version 2

Client B attempts update using stale version 1
→ optimistic locking detects conflict
```

The database only detects changes that are saved at the same moment. A writer may keep a post open for hours, so the API also returns the version, and an update can send it back.

This project uses optimistic locking as protection against lost updates rather than pessimistically locking every read.

---

## Redis Caching

Redis is used only for a justified read path:

```text
GET /posts/{id}
```

Cache:

```text
name = posts
key  = post ID
```

The current default TTL is:

```text
5 minutes
```

The TTL is externally configurable.

---

## Cache Policy

### Successful read

```text
GET /posts/42
        |
        v
Redis lookup
   |          |
 HIT         MISS
   |          |
return       PostgreSQL
              |
              v
           cache result
              |
              v
            return
```

### Not found

A `404` result is not cached.

This avoids turning a temporary absence into a longer stale negative result.

### Create

Creating a new post does not require invalidating an individual post cache entry because no previous individual entry should exist for the newly generated ID.

### Update and delete

A successful update or delete evicts:

```text
posts::<id>
```

The next read reloads the authoritative value from PostgreSQL.

---

## Transaction-Aware Cache Eviction

Cache eviction is aligned with successful database transaction completion.

Desired behavior:

```text
DB commit succeeds
→ evict cache entry
```

```text
DB transaction rolls back
→ do not evict because authoritative data did not change
```

The eviction finishes before the writer gets an answer, so reading the post again shows the change.

This reduces incorrect cache invalidation around failed updates.

It does not make PostgreSQL and Redis one distributed atomic transaction. Small race windows still exist, which is a known limitation.

---

## Redis Failure Policy

Redis is treated as an optional dependency.

If Redis becomes unavailable:

```text
cache GET fails
→ suppress cache infrastructure error
→ fall back to PostgreSQL
```

For cache write or eviction failures, PostgreSQL remains authoritative and the request is not converted into a database failure merely because the optimization layer failed.

A lost connection fails at once, so readers do not notice it. If Redis hangs instead, each cache command is given up after two seconds, which delays a read by about four.

This is deliberate graceful degradation.

The tradeoff is that an eviction failure can temporarily leave stale cached data until expiration.

With `APP_CACHE_ENABLED=false` the API runs without Redis.

---

## Externalized Configuration

Behavior is configured through typed Spring Boot configuration. Environment variables override the defaults:

| Variable | Default | Meaning |
|---|---|---|
| `APP_CACHE_ENABLED` | `true` | cache posts in Redis |
| `APP_CACHE_TTL` | `5m` | how long a cached post is kept |
| `APP_AUTH_REGISTRATION_ENABLED` | `true` | let visitors create accounts |
| `APP_AUTH_MAX_ATTEMPTS` | `10` | attempts allowed per client address |
| `APP_AUTH_ATTEMPT_WINDOW` | `15m` | the time in which they are counted |

Configuration is validated at startup.

Invalid values such as a non-positive TTL cause configuration binding/startup validation to fail rather than silently running with an invalid policy.

---

## Health Checks

Spring Boot Actuator exposes operational health information.

The project distinguishes:

```text
liveness
```

from:

```text
readiness
```

### Liveness

Question:

> Would restarting this application instance help?

External PostgreSQL or Redis outages do not mean the JVM itself is dead.

### Readiness

Question:

> Can this instance currently serve the required workload?

The project's dependency policy is:

| State | Overall Health | Liveness | Readiness |
|---|---|---|---|
| Healthy | UP | UP | UP |
| PostgreSQL unavailable | DOWN | UP | DOWN |
| Redis unavailable | DOWN | UP | UP |

PostgreSQL is a required dependency.

Redis is optional because requests can fall back to PostgreSQL. It is not checked when the cache is switched off.

This means:

```text
overall health = DOWN
readiness      = UP
```

is valid when only an optional dependency is unavailable.

---

## Actuator Exposure

Only required operational health endpoints are exposed.

Operational endpoints are treated as a trust boundary because excessive Actuator exposure may reveal:

- dependency information
- environment details
- topology
- configuration
- other operational information

The application does not intentionally expose the entire `/actuator/**` surface publicly.

---

## Structured Logging

Production uses structured JSON logging.

Production configuration:

```properties
logging.structured.format.console=logstash
```

Cache failures emit fields such as:

```json
{
  "event": "cache_operation_failed",
  "operation": "GET",
  "cache": "posts",
  "key": 1,
  "exceptionClass": "org.springframework.data.redis.RedisConnectionFailureException"
}
```

Structured fields make logs easier to search and aggregate than parsing free-form text.

---

## Logging Security

Logs are treated as another trust boundary.

The application avoids intentionally logging raw:

- passwords
- session IDs
- Authorization headers
- authentication tokens
- request bodies
- cached values

Cache keys are not assumed to be safe automatically.

Known-safe numeric post IDs may be logged, while unknown future cache-key formats should be redacted by default.

---

## Testing Strategy

The project uses several test boundaries rather than proving everything through one type of test.

### Unit Tests

Used for isolated application behavior.

Examples:

- service rules
- exception behavior
- cache error-handler behavior

Mocks are useful here because the test is about application logic rather than PostgreSQL or Redis.

### MVC / Security Tests

Used to verify the HTTP and filter-chain boundary.

Examples:

- request validation
- HTTP status codes
- authentication requirements
- authorization behavior
- Actuator security rules

### PostgreSQL Integration Tests

Use Testcontainers rather than replacing PostgreSQL with an in-memory database.

These tests can verify behavior that mocks or fake databases cannot prove:

- mappings
- constraints
- Flyway migrations
- transaction behavior
- optimistic locking
- persistence relationships

### Redis Integration Tests

Redis Testcontainers verifies real cache behavior including:

- cache population
- cache reads
- invalidation
- Redis outage behavior

### Operational Failure Tests

The suite also deliberately stops dependencies after application startup.

Examples:

```text
PostgreSQL down
→ readiness becomes DOWN
→ liveness stays UP
```

```text
Redis down
→ overall health becomes DOWN
→ readiness stays UP
→ liveness stays UP
```

These tests verify runtime failure policy rather than only successful startup.

The latest verified full local run:

```text
Tests run: 143
Failures: 0
Errors: 0
Skipped: 0
BUILD SUCCESS
```

---

## Running the Tests

Requirements:

- Java 21
- Maven
- Docker

Testcontainers starts the required PostgreSQL and Redis infrastructure.

Run:

```bash
mvn clean test
```

GitHub Actions runs the tests and builds the Docker image for every pull request.

---

## Deployment

See [docs/deployment.md](docs/deployment.md) for a free setup on Render and Neon.

---

## Production Logging Profile

Run tests or the application with the production profile when structured JSON console logs are required.

Example:

```bash
mvn "-Dspring.profiles.active=prod" test
```

On PowerShell, quoting Maven `-D` arguments avoids argument-parsing issues.

---

## Database Migrations

Flyway owns schema evolution.

Migration scripts are applied in version order when the application starts against the configured database.

The project currently contains eight migrations.

Do not manually modify an already-applied migration in a real environment. Add a new migration for subsequent schema changes.

---

## Important Design Decisions

### PostgreSQL is authoritative

Redis accelerates reads but does not become the source of truth.

### Cache only a simple read path

The individual post endpoint has a straightforward cache key and invalidation rule.

Paginated query caching was intentionally avoided because:

- there are many possible page keys
- one write may invalidate many cached pages
- stale-data behavior becomes more difficult to reason about

### Session authentication instead of JWT

The project uses server-side session authentication because it provides a clear model for:

- server-controlled authentication state
- logout
- Spring Security integration
- CSRF learning

JWT is not automatically a better choice for every API.

### Real PostgreSQL in integration tests

H2 or mocks cannot prove PostgreSQL-specific constraints and transaction behavior.

Testcontainers provides stronger production-like evidence.

### Redis failure is fail-open for reads

Because PostgreSQL is authoritative and Redis is only an optimization, cache failure should not normally make a post unreadable.

### Explicit readiness policy

Not every unhealthy dependency should remove an instance from traffic.

Required and optional dependencies are classified deliberately.

---

## Known Limitations

This is a learning and portfolio backend, not a complete production blogging platform.

Known limitations include:

- no distributed deployment or high-availability architecture
- sessions and attempt counts live in memory, so a restart signs everyone out
- no message broker/event-driven processing
- no distributed tracing
- no advanced metrics/alerting platform
- no OAuth/OIDC provider integration
- no full-text search
- no media/file upload system; images need an address elsewhere
- no rate limiting beyond password guessing
- Redis and PostgreSQL updates are not one distributed transaction
- cache invalidation can still have small race windows
- observability is intentionally limited to the scope required by this project
- performance has not been validated under production-scale load
- security has not undergone an external penetration test

These are deliberate scope boundaries rather than claims that the application is production-ready.

---

## What I Would Improve Next

If the service needed to evolve beyond the current learning/portfolio scope, I would prioritize based on evidence rather than adding infrastructure by default.

Possible next steps include:

1. establish load/performance measurements before further optimization
2. improve metrics and alerting based on real operational requirements
3. add request correlation/tracing if multi-service diagnosis requires it
4. evaluate deployment/container orchestration only when the deployment model requires it
5. review query performance using real production-like workloads
6. strengthen security review for an internet-facing deployment

These are future directions, not current project requirements.

---

## Engineering Lessons Demonstrated

This project reinforced several backend principles:

```text
The database remains authoritative.

Authentication and authorization are different decisions.

Client input is untrusted.

Transactions need explicit boundaries.

Caching requires an invalidation and failure policy.

Mocks cannot prove infrastructure behavior.

Operational health is a policy decision.

Logs are also a security boundary.

Production-oriented engineering includes failure behavior,
not only the successful request path.
```

---

## Project Status

The implementation scope is feature-complete for its current objective.

Remaining work is primarily:

- project review
- interview defense
- documentation refinement when implementation changes
- retained mastery verification

No additional infrastructure or architectural complexity is planned unless a concrete requirement justifies it.
