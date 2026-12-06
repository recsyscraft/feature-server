# Feature Server

[中文](README.md) | English

A Java 11 / Maven online feature service backed by Redis, with batch gRPC reads for user and movie features.
The design follows chapter 4 of the companion article `recommender-articles/zh/architecture/07-pipeline.md`,
the `recommender-systems` README, Design and Features documents, and RS Engine's uid, trace, version and remaining-budget conventions.

## Scope and modules

- `feature-api`: v1 proto and generated Java stubs for RS Engine; the JAR also includes the proto source.
- `feature-service`: gRPC validation, asynchronous Redis HGETALL reads and the extensible FeatureStore interface.
- `LoadSampleData`: imports user and movie features from offline JSONL into Redis.

The first version does not implement HBase, local caching, cross features, model-vector assembly,
real-time pipelines, default-value filling or automatic version switching.
RS Engine's Feature Processor owns cross features and model input ordering. Movie embeddings belong in Milvus.
Future storage/cache adapters can extend FeatureStore; fusion and default-value policies belong in the service layer.

## Quick start

Use JDK 11/17. The Maven Wrapper matches RS Engine (Maven 3.9.9); no preinstalled Maven is required.
The first run needs network access. On Windows, use `mvnw.cmd`.
Run the following in the feature-server directory, with Redis installed separately or started through Docker Compose:

```bash
./mvnw verify
docker compose up -d redis
java -cp feature-service/target/feature-service-1.0-SNAPSHOT.jar \
  org.recsyscraft.feature.tools.LoadSampleData ../recommender-systems/sample-data
java -jar feature-service/target/feature-service-1.0-SNAPSHOT.jar
```

In another terminal, use grpcurl. Server reflection is enabled:

```bash
grpcurl -plaintext -d '{"uid":"u_1","movie_ids":["m_260","m_missing"],"trace_id":"demo_1"}' \
  localhost:9090 recsyscraft.feature.v1.FeatureService/GetFeatures
```

Missing entities retain their IDs and have status MISSING. Empty uid skips the user lookup for anonymous requests.
The default build runs gRPC tests without external services. Enable the real Redis test explicitly:

```bash
FEATURE_TEST_REDIS_URI=redis://localhost:6379/0 ./mvnw verify
```

See [CONTRIBUTING.md](CONTRIBUTING.md) for PowerShell commands and test details.

## Configuration

| Environment variable | Default | Meaning |
| --- | --- | --- |
| REDIS_URI | redis://localhost:6379/0 | Lettuce URI, including authentication/TLS when required; keep credentials out of source control |
| REDIS_TIMEOUT_MS | 100 | Positive Redis command timeout in milliseconds |
| GRPC_HOST | 127.0.0.1 | Local bind address; use 0.0.0.0 in a container |
| GRPC_PORT | 9090 | gRPC port |
| FEATURE_DEFAULT_VERSION | v1 | Version used when the request omits it |
| FEATURE_ALLOWED_VERSIONS | v1 | Comma-separated allowlist, including the default version |

The Redis adapter currently supports a single node. Cluster/Sentinel are future extensions.
An unavailable Redis connection causes startup to fail. Runtime storage errors return UNAVAILABLE;
the caller owns the explicit fallback policy. Plaintext gRPC without authentication is intended for local/trusted-network integration.
Production deployment requires TLS, authentication, rate limiting and monitoring.

## Redis and protocol contract

v1 uses the hash keys `uf:{uid}` and `mf:{movie_id}`; braces indicate placeholders, not literal key characters.
Other versions use `fs:{version}:uf:{uid}` and `fs:{version}:mf:{movie_id}`.
The version allowlist is validated before reading and each request uses one version.
Select a version explicitly in the request or change the default configuration and restart.
This does not provide an atomic switch across server instances. A validated version-pointer publication/rollback control plane is a future extension.
To load another version, run `LoadSampleData DATA_DIR v2` and add v2 to the server allowlist.

Import replaces each entity atomically but is not a dataset-wide transaction. A failed import may leave some entities already written.
Importing v1 overwrites existing entities with the same keys; use a separate Redis database for local integration.

Every hash-field value must be a JSON literal: `25`, `"M"`, `["Drama"]`, or `{"Drama":0.5}`.
`fields_json` returns these representations unchanged; the service does not perform schema/type conversion.
Writers must follow this convention. The local import tool renames the source user_id field to uid; movie_id is unchanged.
`recent_rated_movie_ids` contains only the latest 20 entries and cannot replace complete rated-history filtering.
Model dimensions follow `feature_names.json`, never map iteration order.

GetFeatures accepts up to 1000 unique movie_ids and optionally one user; movie results preserve request order.
IDs are opaque, case-sensitive strings: no trimming, 1–128 characters and no control characters.
trace_id may be empty or contain 1–64 letters, digits, underscores or hyphens; the response echoes it.
No entities, duplicate/empty movie IDs, invalid trace or unsupported version return INVALID_ARGUMENT.
Missing data returns MISSING. Redis errors/timeouts return UNAVAILABLE rather than successful empty features.
Client timeout produces DEADLINE_EXCEEDED. The service stops sending responses after cancellation;
already issued Redis commands remain bounded by their Redis timeout. Backend command cancellation and cross-entity snapshots are not guaranteed.

## RS Engine integration

The online engine generates its own stubs from a synchronized copy of this repository's proto. Configure `FEATURE_TARGET` and `FEATURE_VERSION` in the [online guide](https://github.com/recsyscraft/rs-engine/blob/HEAD/docs/p8-movielens-online.md). Other Java clients can build and use the `org.recsyscraft:feature-api:1.0-SNAPSHOT` artifact.

## Contributing and license

See [CONTRIBUTING.md](CONTRIBUTING.md) and the [development notes](docs/development.md).
The project uses the same [MIT License](LICENSE) as RS Engine.
Third-party and data provenance declarations are in [THIRD_PARTY.en.md](THIRD_PARTY.en.md).
