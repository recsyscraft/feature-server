package org.recsyscraft.feature;

import io.grpc.Context;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;

import org.recsyscraft.feature.api.v1.EntityFeatures;
import org.recsyscraft.feature.api.v1.FeatureServiceGrpc;
import org.recsyscraft.feature.api.v1.GetFeaturesRequest;
import org.recsyscraft.feature.api.v1.GetFeaturesResponse;
import org.recsyscraft.feature.api.v1.LookupStatus;
import org.recsyscraft.feature.store.FeatureStore;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class FeatureGrpcService extends FeatureServiceGrpc.FeatureServiceImplBase {

    private final FeatureStore store;
    private final String defaultVersion;
    private final Set<String> allowedVersions;

    public FeatureGrpcService(FeatureStore store,
            String defaultVersion,
            Set<String> allowedVersions) {
        if (!allowedVersions.contains(defaultVersion)) {
            throw new IllegalArgumentException("Default version must be allowed");
        }
        allowedVersions.forEach(FeatureGrpcService::validateVersion);
        this.store = store;
        this.defaultVersion = defaultVersion;
        this.allowedVersions = Set.copyOf(allowedVersions);
    }

    private static void validateVersion(String version) {
        if (!version.matches("[A-Za-z0-9_-]{1,64}")) {
            throw new IllegalArgumentException("Invalid feature version");
        }
    }

    private static void validateId(String id) {
        if (id.isEmpty() || id.length() > 128 || id.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Invalid entity ID");
        }
    }

    public static String key(String version, boolean user, String id) {
        // v1 retains the Feeder's original uf:/mf: key contract.
        return (version.equals("v1") ? "" : "fs:" + version + ":") + (user ? "uf:" : "mf:") + id;
    }

    private static EntityFeatures entity(String id, Map<String, String> fields) {
        return EntityFeatures.newBuilder()
                .setId(id)
                .setStatus(fields.isEmpty() ? LookupStatus.MISSING : LookupStatus.FOUND)
                .putAllFieldsJson(fields)
                .build();
    }

    @Override
    public void getFeatures(GetFeaturesRequest request, StreamObserver<GetFeaturesResponse> observer) {
        Context context = Context.current();
        final String version;
        List<String> keys = new ArrayList<>();

        try {
            version = request.getFeatureVersion().isEmpty() ? defaultVersion : request.getFeatureVersion();

            if (!allowedVersions.contains(version)) {
                throw new IllegalArgumentException("Unsupported feature version");
            }

            if (request.getMovieIdsCount() > 1000) {
                throw new IllegalArgumentException("At most 1000 movie IDs");
            }

            if (request.getUid().isEmpty() && request.getMovieIdsCount() == 0) {
                throw new IllegalArgumentException("No entities requested");
            }

            if (!request.getTraceId().isEmpty() && !request.getTraceId()
                    .matches("[A-Za-z0-9_-]{1,64}")) {
                throw new IllegalArgumentException("Invalid trace ID");
            }

            if (!request.getUid().isEmpty()) {
                validateId(request.getUid());
                keys.add(key(version, true, request.getUid()));
            }

            Set<String> ids = new HashSet<>();
            for (String id : request.getMovieIdsList()) {
                validateId(id);
                if (!ids.add(id)) {
                    throw new IllegalArgumentException("Duplicate movie ID");
                }
                keys.add(key(version, false, id));
            }
        } catch (IllegalArgumentException e) {
            observer.onError(Status.INVALID_ARGUMENT.withDescription(e.getMessage())
                    .asRuntimeException());
            return;
        }

        if (context.isCancelled()) {
            return;
        }

        try {
            store.read(keys).whenComplete((rows, failure) -> {
                if (context.isCancelled()) {
                    return;
                }

                if (failure != null) {
                    observer.onError(Status.UNAVAILABLE.withDescription(
                            "Feature storage unavailable").asRuntimeException());
                    return;
                }

                GetFeaturesResponse.Builder response = GetFeaturesResponse.newBuilder()
                        .setFeatureVersion(version).setTraceId(request.getTraceId());

                int index = 0;
                if (!request.getUid().isEmpty()) {
                    response.setUser(entity(request.getUid(), rows.get(index++)));
                }

                for (String id : request.getMovieIdsList()) {
                    response.addMovies(entity(id, rows.get(index++)));
                }
                observer.onNext(response.build());
                observer.onCompleted();
            });
        } catch (RuntimeException e) {
            observer.onError(Status.UNAVAILABLE.withDescription("Feature storage unavailable")
                    .asRuntimeException());
        }
    }
}
