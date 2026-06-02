package com.meatec.automation.utils;

import com.github.javafaker.Faker;
import com.meatec.automation.model.request.SignupRequest;
import com.meatec.automation.model.request.TutorialRequest;

import java.util.List;
import java.util.Locale;


public final class TestDataGenerator {

    private static final Faker faker = new Faker(new Locale("en"), new java.util.Random(42));

    private TestDataGenerator() {}

    public static String randomUsername() {
        return faker.name().username().replace(".", "_") + "_" + System.nanoTime() % 10_000;
    }

    public static String randomEmail() {
        return faker.internet().emailAddress().replace("+", "_");
    }

    public static String randomPassword() {
        return "Test@" + faker.internet().password(8, 12);
    }

    public static SignupRequest userSignup(String username, String email, String password) {
        return new SignupRequest(username, email, password, List.of("user"));
    }

    public static SignupRequest modSignup(String username, String email, String password) {
        return new SignupRequest(username, email, password, List.of("moderator"));
    }

    public static SignupRequest adminSignup(String username, String email, String password) {
        return new SignupRequest(username, email, password, List.of("admin"));
    }

    public static TutorialRequest randomTutorial(boolean published) {
        return new TutorialRequest(
                faker.book().title(),
                faker.lorem().paragraph(2),
                published
        );
    }

    public static TutorialRequest randomTutorial() {
        return randomTutorial(false);
    }

    public static TutorialRequest publishedTutorial() {
        return randomTutorial(true);
    }

    public static TutorialRequest unpublishedTutorial() {
        return randomTutorial(false);
    }
}
