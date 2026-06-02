package com.meatec.automation.config;

/**
 * Centralised configuration for base URL and MongoDB URI.
 *
 * Values are read (in priority order):
 *   1. JVM system properties  (-Dbase.url=... -Dmongo.uri=...)
 *   2. Environment variables   BASE_URL / MONGO_URI
 *   3. Hard-coded defaults     (local Docker Compose)
 */
public final class EnvironmentConfig {

    public static final String BASE_URL;
    public static final String MONGO_URI;
    public static final String DB_NAME;

    static {
        BASE_URL = resolve("base.url", "BASE_URL", "http://localhost:8080");
        MONGO_URI = resolve("mongo.uri", "MONGO_URI", "mongodb://localhost:27017");
        DB_NAME   = resolve("db.name",   "DB_NAME",   "bezkoder_db");
    }

    private EnvironmentConfig() {}

    private static String resolve(String sysProp, String envVar, String defaultValue) {
        String val = System.getProperty(sysProp);
        if (val != null && !val.isBlank()) return val.trim();
        val = System.getenv(envVar);
        if (val != null && !val.isBlank()) return val.trim();
        return defaultValue;
    }
}
