package org.recsyscraft.feature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.lettuce.core.RedisClient;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.recsyscraft.feature.store.RedisFeatureStore;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

class RedisFeatureStoreTest {
    @Test
    void readsRealRedisHashesInOrder() throws Exception {
        String uri = System.getenv("FEATURE_TEST_REDIS_URI");
        Assumptions.assumeTrue(
                uri != null, "Set FEATURE_TEST_REDIS_URI for real Redis integration test");
        String key = "fs-test:" + UUID.randomUUID();
        RedisClient client = RedisClient.create(uri);
        try (var connection = client.connect();
                var store = new RedisFeatureStore(uri, Duration.ofSeconds(2))) {
            try {
                connection.sync().hset(key, Map.of("genres", "[\"Drama\"]", "year", "2000"));
                var rows =
                        store.read(List.of(key, key + ":missing"))
                                .toCompletableFuture()
                                .get(3, TimeUnit.SECONDS);
                assertEquals("2000", rows.get(0).get("year"));
                assertEquals("[\"Drama\"]", rows.get(0).get("genres"));
                assertTrue(rows.get(1).isEmpty());
            } finally {
                connection.sync().del(key);
            }
        } finally {
            client.shutdown();
        }
    }
}
