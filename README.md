# MEAtec API Automation Test Suite

Automated integration and end-to-end test suite for the **JWT/RBAC Node.js REST API** provided as part of the MEAtec QA Engineering case study.

---

## Table of Contents

1. [Prerequisites](#prerequisites)
2. [Repository Layout](#repository-layout)
3. [Quick Start — Running Everything](#quick-start)
4. [Environment Variables](#environment-variables)
5. [Tool & Framework Choices](#tool--framework-choices)
6. [Test Design Overview](#test-design-overview)
7. [Known Issues During Setup](#known-issues-during-setup)

---

## Prerequisites

| Tool | Minimum Version | Purpose |
|------|----------------|---------|
| Java (JDK) | 17 | Compile and run tests |
| Maven | 3.9 | Build and dependency management |
| Docker Desktop | 4.x | Run the SUT + MongoDB |
| Git | any | Clone repositories |

Verify installations:

```bash
java -version
mvn -version
docker --version
docker compose version
```

---

## Repository Layout

```
mea-tec-api-tests/
├── pom.xml                          # Maven build — all dependencies declared here
├── testng.xml                       # TestNG suite: order + grouping of test classes
│
├── src/main/java/com/meatec/automation/
│   ├── client/
│   │   ├── AuthClient.java          # /api/auth/* HTTP calls
│   │   ├── TutorialClient.java      # /api/tutorials/* HTTP calls
│   │   └── UserBoardClient.java     # /api/test/* HTTP calls
│   ├── config/
│   │   ├── EnvironmentConfig.java   # Base URL + Mongo URI resolution
│   │   └── MongoConnection.java     # Singleton MongoDB sync client
│   ├── db/
│   │   └── DatabaseSeeder.java      # Task 2 — test setup / baseline seeding
│   ├── model/
│   │   ├── request/                 # Jackson POJOs sent in request bodies
│   │   └── response/                # Jackson POJOs deserialized from responses
│   └── utils/
│       └── TestDataGenerator.java   # Reproducible random data (fixed seed)
│
├── src/test/java/com/meatec/automation/
│   ├── base/BaseTest.java           # @BeforeSuite — global setup + client injection
│   ├── integration/
│   │   ├── AuthenticationTests.java # signup / signin / refreshtoken (Task 3)
│   │   ├── AuthorizationRBACTests.java # /api/test/* role matrix (Task 3)
│   │   └── TutorialCRUDTests.java   # Full CRUD + DB verification (Task 3)
│   └── e2e/
│       ├── UserJourneyE2ETests.java # Workflow: signup→signin→CRUD (Task 4)
│       └── AdminWorkflowE2ETests.java # Workflow: multi-role lifecycle (Task 4)
│
├── docs/
│   └── BUG_REPORT.md               # Task 5 — formal defect report
│
└── .github/workflows/test.yml       # Optional CI pipeline (GitHub Actions)
```

---

## Quick Start

### Step 1 — Clone both repositories

```bash
# Clone the SUT (application under test)
git clone https://github.com/<meatec-repo>/jwt-refresh-token-node-js-mongodb.git

# Clone this test project (must be a sibling folder of the SUT)
git clone https://github.com/<your-username>/apiautomationcase.git
```

The two folders must sit **side by side**:
```
Desktop/
├── jwt-refresh-token-node-js-mongodb/   ← SUT
└── apiautomationcase/                   ← this repo
```

### Step 2 — Run everything with a single command

**Windows (PowerShell):**
```powershell
cd apiautomationcase
.\run.ps1
```

**Linux / Mac / Git Bash:**
```bash
cd apiautomationcase
chmod +x run.sh
./run.sh
```

The script will:
1. `docker compose up --build` — build and start the API + MongoDB from `docker-compose.yml`
2. Poll `http://localhost:8080/` until the API is ready (up to 90 s)
3. `mvn test` — run `DatabaseSeeder.seed()` then all 70 tests

To also stop containers after the run:
```powershell
.\run.ps1 -Down        # PowerShell
./run.sh --down        # Bash
```

### Step 3 — View the report (optional)

```bash
mvn allure:serve
```

Opens an Allure HTML report in your default browser.

### Manual alternative (if you prefer to control Docker yourself)

```bash
# Start containers
docker compose up -d --build
docker compose ps      # wait until both show "healthy"

# Run tests
mvn test

# Stop containers
docker compose down
```

---

## Environment Variables

All defaults point at the local Docker Compose setup. Override only when needed:

| JVM property (`-D`) | Env var | Default | Description |
|---------------------|---------|---------|-------------|
| `base.url` | `BASE_URL` | `http://localhost:8080` | API base URL |
| `mongo.uri` | `MONGO_URI` | `mongodb://localhost:27017` | MongoDB connection string |
| `db.name` | `DB_NAME` | `bezkoder_db` | MongoDB database name |

Override example:

```bash
mvn test -Dbase.url=http://localhost:9090 -Dmongo.uri=mongodb://localhost:27017
```

---

## Tool & Framework Choices

| Tool | Role | Reason |
|------|------|--------|
| **Java 17** | Language | Widely adopted; strong typing helps catch contract mismatches early |
| **Maven** | Build tool | Industry standard; clear dependency + lifecycle management |
| **REST Assured 5** | HTTP testing DSL | Fluent API for request building and response assertion; first-class JSON path support |
| **TestNG 7** | Test runner | `@BeforeSuite` for global one-time setup; `dependsOnMethods` for sequenced E2E steps; parallel test group support |
| **MongoDB Java Driver (sync)** | DB verification | Native Mongo queries for ground-truth assertions — not just HTTP responses |
| **Jackson** | JSON serialization | Tight REST Assured integration; `@JsonIgnoreProperties` tolerates future API additions |
| **Java Faker** | Test data | Deterministic random data (fixed seed 42) — reproducible yet realistic |
| **Allure TestNG** | Reporting | Rich HTML report with step-level timeline; easy to attach to CI artifacts |
| **SLF4J Simple** | Logging | Lightweight; surfaces seeder progress without additional config |

---

## Test Design Overview

### DatabaseSeeder (Task 2)

`DatabaseSeeder.seed()` is idempotent: it drops mutable collections first, so running it twice never causes duplicate-user errors. Roles (`user`, `moderator`, `admin`) are preserved because the SUT seeds them on startup.

Each signup call retries up to 3 times with a 2-second backoff to guard against Docker Compose startup races.

### Token Lifetime Handling

The SUT issues JWT access tokens with a 60-second TTL. `BaseTest` includes a `@BeforeClass` hook that calls `DatabaseSeeder.refreshAllTokens()` before every test class, ensuring tokens are always fresh regardless of how long earlier classes take to run.

### Integration Tests (Task 3)

**AuthenticationTests** — 15 scenarios covering signup (positive, default role, duplicate username/email, invalid role, missing username), signin (happy path, admin role, wrong password, unknown user, empty password), and token refresh (valid, invalid, empty).

**AuthorizationRBACTests** — 14 scenarios. Every `/api/test/*` endpoint is hit by all three role tokens plus the no-token / invalid-token variants. Asserts the correct status codes and error messages.

**TutorialCRUDTests** — 27 scenarios. RBAC matrix fully covered for all 7 tutorial endpoints. Every write operation includes a MongoDB assertion:
- `POST` → document read from `tutorials` collection
- `DELETE /:id` → document must not exist; count must decrease
- `DELETE /` → `countDocuments()` must equal 0

Read tests also verify required response fields (`id`, `title`) and edge cases such as non-existent IDs (404), malformed ObjectId IDs (500), and empty title-filter results.

### E2E Tests (Task 4)

**UserJourneyE2ETests** — 7-step sequential flow: new moderator signup → signin → create tutorial (DB verified) → GET by id → confirm absent from published list → PUT (bug exposed) → token refresh with new access token.

**AdminWorkflowE2ETests** — 7-step multi-actor lifecycle: admin creates, user reads (success), user updates (403), mod updates (success message / DB unchanged = bug), admin checks published list (tutorial absent — confirms bug), mod deletes (403), admin deletes (DB confirmed empty).

### Bug Discovery (Task 5)

See [`docs/BUG_REPORT.md`](docs/BUG_REPORT.md).

- **BUG-001 (Critical / P1):** `PUT /api/tutorials/:id` passes `undefined` to `findByIdAndUpdate` — returns 200 but persists nothing. Exposed by `TutorialCRUDTests.update_verifyDbState_exposesBug`.
- **BUG-002 (Low / P3):** `catchError` in `authJwt.js` chains `.send()` after `sendStatus()` — non-expired invalid tokens return a plain-text body instead of the expected JSON `{ "message": "Unauthorized!" }`.

---

## Known Issues During Setup

| Issue | Cause | Resolution |
|-------|-------|-----------|
| `docker compose` command not found | Older Docker installs use `docker-compose` (v1) | Install Docker Desktop ≥ 4 which ships `docker compose` (v2) as a plugin |
| MongoDB health check fails initially | Mongo takes ~10 s to initialise | `depends_on: condition: service_healthy` in `docker-compose.yml` handles this; if pulling for the first time allow 30–60 s |
| Port 27017 already in use | Local MongoDB instance running | Stop local Mongo or change the port mapping in `docker-compose.yml` |
| `@BeforeSuite` seeder fails with `Signup failed` | App not yet ready | Wait until `docker compose ps` shows both services healthy, then re-run `mvn test` |
| Windows path issues with Maven wrapper | Spaces in path | Wrap path in quotes when running from `cmd`; PowerShell handles it natively |
