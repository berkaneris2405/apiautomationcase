package com.meatec.automation.integration;

import com.meatec.automation.base.BaseTest;
import org.testng.annotations.Test;

import static org.hamcrest.Matchers.*;


public class AuthorizationRBACTests extends BaseTest {

    @Test(description = "Public board is accessible without any token")
    public void publicBoard_noToken_returns200() {
        boardClient.allAccess()
                   .then()
                   .statusCode(200)
                   .body(not(blankOrNullString()));
    }

    @Test(description = "User board accessible with user token")
    public void userBoard_userToken_returns200() {
        boardClient.userBoard(userToken())
                   .then()
                   .statusCode(200);
    }

    @Test(description = "User board accessible with moderator token (moderator >= user)")
    public void userBoard_modToken_returns200() {
        boardClient.userBoard(modToken())
                   .then()
                   .statusCode(200);
    }

    @Test(description = "User board accessible with admin token (admin >= user)")
    public void userBoard_adminToken_returns200() {
        boardClient.userBoard(adminToken())
                   .then()
                   .statusCode(200);
    }

    @Test(description = "User board without token returns 403")
    public void userBoard_noToken_returns403() {
        boardClient.userBoardNoToken()
                   .then()
                   .statusCode(403)
                   .body("message", containsStringIgnoringCase("No token"));
    }

    @Test(description = "User board with invalid token returns 401")
    public void userBoard_invalidToken_returns401() {
        boardClient.userBoard("invalid.jwt.token")
                   .then()
                   .statusCode(401);
    }

    @Test(description = "Mod board accessible with moderator token")
    public void modBoard_modToken_returns200() {
        boardClient.modBoard(modToken())
                   .then()
                   .statusCode(200);
    }

    @Test(description = "Mod board with admin token returns 403 — /api/test/mod uses isModerator (not isModeratorOrAdmin)")
    public void modBoard_adminToken_returns403() {
        boardClient.modBoard(adminToken())
                   .then()
                   .statusCode(403);
    }

    @Test(description = "Mod board forbidden for user role — returns 403")
    public void modBoard_userToken_returns403() {
        boardClient.modBoard(userToken())
                   .then()
                   .statusCode(403)
                   .body("message", containsStringIgnoringCase("Moderator"));
    }

    @Test(description = "Mod board without token returns 403")
    public void modBoard_noToken_returns403() {
        boardClient.modBoardNoToken()
                   .then()
                   .statusCode(403);
    }

    @Test(description = "Admin board accessible with admin token")
    public void adminBoard_adminToken_returns200() {
        boardClient.adminBoard(adminToken())
                   .then()
                   .statusCode(200);
    }

    @Test(description = "Admin board forbidden for moderator role — returns 403")
    public void adminBoard_modToken_returns403() {
        boardClient.adminBoard(modToken())
                   .then()
                   .statusCode(403)
                   .body("message", containsStringIgnoringCase("Admin"));
    }

    @Test(description = "Admin board forbidden for user role — returns 403")
    public void adminBoard_userToken_returns403() {
        boardClient.adminBoard(userToken())
                   .then()
                   .statusCode(403)
                   .body("message", containsStringIgnoringCase("Admin"));
    }

    @Test(description = "Admin board without token returns 403")
    public void adminBoard_noToken_returns403() {
        boardClient.adminBoardNoToken()
                   .then()
                   .statusCode(403);
    }
}
