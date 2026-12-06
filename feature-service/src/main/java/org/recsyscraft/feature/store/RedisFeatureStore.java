package org.recsyscraft.feature.store;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.SocketOptions;
import io.lettuce.core.TimeoutOptions;
import io.lettuce.core.api.StatefulRedisConnection;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.stream.Collectors;

/**
 * Shared connection with asynchronous HGETALLs; never disable connection-wide auto-flush.
 */
public final class RedisFeatureStore implements FeatureStore {

    private final RedisClient client;
    private final StatefulRedisConnection<String, String> connection;

    public RedisFeatureStore(String uri, Duration timeout) {
        RedisURI redisUri = RedisURI.create(uri);
        redisUri.setTimeout(timeout);

        client = RedisClient.create(redisUri);

        SocketOptions socketOptions = SocketOptions.builder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();

        client.setOptions(
                ClientOptions.builder()
                        .timeoutOptions(TimeoutOptions.enabled(timeout))
                        .socketOptions(socketOptions)
                        .requestQueueSize(10000)
                        .build());
        try {
            connection = client.connect();
        } catch (RuntimeException e) {
            client.shutdown();
            throw e;
        }
    }

    @Override
    public CompletionStage<List<Map<String, String>>> read(List<String> keys) {
        List<CompletableFuture<Map<String, String>>> reads =
                keys.stream()
                .map(key -> connection.async().hgetall(key).toCompletableFuture())
                .collect(Collectors.toList());

        return CompletableFuture.allOf(reads.toArray(new CompletableFuture<?>[0]))
                .thenApply(
                    ignored -> reads.stream().map(CompletableFuture::join).collect(Collectors.toList())
                );
    }

    @Override
    public void close() {
        try {
            connection.close();
        } finally {
            client.shutdown();
        }
    }
}
