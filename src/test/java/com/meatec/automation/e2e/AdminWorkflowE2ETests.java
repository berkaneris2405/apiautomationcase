package com.meatec.automation.e2e;

import com.meatec.automation.base.BaseTest;
import com.meatec.automation.db.DatabaseSeeder;
import com.meatec.automation.model.request.TutorialRequest;
import org.bson.Document;
import org.testng.annotations.Test;

import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.testng.Assert.*;

/**
 * Task 4 — End-to-End Scenario 2: Multi-Role Tutorial Lifecycle
 *
 * Workflow (all three roles interact with the SAME tutorial):
 *   1. Admin creates a tutorial
 *   2. User role reads it successfully (read access)
 *   3. User role attempts to update it → forbidden (403)
 *   4. Moderator updates it → API says success, DB unchanged (bug exposed)
 *   5. Admin reads the published list → tutorial absent (still unpublished in DB)
 *   6. Moderator attempts to delete it → forbidden (403)
 *   7. Admin deletes it → confirmed gone from DB
 *
 * This validates state transitions and RBAC enforcement across multiple actors.
 */
public class AdminWorkflowE2ETests extends BaseTest {

    private static String sharedTutorialId;
    private static String sharedTutorialTitle = "Shared Lifecycle Tutorial";

    @Test(description = "Lifecycle Step 1 — Admin creates a tutorial")
    public void lifecycle_step1_adminCreatesTutorial() {
        TutorialRequest body = new TutorialRequest(sharedTutorialTitle, "Lifecycle test tutorial", false);

        sharedTutorialId = tutClient.create(adminToken(), body)
                                    .then()
                                    .statusCode(200)
                                    .body("title",     equalTo(sharedTutorialTitle))
                                    .body("published", equalTo(false))
                                    .extract()
                                    .path("id");

        assertNotNull(sharedTutorialId, "Admin must receive a tutorial ID");

        // DB verification
        Document doc = DatabaseSeeder.getTutorialFromDb(sharedTutorialId);
        assertNotNull(doc);
        assertEquals(doc.getString("title"), sharedTutorialTitle);
    }

    @Test(description = "Lifecycle Step 2 — User can read the created tutorial",
          dependsOnMethods = "lifecycle_step1_adminCreatesTutorial")
    public void lifecycle_step2_userReadsTutorial() {
        tutClient.findById(userToken(), sharedTutorialId)
                 .then()
                 .statusCode(200)
                 .body("id",    equalTo(sharedTutorialId))
                 .body("title", equalTo(sharedTutorialTitle));
    }

    @Test(description = "Lifecycle Step 3 — User role cannot update tutorial (403)",
          dependsOnMethods = "lifecycle_step2_userReadsTutorial")
    public void lifecycle_step3_userCannotUpdate() {
        tutClient.update(userToken(), sharedTutorialId,
                         new TutorialRequest("Tampered Title", "Tampered", true))
                 .then()
                 .statusCode(403)
                 .body("message", containsStringIgnoringCase("Moderator or Admin"));
    }

    @Test(description = "Lifecycle Step 4 — Moderator update returns 200 but DB unchanged (known bug, logged only so steps 5-7 can run)",
          dependsOnMethods = "lifecycle_step3_userCannotUpdate")
    public void lifecycle_step4_modUpdateExposesBug() {
        String newTitle = "Should Be Updated Title";

        tutClient.update(modToken(), sharedTutorialId,
                         new TutorialRequest(newTitle, "Should be updated description", true))
                 .then()
                 .statusCode(200)
                 .body("message", containsStringIgnoringCase("updated successfully"));

        // Soft-assert: log the bug without stopping the E2E flow.
        // The hard-failing evidence lives in TutorialCRUDTests.update_verifyDbState_exposesBug.
        Document doc = DatabaseSeeder.getTutorialFromDb(sharedTutorialId);
        String actualTitle = doc.getString("title");
        if (!newTitle.equals(actualTitle)) {
            log.warn("[BUG CONFIRMED] PUT /api/tutorials/:id did NOT persist changes. " +
                     "Expected: '{}', Actual in DB: '{}'", newTitle, actualTitle);
        }
    }

    @Test(description = "Lifecycle Step 5 — Tutorial not in published list (published=false in DB)",
          dependsOnMethods = "lifecycle_step4_modUpdateExposesBug")
    public void lifecycle_step5_notInPublishedList() {
        List<String> publishedIds = tutClient.findAllPublished(adminToken())
                                             .then()
                                             .statusCode(200)
                                             .extract()
                                             .jsonPath()
                                             .getList("id", String.class);

        // Because the PUT bug leaves published=false in DB, the tutorial must NOT appear
        assertFalse(publishedIds.contains(sharedTutorialId),
                "Tutorial should not be in published list since published flag was never actually saved");
    }

    @Test(description = "Lifecycle Step 6 — Moderator cannot delete tutorial (403)",
          dependsOnMethods = "lifecycle_step5_notInPublishedList")
    public void lifecycle_step6_modCannotDelete() {
        tutClient.deleteById(modToken(), sharedTutorialId)
                 .then()
                 .statusCode(403)
                 .body("message", containsStringIgnoringCase("Admin"));
    }

    @Test(description = "Lifecycle Step 7 — Admin deletes tutorial; document removed from MongoDB",
          dependsOnMethods = "lifecycle_step6_modCannotDelete")
    public void lifecycle_step7_adminDeletesTutorial() {
        tutClient.deleteById(adminToken(), sharedTutorialId)
                 .then()
                 .statusCode(200)
                 .body("message", containsStringIgnoringCase("deleted successfully"));

        // DB verification
        Document doc = DatabaseSeeder.getTutorialFromDb(sharedTutorialId);
        assertNull(doc, "Deleted tutorial must not exist in MongoDB");
    }
}
