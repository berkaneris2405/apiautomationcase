package com.meatec.automation.client;

import com.meatec.automation.config.EnvironmentConfig;
import com.meatec.automation.model.request.TutorialRequest;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;

import static io.restassured.RestAssured.given;

public class TutorialClient {

    private static final String TOKEN_HEADER = "x-access-token";
    private final RequestSpecification baseSpec;

    public TutorialClient() {
        this.baseSpec = given()
                .baseUri(EnvironmentConfig.BASE_URL)
                .contentType("application/json")
                .log().ifValidationFails();
    }

    public Response findAll(String token) {
        return given(baseSpec)
                .header(TOKEN_HEADER, token)
                .get("/api/tutorials");
    }

    public Response findAllByTitle(String token, String title) {
        return given(baseSpec)
                .header(TOKEN_HEADER, token)
                .queryParam("title", title)
                .get("/api/tutorials");
    }

    public Response findAllPublished(String token) {
        return given(baseSpec)
                .header(TOKEN_HEADER, token)
                .get("/api/tutorials/published");
    }

    public Response findById(String token, String id) {
        return given(baseSpec)
                .header(TOKEN_HEADER, token)
                .get("/api/tutorials/{id}", id);
    }

    public Response create(String token, TutorialRequest body) {
        return given(baseSpec)
                .header(TOKEN_HEADER, token)
                .body(body)
                .post("/api/tutorials");
    }

    public Response update(String token, String id, TutorialRequest body) {
        return given(baseSpec)
                .header(TOKEN_HEADER, token)
                .body(body)
                .put("/api/tutorials/{id}", id);
    }

    public Response deleteById(String token, String id) {
        return given(baseSpec)
                .header(TOKEN_HEADER, token)
                .delete("/api/tutorials/{id}", id);
    }

    public Response deleteAll(String token) {
        return given(baseSpec)
                .header(TOKEN_HEADER, token)
                .delete("/api/tutorials");
    }

    public Response findAllNoToken()           { return given(baseSpec).get("/api/tutorials"); }
    public Response findPublishedNoToken()     { return given(baseSpec).get("/api/tutorials/published"); }
    public Response findByIdNoToken(String id) { return given(baseSpec).get("/api/tutorials/{id}", id); }
    public Response createNoToken(TutorialRequest body) {
        return given(baseSpec).body(body).post("/api/tutorials");
    }
}
