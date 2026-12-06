package org.recsyscraft.feature;

import io.grpc.Server;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import io.grpc.protobuf.services.ProtoReflectionService;

import java.util.Set;
import org.recsyscraft.feature.store.RedisFeatureStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashSet;
import java.util.concurrent.TimeUnit;

public final class FeatureServer {

    private static final Logger logger = LoggerFactory.getLogger(FeatureServer.class);

    private static String env(String key, String fallback) {
        return System.getenv().getOrDefault(key, fallback);
    }

    public static void main(String[] args) throws Exception {
        String version = env("FEATURE_DEFAULT_VERSION", "v1");

        int timeout = Integer.parseInt(env("REDIS_TIMEOUT_MS", "100"));
        if (timeout < 1) {
            throw new IllegalArgumentException("REDIS_TIMEOUT_MS must be positive");
        }

        String redisUri = env("REDIS_URI", "redis://localhost:6379/0");
        RedisFeatureStore store = new RedisFeatureStore(redisUri, Duration.ofMillis(timeout));
        Server server;

        try {
            String serverHost = env("GRPC_HOST", "127.0.0.1");
            int serverPort = Integer.parseInt(env("GRPC_PORT", "9090"));
            String allowedVersionString = env("FEATURE_ALLOWED_VERSIONS", "v1");
            Set<String> allowedVersion = new HashSet<>(Arrays.asList(allowedVersionString.split(",")));

            FeatureGrpcService featureGrpcService = new FeatureGrpcService(store,
                    version,
                    allowedVersion);

            server = NettyServerBuilder.forAddress(new InetSocketAddress(serverHost, serverPort))
                    .maxInboundMessageSize(1024 * 1024).
                    addService(featureGrpcService)
                    .addService(ProtoReflectionService.newInstance()).
                    build();

            server.start();
        } catch (Exception e) {
            store.close();
            throw e;
        }

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.shutdown();
            try {
                if (!server.awaitTermination(5, TimeUnit.SECONDS)) {
                    server.shutdownNow();
                }
            } catch (InterruptedException e) {
                server.shutdownNow();
                Thread.currentThread().interrupt();
            } finally {
                store.close();
            }
        }));
        logger.info("Feature Server listening on {}, default version={}",
                server.getPort(),
                version);
        server.awaitTermination();
    }
}
