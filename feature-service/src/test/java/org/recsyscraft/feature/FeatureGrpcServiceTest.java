package org.recsyscraft.feature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.recsyscraft.feature.api.v1.FeatureServiceGrpc;
import org.recsyscraft.feature.api.v1.GetFeaturesRequest;
import org.recsyscraft.feature.api.v1.GetFeaturesResponse;
import org.recsyscraft.feature.api.v1.LookupStatus;
import org.recsyscraft.feature.store.FeatureStore;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;

class FeatureGrpcServiceTest {
    Server server;
    ManagedChannel channel;
    FeatureServiceGrpc.FeatureServiceBlockingStub stub;
    List<String> keys;
    CompletableFuture<List<Map<String, String>>> result;

    @BeforeEach
    void start() throws Exception {
        result =
                CompletableFuture.completedFuture(
                        Arrays.asList(
                                Map.of("age_bucket", "25"),
                                Map.of(),
                                Map.of("genres", "[\"Drama\"]")));
        FeatureStore store =
                new FeatureStore() {
                    public CompletionStage<List<Map<String, String>>> read(List<String> requested) {
                        keys = requested;
                        return result;
                    }

                    public void close() {}
                };
        String name = InProcessServerBuilder.generateName();
        server =
                InProcessServerBuilder.forName(name)
                        .directExecutor()
                        .addService(new FeatureGrpcService(store, "v1", Set.of("v1", "v2")))
                        .build()
                        .start();
        channel = InProcessChannelBuilder.forName(name).directExecutor().build();
        stub = FeatureServiceGrpc.newBlockingStub(channel).withDeadlineAfter(1, TimeUnit.SECONDS);
    }

    @AfterEach
    void stop() {
        channel.shutdownNow();
        server.shutdownNow();
    }

    @Test
    void preservesOrderMissingAndJson() {
        GetFeaturesResponse response =
                stub.getFeatures(
                        GetFeaturesRequest.newBuilder()
                                .setUid("u_1")
                                .addMovieIds("missing")
                                .addMovieIds("m_1")
                                .setTraceId("trace_1")
                                .build());
        assertEquals(List.of("uf:u_1", "mf:missing", "mf:m_1"), keys);
        assertEquals(LookupStatus.FOUND, response.getUser().getStatus());
        assertEquals(LookupStatus.MISSING, response.getMovies(0).getStatus());
        assertEquals("[\"Drama\"]", response.getMovies(1).getFieldsJsonOrThrow("genres"));
        assertEquals("v1", response.getFeatureVersion());
        assertEquals("trace_1", response.getTraceId());
    }

    @Test
    void anonymousAndVersion() {
        result = CompletableFuture.completedFuture(List.of(Map.of("year", "2000")));
        GetFeaturesResponse response =
                stub.getFeatures(
                        GetFeaturesRequest.newBuilder()
                                .addMovieIds("m_1")
                                .setFeatureVersion("v2")
                                .build());
        assertFalse(response.hasUser());
        assertEquals(List.of("fs:v2:mf:m_1"), keys);
    }

    @Test
    void rejectsInvalidRequestsBeforeStorage() {
        for (GetFeaturesRequest request :
                List.of(
                        GetFeaturesRequest.getDefaultInstance(),
                        GetFeaturesRequest.newBuilder()
                                .setUid("u_1")
                                .setFeatureVersion("v3")
                                .build(),
                        GetFeaturesRequest.newBuilder()
                                .addMovieIds("m_1")
                                .addMovieIds("m_1")
                                .build(),
                        GetFeaturesRequest.newBuilder().addMovieIds("").build(),
                        GetFeaturesRequest.newBuilder()
                                .setUid("u_1")
                                .setTraceId("bad trace")
                                .build(),
                        GetFeaturesRequest.newBuilder()
                                .addAllMovieIds(Collections.nCopies(1001, "m_1"))
                                .build())) {
            assertEquals(
                    Status.Code.INVALID_ARGUMENT,
                    assertThrows(StatusRuntimeException.class, () -> stub.getFeatures(request))
                            .getStatus()
                            .getCode());
        }
        assertNull(keys);
    }

    @Test
    void failureIsNotMissing() {
        result = new CompletableFuture<>();
        result.completeExceptionally(new RuntimeException("secret Redis address"));
        StatusRuntimeException error =
                assertThrows(
                        StatusRuntimeException.class,
                        () ->
                                stub.getFeatures(
                                        GetFeaturesRequest.newBuilder().setUid("u_1").build()));
        assertEquals(Status.Code.UNAVAILABLE, error.getStatus().getCode());
        assertFalse(error.getMessage().contains("secret"));
    }

    @Test
    void honorsClientDeadline() {
        result = new CompletableFuture<>();
        assertEquals(
                Status.Code.DEADLINE_EXCEEDED,
                assertThrows(
                                StatusRuntimeException.class,
                                () ->
                                        stub.withDeadlineAfter(20, TimeUnit.MILLISECONDS)
                                                .getFeatures(
                                                        GetFeaturesRequest.newBuilder()
                                                                .setUid("u_1")
                                                                .build()))
                        .getStatus()
                        .getCode());
    }
}
