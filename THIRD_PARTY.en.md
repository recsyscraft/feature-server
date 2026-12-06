# Third-party Notices and Data Provenance

[中文](THIRD_PARTY.md) | English

This project uses the same [MIT License](LICENSE) as RS Engine, Copyright (c) 2026 RecSys Craft.
It does not replace third-party licenses.

The mvnw/mvnw.cmd scripts and configuration are copied from RS Engine's Apache Maven Wrapper 3.3.4.
The scripts retain their Apache-2.0 license headers. Maven 3.9.9 is downloaded from Maven Central;
its binary distribution is not committed here.

Runtime/test dependencies and build tools are recorded in the module pom.xml files, including gRPC Java,
Protocol Buffers, Lettuce, Jackson, SLF4J, JUnit, and Maven code-generation, resource and packaging plugins.
Their own licenses continue to apply. The executable JAR bundles dependencies; binary releases should retain
their license and NOTICE files. compose.yaml references an external Redis container image and does not
include Redis source code or the image. Consult the upstream terms for the selected Redis version.

This repository does not copy MovieLens data, companion sample-data files, or trained models.
LoadSampleData reads users_profile.jsonl and movie_stats.jsonl from a caller-provided directory,
renaming user_id to uid during import. The README's demo path points to the companion
recommender-systems/sample-data directory. Its source license and provenance declarations continue
to apply after importing the data into Redis. Actual MovieLens data, models or other assets require
separate review of their original terms and preservation of provenance notices.
