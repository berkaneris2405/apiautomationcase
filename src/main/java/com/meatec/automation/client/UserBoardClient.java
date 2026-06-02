package com.meatec.automation.client;

import com.meatec.automation.config.EnvironmentConfig;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;

import static io.restassured.RestAssured.given;

public class UserBoardClient {

    private static final String TOKEN_HEADER = "x-access-token";
    private final RequestSpecification baseSpec;

    public UserBoardClient() {
        this.baseSpec = given()
                .baseUri(EnvironmentConfig.BASE_URL)
                .log().ifValidationFails();
    }

    public Response allAccess() {
        return given(baseSpec).get("/api/test/all");
    }

    public Response userBoard(String token) {
        return given(baseSpec).header(TOKEN_HEADER, token).get("/api/test/user");
    }

    public Response userBoardNoToken() {
        return given(baseSpec).get("/api/test/user");
    }

    public Response modBoard(String token) {
        return given(baseSpec).header(TOKEN_HEADER, token).get("/api/test/mod");
    }

    public Response modBoardNoToken() {
        return given(baseSpec).get("/api/test/mod");
    }

    public Response adminBoard(String token) {
        return given(baseSpec).header(TOKEN_HEADER, token).get("/api/test/admin");
    }

    public Response adminBoardNoToken() {
        return given(baseSpec).get("/api/test/admin");
    }
}
