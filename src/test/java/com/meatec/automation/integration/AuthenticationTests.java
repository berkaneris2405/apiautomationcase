package com.meatec.automation.integration;

import com.meatec.automation.base.BaseTest;
import com.meatec.automation.config.MongoConnection;
import com.meatec.automation.db.DatabaseSeeder;
import com.meatec.automation.model.request.LoginRequest;
import com.meatec.automation.model.request.SignupRequest;
import com.meatec.automation.utils.TestDataGenerator;
import io.restassured.response.Response;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.testng.annotations.Test;

import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.testng.Assert.*;


public class AuthenticationTests extends BaseTest {

    @Test(description = "Signup with valid data should register user successfully")
    public void signup_validData_returnsSuccess() {
        String username = TestDataGenerator.randomUsername();
        String email    = TestDataGenerator.randomEmail();
        String password = TestDataGenerator.randomPassword();

        authClient.signup(new SignupRequest(username, email, password, List.of("user")))
                  .then()
                  .statusCode(200)
                  .body("message", containsStringIgnoringCase("registered successfully"));

        // DB verification
        Document doc = MongoConnection.getDatabase().getCollection("users")
                           .find(new Document("username", username)).first();
        assertNotNull(doc, "User document must be persisted in MongoDB after signup");
        assertEquals(doc.getString("username"), username);
        assertEquals(doc.getString("email"), email);
        // password must be stored as a bcrypt hash, never plain text
        String storedPassword = doc.getString("password");
        assertTrue(storedPassword.startsWith("$2a$") || storedPassword.startsWith("$2b$"),
                   "Password must be stored as a bcrypt hash");
        assertNotEquals(storedPassword, password, "Password must not be stored in plain text");
        assertEquals(doc.getList("roles", Object.class).size(), 1,
                     "Exactly one role must be assigned on signup");
    }

    @Test(description = "Signup with default role (no roles field) should assign 'user' role")
    public void signup_noRolesField_defaultsToUserRole() {
        String username = TestDataGenerator.randomUsername();
        authClient.signup(new SignupRequest(username, TestDataGenerator.randomEmail(),
                                           TestDataGenerator.randomPassword(), null))
                  .then()
                  .statusCode(200)
                  .body("message", containsStringIgnoringCase("registered successfully"));

        // DB verification: one role assigned and it resolves to "user"
        Document userDoc = MongoConnection.getDatabase().getCollection("users")
                               .find(new Document("username", username)).first();
        assertNotNull(userDoc, "User must be persisted in MongoDB");
        List<ObjectId> roleIds = userDoc.getList("roles", ObjectId.class);
        assertEquals(roleIds.size(), 1, "Default signup must assign exactly one role");

        Document roleDoc = MongoConnection.getDatabase().getCollection("roles")
                               .find(new Document("_id", roleIds.get(0))).first();
        assertNotNull(roleDoc, "Role document must exist in the roles collection");
        assertEquals(roleDoc.getString("name"), "user", "Default role must resolve to 'user'");
    }

    @Test(description = "Signup with 'moderator' role should persist moderator role in DB")
    public void signup_withModeratorRole_persistsCorrectRole() {
        String username = TestDataGenerator.randomUsername();
        authClient.signup(new SignupRequest(username, TestDataGenerator.randomEmail(),
                                           TestDataGenerator.randomPassword(), List.of("moderator")))
                  .then()
                  .statusCode(200);

        // DB verification: role ObjectId resolves to "moderator"
        Document userDoc = MongoConnection.getDatabase().getCollection("users")
                               .find(new Document("username", username)).first();
        assertNotNull(userDoc, "User must be persisted in MongoDB");
        List<ObjectId> roleIds = userDoc.getList("roles", ObjectId.class);
        assertFalse(roleIds.isEmpty(), "User must have at least one role");

        Document roleDoc = MongoConnection.getDatabase().getCollection("roles")
                               .find(new Document("_id", roleIds.get(0))).first();
        assertNotNull(roleDoc, "Role document must exist in the roles collection");
        assertEquals(roleDoc.getString("name"), "moderator",
                     "Assigned role must resolve to 'moderator'");
    }

    @Test(description = "Signup with duplicate username should return error")
    public void signup_duplicateUsername_returnsError() {
        authClient.signup(new SignupRequest(
                DatabaseSeeder.USER_USERNAME,
                TestDataGenerator.randomEmail(),
                DatabaseSeeder.USER_PASSWORD,
                List.of("user")
        ))
                .then()
                .statusCode(400);

        // DB verification: original user still exists exactly once — no duplicate inserted
        long count = MongoConnection.getDatabase().getCollection("users")
                         .countDocuments(new Document("username", DatabaseSeeder.USER_USERNAME));
        assertEquals(count, 1L, "Duplicate signup must not insert a second user document");
    }

    @Test(description = "Signup with duplicate email should return error")
    public void signup_duplicateEmail_returnsError() {
        authClient.signup(new SignupRequest(
                TestDataGenerator.randomUsername(),
                DatabaseSeeder.USER_EMAIL,
                DatabaseSeeder.USER_PASSWORD,
                List.of("user")
        ))
                .then()
                .statusCode(400);

        // DB verification: no second document with the same email was inserted
        long count = MongoConnection.getDatabase().getCollection("users")
                         .countDocuments(new Document("email", DatabaseSeeder.USER_EMAIL));
        assertEquals(count, 1L, "Duplicate email signup must not insert a second user document");
    }

    @Test(description = "Signup with invalid role name should return 400")
    public void signup_invalidRole_returnsBadRequest() {
        String username = TestDataGenerator.randomUsername();
        authClient.signup(new SignupRequest(
                username,
                TestDataGenerator.randomEmail(),
                TestDataGenerator.randomPassword(),
                List.of("superuser")
        ))
                .then()
                .statusCode(400);

        // DB verification: no user document was created for the rejected signup
        Document doc = MongoConnection.getDatabase().getCollection("users")
                           .find(new Document("username", username)).first();
        assertNull(doc, "Rejected signup must not create a user document in MongoDB");
    }

    @Test(description = "Signup without username field is accepted by SUT — documents absence of required-field validation")
    public void signup_missingUsername_acceptedBySut() {
        // @JsonInclude(NON_NULL) omits the username key from the JSON body entirely.
        // req.body.username is undefined in the SUT; Mongoose findOne({ username: undefined })
        // returns null (no match), so the duplicate-check middleware passes through and
        // the signup controller persists the user with a null username, returning 200.
        // This documents a missing server-side validation: username is not marked required.
        authClient.signup(new SignupRequest(null, TestDataGenerator.randomEmail(),
                                           TestDataGenerator.randomPassword(), null))
                  .then()
                  .statusCode(200);
    }

    @Test(description = "Signin with valid credentials returns tokens and user info")
    public void signin_validCredentials_returnsTokens() {
        Response resp = authClient.signin(new LoginRequest(DatabaseSeeder.USER_USERNAME, DatabaseSeeder.USER_PASSWORD))
                  .then()
                  .statusCode(200)
                  .body("accessToken",  not(blankOrNullString()))
                  .body("refreshToken", not(blankOrNullString()))
                  .body("username",     equalTo(DatabaseSeeder.USER_USERNAME))
                  .body("roles",        not(empty()))
                  .extract().response();

        // DB verification: the exact refresh token returned in the response exists in MongoDB.
        // Querying by token value avoids a false mismatch when multiple tokens exist for the
        // same user (e.g. one created by @BeforeClass refreshAllTokens + one created here).
        String returnedRefreshToken = resp.jsonPath().getString("refreshToken");
        Document rtDoc = MongoConnection.getDatabase().getCollection("refreshtokens")
                             .find(new Document("token", returnedRefreshToken)).first();
        assertNotNull(rtDoc, "The refresh token returned in the response must be persisted in MongoDB");
        assertNotNull(rtDoc.getDate("expiryDate"), "Refresh token must have an expiry date set");
    }

    @Test(description = "Signin returns correct roles for admin user — SUT prefixes roles with ROLE_")
    public void signin_adminUser_returnsAdminRole() {
        authClient.signin(new LoginRequest(DatabaseSeeder.ADMIN_USERNAME, DatabaseSeeder.ADMIN_PASSWORD))
                  .then()
                  .statusCode(200)
                  .body("roles", hasItem(containsStringIgnoringCase("admin")));

        // DB verification: refresh token persisted for the admin user
        Document userDoc = MongoConnection.getDatabase().getCollection("users")
                               .find(new Document("username", DatabaseSeeder.ADMIN_USERNAME)).first();
        assertNotNull(userDoc);
        Document rtDoc = MongoConnection.getDatabase().getCollection("refreshtokens")
                             .find(new Document("user", userDoc.getObjectId("_id"))).first();
        assertNotNull(rtDoc, "Refresh token must be persisted in MongoDB for admin after signin");
    }

    @Test(description = "Signin with wrong password should return 401")
    public void signin_wrongPassword_returnsUnauthorized() {
        Document userDoc = MongoConnection.getDatabase().getCollection("users")
                               .find(new Document("username", DatabaseSeeder.USER_USERNAME)).first();
        assertNotNull(userDoc);
        ObjectId userId = userDoc.getObjectId("_id");

        long rtCountBefore = MongoConnection.getDatabase().getCollection("refreshtokens")
                                 .countDocuments(new Document("user", userId));

        authClient.signin(new LoginRequest(DatabaseSeeder.USER_USERNAME, "WrongPassword!999"))
                  .then()
                  .statusCode(401);

        // DB verification: failed login must not create a new refresh token
        long rtCountAfter = MongoConnection.getDatabase().getCollection("refreshtokens")
                                .countDocuments(new Document("user", userId));
        assertEquals(rtCountAfter, rtCountBefore,
                     "Failed login must not insert a new refresh token document");
    }

    @Test(description = "Signin with non-existent username should return 404")
    public void signin_unknownUsername_returnsNotFound() {
        authClient.signin(new LoginRequest("ghost_user_xyz_99", "anyPassword"))
                  .then()
                  .statusCode(404);

        // DB verification: the ghost user truly does not exist in MongoDB
        Document doc = MongoConnection.getDatabase().getCollection("users")
                           .find(new Document("username", "ghost_user_xyz_99")).first();
        assertNull(doc, "Ghost user must not exist in MongoDB — 404 is based on real DB state");
    }

    @Test(description = "Signin with empty password field should return error")
    public void signin_emptyPassword_returnsError() {
        authClient.signin(new LoginRequest(DatabaseSeeder.USER_USERNAME, ""))
                  .then()
                  .statusCode(401);
    }

    @Test(description = "Valid refresh token should issue a new access token")
    public void refreshToken_validToken_returnsNewAccessToken() {
        authClient.refreshToken(DatabaseSeeder.userRefreshToken)
                  .then()
                  .statusCode(200)
                  .body("accessToken",  not(blankOrNullString()))
                  .body("refreshToken", not(blankOrNullString()));

        // DB verification: the SUT does not rotate refresh tokens — the original token
        // must still exist in the refreshtokens collection with its expiry date intact
        Document rtDoc = MongoConnection.getDatabase().getCollection("refreshtokens")
                             .find(new Document("token", DatabaseSeeder.userRefreshToken)).first();
        assertNotNull(rtDoc, "Refresh token must still exist in DB after use (SUT does not rotate tokens)");
        assertNotNull(rtDoc.getDate("expiryDate"), "Token expiry date must be retained");
    }

    @Test(description = "Invalid / garbage refresh token should return 403")
    public void refreshToken_invalidToken_returnsForbidden() {
        authClient.refreshToken("this.is.not.a.valid.refresh.token")
                  .then()
                  .statusCode(403);
    }

    @Test(description = "Empty refresh token body should return error")
    public void refreshToken_emptyToken_returnsError() {
        authClient.refreshToken("")
                  .then()
                  .statusCode(403);
    }
}
