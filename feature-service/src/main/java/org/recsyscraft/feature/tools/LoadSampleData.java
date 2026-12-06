package org.recsyscraft.feature.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.lettuce.core.RedisClient;
import io.lettuce.core.api.StatefulRedisConnection;

import org.recsyscraft.feature.FeatureGrpcService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Local bootstrap tool; production bulk loading belongs to Feeder. */
public final class LoadSampleData {

    private static final Logger logger = LoggerFactory.getLogger(LoadSampleData.class);

    public static void main(String[] args) throws Exception {
        if (args.length < 1 || args.length > 2)
            throw new IllegalArgumentException("Usage: LoadSampleData DATA_DIR [version]");
        String version = args.length == 2 ? args[1] : "v1";
        if (!version.matches("[A-Za-z0-9_-]{1,64}"))
            throw new IllegalArgumentException("Invalid version");
        RedisClient client =
                RedisClient.create(
                        System.getenv().getOrDefault("REDIS_URI", "redis://localhost:6379/0"));
        try (StatefulRedisConnection<String, String> connection = client.connect()) {
            ObjectMapper mapper = new ObjectMapper();
            String[] files = {"users_profile.jsonl", "movie_stats.jsonl"};
            int count = 0;
            for (int i = 0; i < files.length; i++) {
                try (BufferedReader reader = Files.newBufferedReader(Path.of(args[0], files[i]))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (line.isBlank()) continue;
                        JsonNode row = mapper.readTree(line);
                        String idField = i == 0 ? "user_id" : "movie_id";
                        if (!row.isObject()
                                || !row.path(idField).isTextual()
                                || row.path(idField).asText().isEmpty())
                            throw new IllegalArgumentException("Invalid sample entity");
                        Map<String, String> fields = new LinkedHashMap<>();
                        row.fields()
                                .forEachRemaining(
                                        entry ->
                                                fields.put(
                                                        entry.getKey().equals("user_id")
                                                                ? "uid"
                                                                : entry.getKey(),
                                                        entry.getValue().toString()));
                        String key =
                                FeatureGrpcService.key(version, i == 0, row.get(idField).asText());
                        // Dedicated CLI connection: transaction replaces one entity atomically.
                        connection.sync().multi();
                        connection.sync().del(key);
                        connection.sync().hset(key, fields);
                        if (connection.sync().exec().wasDiscarded())
                            throw new IllegalStateException("Import transaction discarded");
                        count++;
                    }
                }
            }
            logger.info("Loaded {} entities, version={}", count, version);
        } finally {
            client.shutdown();
        }
    }
}
