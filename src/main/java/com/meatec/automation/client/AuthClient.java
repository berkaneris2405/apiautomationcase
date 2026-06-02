package com.meatec.automation.client;

import com.meatec.automation.config.EnvironmentConfig;
import com.meatec.automation.model.request.LoginRequest;
import com.meatec.automation.model.request.SignupRequest;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;

import java.util.Map;

import static io.restassured.RestAssured.given;

public class AuthClient {

    private final RequestSpecification baseSpec;

    public AuthClient() {
        this.baseSpec = given()
                .baseUri(EnvironmentConfig.BASE_URL)
                .contentType("application/json")
                .log().ifValidationFails();
    }

    public Response signup(SignupRequest request) {
        return given(baseSpec)
                .body(request)
                .post("/api/auth/signup");
    }

    public Response signin(LoginRequest request) {
        return given(baseSpec)
                .body(request)
                .post("/api/auth/signin");
    }

    public Response signin(String username, String password) {
        return signin(new LoginRequest(username, password));
    }

    public Response refreshToken(String refreshToken) {
        return given(baseSpec)
                .body(Map.of("refreshToken", refreshToken))
                .post("/api/auth/refreshtoken");
    }
}
