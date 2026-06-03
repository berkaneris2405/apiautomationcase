# Bug Report — MEAtec API Case Study

---

## BUG-001 — PUT /api/tutorials/:id Does Not Persist Changes to the Database

| Field | Value |
|-------|-------|
| **Severity** | Critical |
| **Priority** | P1 |
| **Status** | Open |
| **Affected Endpoint** | `PUT /api/tutorials/:id` |
| **Reporter** | QA Candidate |
| **Date** | 2026-06-01 |

---

### Description

The `PUT /api/tutorials/:id` endpoint accepts a request body, returns HTTP 200 with the message `"Tutorial was updated successfully."`, but **does not persist any of the supplied changes** to MongoDB. The underlying document remains in its original state after every PUT call.

---

### Root Cause (code analysis)

In `app/controllers/tutorial.controller.js`, the `update` function passes `undefined` as the update document to Mongoose:

```javascript
// Line 83 — tutorial.controller.js
Tutorial.findByIdAndUpdate(id, undefined, { useFindAndModify: false })
```

The second argument of `findByIdAndUpdate` should be `req.body` (the incoming request payload). Because it is `undefined`, MongoDB receives no changes and the document is left unchanged. Mongoose still resolves the promise successfully (the document was "found"), so the success message is returned despite no data being written.

---

### Steps to Reproduce

**Prerequisites:** Docker Compose stack running; a tutorial with `id = <TUTORIAL_ID>` exists in the database.

1. Sign in as a moderator or admin to obtain an access token:

```http
POST /api/auth/signin
Content-Type: application/json

{
  "username": "test_mod_meatec",
  "password": "Test@Mod123"
}
```

Response (200):
```json
{
  "accessToken": "<JWT_TOKEN>",
  ...
}
```

2. Send a PUT request to update the tutorial title and description:

```http
PUT /api/tutorials/<TUTORIAL_ID>
Content-Type: application/json
x-access-token: <JWT_TOKEN>

{
  "title": "New Title",
  "description": "New Description",
  "published": true
}
```

3. Observe the response:

```json
HTTP/1.1 200 OK

{
  "message": "Tutorial was updated successfully."
}
```

4. Retrieve the same tutorial to verify changes:

```http
GET /api/tutorials/<TUTORIAL_ID>
x-access-token: <JWT_TOKEN>
```

5. Observe the GET response — the `title`, `description`, and `published` fields are **identical to the original values**:

```json
HTTP/1.1 200 OK

{
  "id": "<TUTORIAL_ID>",
  "title": "Original Title",       ← unchanged
  "description": "Original Desc",  ← unchanged
  "published": false,              ← unchanged
  ...
}
```

6. Alternatively, query MongoDB directly:

```javascript
db.tutorials.findOne({ _id: ObjectId("<TUTORIAL_ID>") })
// title, description, published all remain at original values
```

---

### Expected Behaviour

`PUT /api/tutorials/:id` should update the document in MongoDB with the fields supplied in the request body. A subsequent `GET` on the same ID must return the updated values.

### Actual Behaviour

The API responds with `200 "Tutorial was updated successfully."` but the document in MongoDB is not modified. Any subsequent read returns the original data.

---

### Automated Test Evidence

The following test in `TutorialCRUDTests` reproduces this defect:

```java
@Test(description = "PUT tutorial — DB verification exposes the defect: data NOT actually updated")
public void update_verifyDbState_exposesBug() {
    String id = DatabaseSeeder.unpublishedTutorialId;

    TutorialRequest update = new TutorialRequest("Should Be This Title", "Should Be This Desc", true);
    tutClient.update(modToken(), id, update)
             .then()
             .statusCode(200)
             .body("message", containsStringIgnoringCase("updated successfully"));

    Document after = DatabaseSeeder.getTutorialFromDb(id);

    // These assertions FAIL — the DB document was not changed
    assertEquals(after.getString("title"), "Should Be This Title");   // FAILS
    assertEquals(after.getString("description"), "Should Be This Desc"); // FAILS
    assertTrue(after.getBoolean("published"));                           // FAILS
}
```

**Failure message:**
```
expected [Should Be This Title] but found [Seed: Unpublished Tutorial]
```

The same defect surfaces in:
- `UserJourneyE2ETests.step6_updateExposesDefect`
- `AdminWorkflowE2ETests.lifecycle_step4_modUpdateExposesBug`
- `AdminWorkflowE2ETests.lifecycle_step5_notInPublishedList` (cascade: tutorial absent from published list even after attempting to set `published: true`)

---

### Suggested Fix

Replace `undefined` with `req.body` in the controller:

```javascript
// app/controllers/tutorial.controller.js — line 83
Tutorial.findByIdAndUpdate(id, req.body, { useFindAndModify: false })
```

---

### Impact

- Any client or consumer of the API relying on `PUT` to update tutorial data will silently receive a success response while data remains stale.
- The `published` flag cannot be changed via the API, blocking the intended workflow of publishing content.
- The `/api/tutorials/published` filtered list will always show the state at creation time.
- The `updatedAt` timestamp is **never modified** after creation because no update document is passed to Mongoose. Clients that poll `updatedAt` to detect changes (e.g., caches, feed consumers) will never observe a change and will treat every tutorial as perpetually unmodified.

---

## BUG-002 — Non-Expired JWT Errors Return 401 Without a Response Body

| Field | Value |
|-------|-------|
| **Severity** | Low |
| **Priority** | P3 |
| **Status** | Open |
| **Affected Endpoints** | All JWT-protected endpoints (`/api/tutorials/*`, `/api/test/user`, `/api/test/mod`, `/api/test/admin`) |
| **Reporter** | QA Candidate |
| **Date** | 2026-06-02 |

---

### Description

When a JWT is invalid for any reason **other than expiry** (e.g., tampered signature, wrong secret, malformed token), the `catchError` helper in `app/middlewares/authJwt.js` attempts to chain two response methods on the same object, but only the first one takes effect. As a result, the client receives a **401 status code with an empty body** instead of the documented `{ "message": "Unauthorized!" }` JSON object.

---

### Root Cause (code analysis)

```javascript
// app/middlewares/authJwt.js
const catchError = (err, res) => {
  if (err instanceof TokenExpiredError) {
    return res.status(401).send({ message: "Unauthorized! Access Token was expired!" });
  }
  // BUG: res.sendStatus(401) already sends the response and closes the write stream.
  // The chained .send({ message: "Unauthorized!" }) is a no-op.
  return res.sendStatus(401).send({ message: "Unauthorized!" });
};
```

`res.sendStatus(status)` is a shorthand that sets the status code **and** sends the status message as the body, finalising the response. Any subsequent `.send()` call on an already-sent response is silently dropped by Express.

**Expired token path** (correct): `res.status(401).send({ ... })` — sets code without sending, then sends JSON body.  
**Non-expired invalid token path** (buggy): `res.sendStatus(401)` — sends `"Unauthorized"` plain text and closes response; `.send(...)` is ignored.

---

### Steps to Reproduce

1. Call any protected endpoint with a tampered JWT (valid structure, invalid signature):

```http
GET /api/test/user
x-access-token: eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpZCI6ImZha2UiLCJpYXQiOjE3MDAwMDAwMDB9.INVALIDSIGNATURE
```

2. Observe the response:

```
HTTP/1.1 401 Unauthorized
Content-Type: text/plain

Unauthorized
```

---

### Expected Behaviour

```
HTTP/1.1 401 Unauthorized
Content-Type: application/json

{ "message": "Unauthorized!" }
```

---

### Actual Behaviour

Body is plain-text `"Unauthorized"` (Express default for `sendStatus`), not the JSON object. `Content-Type` is `text/plain` instead of `application/json`.

---

### Impact

- API consumers that parse the `message` field from the JSON body to display user-friendly errors will receive `undefined` or throw a parse error.
- Clients that check `Content-Type: application/json` before parsing will fail silently.
- The discrepancy between expired-token (correct JSON body) and invalid-token (empty/plain body) responses makes client-side error handling inconsistent.

---

### Suggested Fix

Replace `sendStatus` with `status(...).send(...)` to match the expired-token branch:

```javascript
// app/middlewares/authJwt.js
const catchError = (err, res) => {
  if (err instanceof TokenExpiredError) {
    return res.status(401).send({ message: "Unauthorized! Access Token was expired!" });
  }
  return res.status(401).send({ message: "Unauthorized!" });
};
```
