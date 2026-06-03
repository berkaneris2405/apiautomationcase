package com.meatec.automation.base;

import com.meatec.automation.client.AuthClient;
import com.meatec.automation.client.TutorialClient;
import com.meatec.automation.client.UserBoardClient;
import com.meatec.automation.config.EnvironmentConfig;
import com.meatec.automation.db.DatabaseSeeder;
import io.restassured.RestAssured;
import io.restassured.config.ObjectMapperConfig;
import io.restassured.config.RestAssuredConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeSuite;

/**
 * Base class for all test classes.
 * {@code @BeforeSuite} seeds the database once; {@code @BeforeClass} refreshes
 * tokens before each class to stay within the SUT's 60-second JWT TTL.
 */
public abstract class BaseTest {

    protected static final Logger log = LoggerFactory.getLogger(BaseTest.class);

    protected final AuthClient      authClient   = new AuthClient();
    protected final TutorialClient  tutClient    = new TutorialClient();
    protected final UserBoardClient boardClient  = new UserBoardClient();

    @BeforeSuite(alwaysRun = true)
    public void globalSetup() {
        log.info("--- Global test setup starting ---");
        log.info("Base URL : {}", EnvironmentConfig.BASE_URL);
        log.info("Mongo URI: {}", EnvironmentConfig.MONGO_URI);

        RestAssured.config = RestAssuredConfig.config().objectMapperConfig(
                new ObjectMapperConfig().jackson2ObjectMapperFactory((cls, charset) ->
                        new com.fasterxml.jackson.databind.ObjectMapper()
                )
        );
        RestAssured.baseURI = EnvironmentConfig.BASE_URL;
        RestAssured.enableLoggingOfRequestAndResponseIfValidationFails();

        new DatabaseSeeder().seed();

        log.info("--- Global test setup complete ---");
    }

    /**
     * Re-authenticates all three seeded users before every test class runs.
     *
     * <p>The SUT's access token TTL is 60 seconds. With 5 test classes and
     * database round-trips the total suite runtime can easily exceed that
     * window. Refreshing tokens per-class guarantees that no class ever
     * starts with an expired token, eliminating cascading 401 failures.</p>
     */
    @BeforeClass(alwaysRun = true)
    public void refreshTokensBeforeClass() {
        DatabaseSeeder.refreshAllTokens();
    }


    protected String userToken()  { return DatabaseSeeder.userAccessToken; }
    protected String modToken()   { return DatabaseSeeder.modAccessToken; }
    protected String adminToken() { return DatabaseSeeder.adminAccessToken; }
}
