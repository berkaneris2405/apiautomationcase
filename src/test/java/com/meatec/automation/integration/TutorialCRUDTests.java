package com.meatec.automation.integration;

import com.meatec.automation.base.BaseTest;
import com.meatec.automation.db.DatabaseSeeder;
import com.meatec.automation.model.request.TutorialRequest;
import com.meatec.automation.utils.TestDataGenerator;
import io.restassured.response.Response;
import org.bson.Document;
import org.testng.annotations.Test;

import static org.hamcrest.Matchers.*;
import static org.testng.Assert.*;

public class TutorialCRUDTests extends BaseTest {

    @Test(description = "GET all tutorials with user token returns 200 and non-empty array")
    public void getAll_userToken_returns200() {
        tutClient.findAll(userToken())
                 .then()
                 .statusCode(200)
                 .body("$", not(empty()));
    }

    @Test(description = "GET all tutorials with moderator token returns 200 and array with required fields")
    public void getAll_modToken_returns200() {
        tutClient.findAll(modToken())
                 .then()
                 .statusCode(200)
                 .body("$",         not(empty()))
                 .body("[0].id",    not(blankOrNullString()))
                 .body("[0].title", not(blankOrNullString()));
    }

    @Test(description = "GET all tutorials with admin token returns 200 and array with required fields")
    public void getAll_adminToken_returns200() {
        tutClient.findAll(adminToken())
                 .then()
                 .statusCode(200)
                 .body("$",         not(empty()))
                 .body("[0].id",    not(blankOrNullString()))
                 .body("[0].title", not(blankOrNullString()));
    }

    @Test(description = "GET all tutorials without token returns 403")
    public void getAll_noToken_returns403() {
        tutClient.findAllNoToken()
                 .then()
                 .statusCode(403)
                 .body("message", containsStringIgnoringCase("No token"));
    }

    @Test(description = "GET all tutorials with title filter returns matching results")
    public void getAll_titleFilter_returnsMatchingResults() {
        tutClient.findAllByTitle(userToken(), "Published")
                 .then()
                 .statusCode(200)
                 .body("$", not(empty()))
                 .body("[0].title", containsStringIgnoringCase("Published"));
    }

    @Test(description = "GET all tutorials with title filter that matches nothing returns empty array")
    public void getAll_titleFilter_noMatch_returnsEmptyArray() {
        tutClient.findAllByTitle(userToken(), "ZZZ_NOMATCH_XYZ_99999")
                 .then()
                 .statusCode(200)
                 .body("$", empty());
    }

    @Test(description = "GET published tutorials returns only published documents")
    public void getPublished_returnsOnlyPublished() {
        tutClient.findAllPublished(userToken())
                 .then()
                 .statusCode(200)
                 .body("$", not(empty()))
                 .body("published", everyItem(equalTo(true)));
    }

    @Test(description = "GET published tutorials without token returns 403")
    public void getPublished_noToken_returns403() {
        tutClient.findPublishedNoToken()
                 .then()
                 .statusCode(403);
    }

    @Test(description = "GET tutorial by valid id returns the correct document")
    public void getById_validId_returnsCorrectTutorial() {
        String id = DatabaseSeeder.publishedTutorialId;
        tutClient.findById(userToken(), id)
                 .then()
                 .statusCode(200)
                 .body("id",    equalTo(id))
                 .body("title", equalTo("Seed: Published Tutorial"));
    }

    @Test(description = "GET tutorial by valid-format but non-existent id returns 404")
    public void getById_nonExistentId_returns404() {
        tutClient.findById(userToken(), "000000000000000000000000")
                 .then()
                 .statusCode(404);
    }

    @Test(description = "GET tutorial by malformed (non-ObjectId) id returns 500 — Mongoose CastError")
    public void getById_malformedId_returns500() {
        // "abc" is not a valid 24-hex ObjectId; Mongoose throws a CastError → 500
        tutClient.findById(userToken(), "abc")
                 .then()
                 .statusCode(500);
    }

    @Test(description = "GET tutorial by id without token returns 403")
    public void getById_noToken_returns403() {
        tutClient.findByIdNoToken(DatabaseSeeder.publishedTutorialId)
                 .then()
                 .statusCode(403);
    }

    @Test(description = "POST tutorial with moderator token persists document in MongoDB")
    public void create_modToken_persistsInDb() {
        TutorialRequest body = new TutorialRequest("Mod Created Tutorial", "Created by mod", false);

        Response resp = tutClient.create(modToken(), body)
                                 .then()
                                 .statusCode(200)
                                 .body("id",    not(blankOrNullString()))
                                 .body("title", equalTo("Mod Created Tutorial"))
                                 .extract().response();

        String id = resp.jsonPath().getString("id");

        // DB verification
        Document doc = DatabaseSeeder.getTutorialFromDb(id);
        assertNotNull(doc, "Tutorial must be present in MongoDB after POST");
        assertEquals(doc.getString("title"), "Mod Created Tutorial");
        assertEquals(doc.getString("description"), "Created by mod");
        assertFalse(doc.getBoolean("published"), "published flag must be false");
    }

    @Test(description = "POST tutorial with admin token returns 200 and correct body")
    public void create_adminToken_returns200() {
        TutorialRequest body = TestDataGenerator.publishedTutorial();
        tutClient.create(adminToken(), body)
                 .then()
                 .statusCode(200)
                 .body("id",        not(blankOrNullString()))
                 .body("published", equalTo(true));
    }

    @Test(description = "POST tutorial without title returns 400")
    public void create_missingTitle_returns400() {
        TutorialRequest body = new TutorialRequest(null, "no title", false);
        tutClient.create(adminToken(), body)
                 .then()
                 .statusCode(400);
    }

    @Test(description = "POST tutorial with user token is forbidden — returns 403")
    public void create_userToken_returns403() {
        tutClient.create(userToken(), TestDataGenerator.randomTutorial())
                 .then()
                 .statusCode(403);
    }

    @Test(description = "POST tutorial without token returns 403")
    public void create_noToken_returns403() {
        tutClient.createNoToken(TestDataGenerator.randomTutorial())
                 .then()
                 .statusCode(403);
    }

    // INTENTIONAL BUG in PUT /api/tutorials/:id:
    // tutorial.controller.js passes undefined to findByIdAndUpdate(id, undefined, ...).
    // MongoDB receives no changes; the API returns 200 but the document is unchanged.
    // The tests below expose this defect.

    @Test(description = "PUT tutorial with moderator token returns 200 success message")
    public void update_modToken_returns200Message() {
        TutorialRequest update = new TutorialRequest("UPDATED Title", "UPDATED Description", true);
        tutClient.update(modToken(), DatabaseSeeder.unpublishedTutorialId, update)
                 .then()
                 .statusCode(200)
                 .body("message", containsStringIgnoringCase("updated successfully"));
    }

    @Test(description = "PUT tutorial — DB verification exposes the defect: data NOT actually updated")
    public void update_verifyDbState_exposesBug() {
        String id = DatabaseSeeder.unpublishedTutorialId;
        Document before = DatabaseSeeder.getTutorialFromDb(id);
        String originalTitle = before.getString("title");

        TutorialRequest update = new TutorialRequest("Should Be This Title", "Should Be This Desc", true);
        tutClient.update(modToken(), id, update)
                 .then()
                 .statusCode(200)
                 .body("message", containsStringIgnoringCase("updated successfully"));

        // DB verification
        Document after = DatabaseSeeder.getTutorialFromDb(id);

        // BUG: these assertions FAIL because the controller passes `undefined`
        // as the update body to findByIdAndUpdate().
        // The test is intentionally written to detect the defect.
        assertEquals(after.getString("title"), "Should Be This Title",
            "[BUG] Title was NOT updated in MongoDB despite 200 response");
        assertEquals(after.getString("description"), "Should Be This Desc",
            "[BUG] Description was NOT updated in MongoDB despite 200 response");
        assertTrue(after.getBoolean("published"),
            "[BUG] Published flag was NOT updated in MongoDB despite 200 response");
    }

    @Test(description = "PUT tutorial with user token is forbidden — returns 403")
    public void update_userToken_returns403() {
        tutClient.update(userToken(), DatabaseSeeder.publishedTutorialId,
                         new TutorialRequest("Hacker", "tries to update", true))
                 .then()
                 .statusCode(403);
    }

    @Test(description = "PUT non-existent tutorial returns 404")
    public void update_nonExistentId_returns404() {
        tutClient.update(adminToken(), "000000000000000000000000",
                         new TutorialRequest("Ghost", "nobody", false))
                 .then()
                 .statusCode(404);
    }

    @Test(description = "DELETE tutorial by id with admin token removes document from MongoDB")
    public void deleteById_adminToken_removesFromDb() {
        // Create a fresh tutorial to delete (so seeded ones stay available for other tests)
        String id = tutClient.create(adminToken(), new TutorialRequest("To Be Deleted", "delete me", false))
                             .then()
                             .statusCode(200)
                             .extract()
                             .path("id");

        long countBefore = DatabaseSeeder.countTutorials();

        tutClient.deleteById(adminToken(), id)
                 .then()
                 .statusCode(200)
                 .body("message", containsStringIgnoringCase("deleted successfully"));

        // DB verification
        Document doc = DatabaseSeeder.getTutorialFromDb(id);
        assertNull(doc, "Tutorial document must be removed from MongoDB after DELETE");
        assertEquals(DatabaseSeeder.countTutorials(), countBefore - 1, "Tutorial count must decrease by 1");
    }

    @Test(description = "DELETE tutorial with moderator token is forbidden — returns 403")
    public void deleteById_modToken_returns403() {
        tutClient.deleteById(modToken(), DatabaseSeeder.publishedTutorialId)
                 .then()
                 .statusCode(403);
    }

    @Test(description = "DELETE tutorial with user token is forbidden — returns 403")
    public void deleteById_userToken_returns403() {
        tutClient.deleteById(userToken(), DatabaseSeeder.publishedTutorialId)
                 .then()
                 .statusCode(403);
    }

    @Test(description = "DELETE tutorial by non-existent id returns 404")
    public void deleteById_nonExistentId_returns404() {
        tutClient.deleteById(adminToken(), "000000000000000000000000")
                 .then()
                 .statusCode(404);
    }

    @Test(description = "DELETE all tutorials with moderator token is forbidden",
          priority = 10)
    public void deleteAll_modToken_returns403() {
        tutClient.deleteAll(modToken())
                 .then()
                 .statusCode(403);
    }

    @Test(description = "DELETE all tutorials with admin token removes every document",
          priority = 20)  // must run last
    public void deleteAll_adminToken_clearsCollection() {
        long countBefore = DatabaseSeeder.countTutorials();
        assertTrue(countBefore > 0, "Pre-condition: at least one tutorial must exist");

        tutClient.deleteAll(adminToken())
                 .then()
                 .statusCode(200)
                 .body("message", containsStringIgnoringCase("deleted successfully"));

        // DB verification
        assertEquals(DatabaseSeeder.countTutorials(), 0L,
                "All tutorials must be removed from MongoDB after DELETE /api/tutorials");
    }
}
