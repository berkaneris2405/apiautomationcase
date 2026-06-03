package com.meatec.automation.e2e;

import com.meatec.automation.base.BaseTest;
import com.meatec.automation.client.AuthClient;
import com.meatec.automation.client.TutorialClient;
import com.meatec.automation.config.MongoConnection;
import com.meatec.automation.db.DatabaseSeeder;
import com.meatec.automation.model.request.LoginRequest;
import com.meatec.automation.model.request.SignupRequest;
import com.meatec.automation.model.request.TutorialRequest;
import com.meatec.automation.utils.TestDataGenerator;
import io.restassured.response.Response;
import org.bson.Document;
import org.testng.annotations.Test;

import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.testng.Assert.*;

/**
 * Task 4 — End-to-End Scenario 1: Full User Journey
 *
 * Workflow:
 *   1. A new moderator registers (signup)
 *   2. Moderator signs in → obtains tokens
 *   3. Moderator creates a tutorial → DB verified
 *   4. Moderator retrieves the tutorial by ID
 *   5. User role reads the published list → tutorial appears only after publish
 *   6. Moderator updates published flag → exposes the known PUT bug
 *   7. Token refresh → confirms refresh token still valid
 *
 * Each step depends on the previous one (sequential state machine).
 */
public class UserJourneyE2ETests extends BaseTest {

    private static String journeyUsername;
    private static String journeyPassword;
    private static String journeyAccessToken;
    private static String journeyRefreshToken;
    private static String createdTutorialId;

    private final AuthClient    auth = new AuthClient();
    private final TutorialClient tut = new TutorialClient();

    @Test(description = "E2E Step 1 — New moderator registers successfully")
    public void step1_signup() {
        journeyUsername = TestDataGenerator.randomUsername();
        journeyPassword = TestDataGenerator.randomPassword();
        String email    = TestDataGenerator.randomEmail();

        auth.signup(new SignupRequest(journeyUsername, email, journeyPassword, List.of("moderator")))
            .then()
            .statusCode(anyOf(is(200), is(201)))
            .body("message", containsStringIgnoringCase("registered successfully"));

        // DB check: user persisted
        Document userDoc = MongoConnection.getDatabase()
                .getCollection("users")
                .find(new Document("username", journeyUsername)).first();
        assertNotNull(userDoc, "New user must exist in MongoDB after signup");
    }

    @Test(description = "E2E Step 2 — Moderator signs in and receives valid tokens",
          dependsOnMethods = "step1_signup")
    public void step2_signin() {
        Response resp = auth.signin(new LoginRequest(journeyUsername, journeyPassword))
                            .then()
                            .statusCode(200)
                            .body("accessToken",  not(blankOrNullString()))
                            .body("refreshToken", not(blankOrNullString()))
                            .body("roles",        hasItem(containsStringIgnoringCase("moderator")))
                            .extract().response();

        journeyAccessToken  = resp.jsonPath().getString("accessToken");
        journeyRefreshToken = resp.jsonPath().getString("refreshToken");

        assertNotNull(journeyAccessToken,  "Access token must not be null");
        assertNotNull(journeyRefreshToken, "Refresh token must not be null");
    }

    @Test(description = "E2E Step 3 — Moderator creates a tutorial; DB persisted",
          dependsOnMethods = "step2_signin")
    public void step3_createTutorial() {
        TutorialRequest body = new TutorialRequest(
                "E2E Journey Tutorial", "Created during user journey test", false
        );

        Response resp = tut.create(journeyAccessToken, body)
                           .then()
                           .statusCode(200)
                           .body("id",        not(blankOrNullString()))
                           .body("title",     equalTo("E2E Journey Tutorial"))
                           .body("published", equalTo(false))
                           .extract().response();

        createdTutorialId = resp.jsonPath().getString("id");

        // DB verification
        Document doc = DatabaseSeeder.getTutorialFromDb(createdTutorialId);
        assertNotNull(doc, "Tutorial must be present in MongoDB");
        assertEquals(doc.getString("title"), "E2E Journey Tutorial");
        assertFalse(doc.getBoolean("published"));
    }

    @Test(description = "E2E Step 4 — User retrieves tutorial by ID with correct data",
          dependsOnMethods = "step3_createTutorial")
    public void step4_getById() {
        tut.findById(userToken(), createdTutorialId)
           .then()
           .statusCode(200)
           .body("id",        equalTo(createdTutorialId))
           .body("title",     equalTo("E2E Journey Tutorial"))
           .body("published", equalTo(false));
    }

    @Test(description = "E2E Step 5 — Unpublished tutorial does not appear in published list",
          dependsOnMethods = "step4_getById")
    public void step5_publishedListExcludesUnpublished() {
        List<String> publishedIds = tut.findAllPublished(userToken())
                                       .then()
                                       .statusCode(200)
                                       .extract()
                                       .jsonPath()
                                       .getList("id", String.class);

        assertFalse(publishedIds.contains(createdTutorialId),
                "Unpublished tutorial must NOT appear in /published list");
    }

    @Test(description = "E2E Step 6 — PUT returns success but DB is NOT updated (known defect, logged only so step 7 can run)",
          dependsOnMethods = "step5_publishedListExcludesUnpublished")
    public void step6_updateExposesDefect() {
        TutorialRequest update = new TutorialRequest("E2E Updated Title", "Updated desc", true);

        tut.update(journeyAccessToken, createdTutorialId, update)
           .then()
           .statusCode(200)
           .body("message", containsStringIgnoringCase("updated successfully"));

        // Soft-assert: log the bug without stopping the E2E flow.
        // The hard-failing evidence lives in TutorialCRUDTests.update_verifyDbState_exposesBug.
        Document doc = DatabaseSeeder.getTutorialFromDb(createdTutorialId);
        String actualTitle = doc.getString("title");
        if (!"E2E Updated Title".equals(actualTitle)) {
            log.warn("[BUG CONFIRMED] PUT /api/tutorials/:id did NOT persist changes. " +
                     "Expected title: 'E2E Updated Title', Actual in DB: '{}'", actualTitle);
        }
    }

    @Test(description = "E2E Step 7 — Refresh token still valid; new access token issued",
          dependsOnMethods = "step6_updateExposesDefect")
    public void step7_tokenRefresh() {
        String newAccessToken = auth.refreshToken(journeyRefreshToken)
                                    .then()
                                    .statusCode(200)
                                    .body("accessToken", not(blankOrNullString()))
                                    .extract()
                                    .jsonPath()
                                    .getString("accessToken");

        tut.findById(newAccessToken, createdTutorialId)
           .then()
           .statusCode(200);
    }
}
