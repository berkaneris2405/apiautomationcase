package com.meatec.automation.config;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;

public final class MongoConnection {

    private static volatile MongoClient client;

    private MongoConnection() {}

    public static MongoClient getClient() {
        if (client == null) {
            synchronized (MongoConnection.class) {
                if (client == null) {
                    client = MongoClients.create(EnvironmentConfig.MONGO_URI);
                    Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                        if (client != null) client.close();
                    }));
                }
            }
        }
        return client;
    }

    public static MongoDatabase getDatabase() {
        return getClient().getDatabase(EnvironmentConfig.DB_NAME);
    }
}
