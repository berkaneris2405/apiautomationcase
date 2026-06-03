# Task 6 — Reflection

## What I Would Improve in a Production-Grade Suite

### 1. Contract Testing
Add [Pact](https://docs.pact.io/) consumer-driven contracts between the test suite and the API. Currently, if the API silently changes a response shape (e.g., renames `accessToken` to `access_token`), the tests fail at runtime rather than at build time during a contract verification step.

### 2. Parallel Test Execution
TestNG supports concurrent test groups. The integration tests are currently sequential to avoid shared-state issues with the seeded collection. A production suite would isolate state per test class (separate collections or unique prefixes) to enable parallelism and cut suite runtime.

### 3. Token Lifetime Management
The SUT's JWT access token has a 60-second TTL (`auth.config.js`). The current suite addresses this by calling `DatabaseSeeder.refreshAllTokens()` in a `@BeforeClass` hook inherited by all test classes, ensuring each class begins with a fresh set of tokens. In production, a `TokenManager` would additionally monitor token age mid-class and re-authenticate proactively, rather than relying on class boundaries.

A dedicated test for the **expired access token path** is still absent. Verifying the `401 "Unauthorized! Access Token was expired!"` response requires either waiting >60 s or using a very short expiry in a dedicated test environment; neither is practical without clock-manipulation support.

### 4. Schema Validation
Add JSON Schema validation (e.g., via REST Assured's `matchesJsonSchemaInClasspath`) for every response shape. This catches accidental field additions/removals that don't break status codes but break consumers.

### 5. Test Data Isolation
The current seeder uses a single shared set of users. In a CI environment with parallel pipeline runs, this can cause conflicts. A production approach would either use unique run-scoped prefixes or dedicated databases per run.

### 6. SUT Startup Retry
`DatabaseSeeder.register()` now retries signup up to 3 times with a 2-second backoff, which handles the most common race condition. A production suite would additionally add a `GET /` health-poll loop inside `@BeforeSuite` (30 retries, 2 s each) so the seeder never attempts registration against an API that is not yet serving HTTP.

---

## Limitations of the Current Approach

- **No expired-token test** — the 60 s TTL makes it impractical without clock control; token-per-class refresh mitigates the operational risk but does not test the expiry path itself.
- **No load / stress testing** — the suite verifies correctness, not performance under concurrent requests.
- **No TLS / HTTPS testing** — the local Docker setup runs plain HTTP; mutual TLS or certificate validation is not covered.
- **Mongo version sensitivity** — `findByIdAndRemove` (used in the SUT) is deprecated in Mongoose 7+. The test suite uses the native driver and is unaffected, but the SUT may emit deprecation warnings.
- **BUG-002 not covered by a dedicated test** — the `catchError` chaining defect in `authJwt.js` (which causes non-expired invalid tokens to return a plain-text body instead of JSON) is documented in the bug report but there is no automated assertion on the response body shape for the `401` non-expiry path. The existing `userBoard_invalidToken_returns401` only asserts the status code.

---

## Risks and Uncovered Edge Cases

| Edge case | Reason not covered | Mitigation in production |
|-----------|-------------------|--------------------------|
| Race condition on simultaneous signup with same username | Hard to reproduce deterministically without load tooling | Contract test + rate-limit test with k6 |
| Extremely large request bodies (> 1 MB tutorial content) | Out of scope for case study | Add payload size boundary tests |
| NoSQL injection via title field | The SUT uses Mongoose which parameterises queries; risk is low but not zero | Add a small fuzz test set on title/description fields |
| Refresh token reuse after revocation | No logout / revocation endpoint in current SUT | Add invalidation test if endpoint is introduced |
| MongoDB connection drop mid-test | Infrastructure failure; not a functional test concern | Add circuit-breaker + retry in `MongoConnection` for resilience |
| Non-expired invalid token returns plain-text body (BUG-002) | Documented; existing test only asserts 401 status | Add response body assertion for `Content-Type: application/json` on 401 responses |
