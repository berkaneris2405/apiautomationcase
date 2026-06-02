package com.meatec.automation.db;

import com.meatec.automation.client.AuthClient;
import com.meatec.automation.client.TutorialClient;
import com.meatec.automation.config.MongoConnection;
import com.meatec.automation.model.request.LoginRequest;
import com.meatec.automation.model.request.SignupRequest;
import com.meatec.automation.model.request.TutorialRequest;
import com.meatec.automation.model.response.LoginResponse;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import io.restassured.response.Response;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Task 2 — Test Setup Script.
 *
 * Responsibilities:
 *  1. Drop test collections (users, tutorials, refreshtokens) for a clean slate.
 *     Roles collection is preserved — the SUT seeds it on first boot.
 *  2. Re-create three deterministic test users (one per role) via the API.
 *  3. Sign in each user and expose their tokens via public static fields.
 *  4. Seed a fixed set of tutorials (published + unpublished) via the API.
 *
 * Idempotency: because collections are dropped first, calling seed() multiple
 * times always results in the same baseline state.
 */
public class DatabaseSeeder {

    private static final Logger log = LoggerFactory.getLogger(DatabaseSeeder.class);

    public static final String USER_USERNAME  = "test_user_meatec";
    public static final String USER_EMAIL     = "testuser@meatec.io";
    public static final String USER_PASSWORD  = "Test@User123";

    public static final String MOD_USERNAME   = "test_mod_meatec";
    public static final String MOD_EMAIL      = "testmod@meatec.io";
    public static final String MOD_PASSWORD   = "Test@Mod123";

    public static final String ADMIN_USERNAME = "test_admin_meatec";
    public static final String ADMIN_EMAIL    = "testadmin@meatec.io";
    public static final String ADMIN_PASSWORD = "Test@Admin123";

    public static String userAccessToken;
    public static String userRefreshToken;

    public static String modAccessToken;
    public static String modRefreshToken;

    public static String adminAccessToken;
    public static String adminRefreshToken;

    public static String publishedTutorialId;
    public static String unpublishedTutorialId;

    private final AuthClient     authClient = new AuthClient();
    private final TutorialClient tutClient  = new TutorialClient();

    /**
     * Full seeding pipeline.  Safe to call multiple times.
     */
    public void seed() {
        log.info("=== DatabaseSeeder: starting baseline setup ===");
        resetCollections();
        registerUsers();
        authenticateUsers();
        seedTutorials();
        log.info("=== DatabaseSeeder: baseline ready ===");
    }

    /**
     * Re-authenticates all three seeded users and updates the static token fields.
     *
     * <p>Called from {@code BaseTest.@BeforeClass} before each test class so that
     * tokens never age beyond the SUT's 60-second JWT TTL, regardless of how long
     * earlier test classes take to complete.</p>
     */
    public static void refreshAllTokens() {
        log.info("Refreshing tokens for all seeded users");
        AuthClient auth = new AuthClient();

        LoginResponse u = signinStatic(auth, USER_USERNAME, USER_PASSWORD);
        userAccessToken  = u.getAccessToken();
        userRefreshToken = u.getRefreshToken();

        LoginResponse m = signinStatic(auth, MOD_USERNAME, MOD_PASSWORD);
        modAccessToken   = m.getAccessToken();
        modRefreshToken  = m.getRefreshToken();

        LoginResponse a = signinStatic(auth, ADMIN_USERNAME, ADMIN_PASSWORD);
        adminAccessToken  = a.getAccessToken();
        adminRefreshToken = a.getRefreshToken();

        log.info("Tokens refreshed for all three roles");
    }

    /** Static signin helper used by {@link #refreshAllTokens()}. */
    private static LoginResponse signinStatic(AuthClient auth, String username, String password) {
        return auth.signin(new LoginRequest(username, password))
                   .then()
                   .statusCode(200)
                   .extract()
                   .as(LoginResponse.class);
    }

    private void resetCollections() {
        MongoDatabase db = MongoConnection.getDatabase();
        for (String col : List.of("users", "tutorials", "refreshtokens")) {
            db.getCollection(col).drop();
            log.info("Dropped collection: {}", col);
        }
    }

    private void registerUsers() {
        register(new SignupRequest(USER_USERNAME,  USER_EMAIL,  USER_PASSWORD,  List.of("user")));
        register(new SignupRequest(MOD_USERNAME,   MOD_EMAIL,   MOD_PASSWORD,   List.of("moderator")));
        register(new SignupRequest(ADMIN_USERNAME, ADMIN_EMAIL, ADMIN_PASSWORD, List.of("admin")));
    }

    /**
     * Registers a user via the API with up to 3 attempts (2 s backoff).
     * Retrying guards against Docker Compose startup races where the API
     * accepts TCP connections but has not yet finished initialising.
     */
    private void register(SignupRequest req) {
        int maxAttempts = 3;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            Response resp = authClient.signup(req);
            if (resp.statusCode() == 200 || resp.statusCode() == 201) {
                log.info("Registered user: {}", req.getUsername());
                return;
            }
            if (attempt < maxAttempts) {
                log.warn("Signup attempt {}/{} failed for {} (HTTP {}) — retrying in 2 s",
                         attempt, maxAttempts, req.getUsername(), resp.statusCode());
                try { Thread.sleep(2_000); } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            } else {
                throw new IllegalStateException(
                    "Signup failed for " + req.getUsername() + " after " + maxAttempts
                    + " attempts: " + resp.statusCode() + " — " + resp.body().asString()
                );
            }
        }
    }

    private void authenticateUsers() {
        LoginResponse userLogin  = login(USER_USERNAME,  USER_PASSWORD);
        LoginResponse modLogin   = login(MOD_USERNAME,   MOD_PASSWORD);
        LoginResponse adminLogin = login(ADMIN_USERNAME, ADMIN_PASSWORD);

        userAccessToken  = userLogin.getAccessToken();
        userRefreshToken = userLogin.getRefreshToken();

        modAccessToken   = modLogin.getAccessToken();
        modRefreshToken  = modLogin.getRefreshToken();

        adminAccessToken  = adminLogin.getAccessToken();
        adminRefreshToken = adminLogin.getRefreshToken();

        log.info("Tokens obtained for all three roles");
    }

    private LoginResponse login(String username, String password) {
        return authClient.signin(new LoginRequest(username, password))
                         .then()
                         .statusCode(200)
                         .extract()
                         .as(LoginResponse.class);
    }

    private void seedTutorials() {
        publishedTutorialId = createTutorial(
            new TutorialRequest("Seed: Published Tutorial", "A published tutorial seeded for tests.", true)
        );
        unpublishedTutorialId = createTutorial(
            new TutorialRequest("Seed: Unpublished Tutorial", "An unpublished tutorial seeded for tests.", false)
        );
        log.info("Seeded tutorials — published: {}, unpublished: {}",
                 publishedTutorialId, unpublishedTutorialId);
    }

    private String createTutorial(TutorialRequest req) {
        return tutClient.create(adminAccessToken, req)
                        .then()
                        .statusCode(200)
                        .extract()
                        .path("id");
    }

    /** Reads the tutorial document from MongoDB by string ID (for DB assertions). */
    public static Document getTutorialFromDb(String id) {
        MongoCollection<Document> col = MongoConnection.getDatabase().getCollection("tutorials");
        return col.find(new Document("_id", new org.bson.types.ObjectId(id))).first();
    }

    /** Returns current count of documents in tutorials collection. */
    public static long countTutorials() {
        return MongoConnection.getDatabase().getCollection("tutorials").countDocuments();
    }
}
