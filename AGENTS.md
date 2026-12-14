# Eagle Eye Collector contributor instructions

## Identity and layout

- One Java Spring Boot worker, display name Eagle Eye Collector, Maven coordinates
  `com.osint:eagle-eye-collector`, application name `eagle-eye-collector`.
- Root package `com.osint`; entry point `EagleEyeCollectorApplication`.
- `CollectorProperties` binds country, topic, and an empty-by-default source registry.
  A lowercase ISO 3166-1 alpha-2 nation ID must match `eagle-eye.raw-reports.<nationId>`.
- `com.osint.source`: source metadata and independent publisher/channel/delivery enums;
  coverage is metadata, not report location. Preserve parent-scoped geography IDs.
- `com.osint.model`: hand-maintained requests, RequestedArea, RawReport, and generated
  AllNewsAPI response records. RawReport represents one observation, not an event.
- `com.osint.mapper.feed.FeedMapper`: MapStruct-generated Spring component. Mapping has
  no I/O. Inject the interface. Unmapped target fields must fail compilation.
- `com.osint.allnewsapi`: externally bound connection settings; redact API keys.
- `com.osint.ingestion`: FeedListener, RawItemPublisher, KafkaRawItemPublisher,
  FeedCollectionProperties, FeedCollectionConfiguration and FeedCollectionJob.
- `docs/allnewsapi-news-search-response.asyncapi.yaml` is the upstream HTTP contract;
  `docs/collector-raw-reports-publication.asyncapi.yaml` describes Kafka publication.
  Provider types are independent of internal transport. Name future contracts after
  their source/domain and responsibility using the `.asyncapi.yaml` suffix.
- `tools/model-generation`: pinned Modelina/YAML tooling and lockfile. Maven installs
  Node/npm under target, generates records, and registers the compile source root.
  Edit the upstream schema rather than generated Java. Never commit target or node_modules.
- Standard `src/test/java/com/osint/unit` and `integration` packages. Unit tests use
  mocked HTTP exchange functions and controlled publication acknowledgements;
  integration tests use a real embedded Kafka broker with explicit test topics.
- `compose.collector.yaml`: application-only deployment on external `backbone`.
  No host ports, database, broker, or gateway. One Compose project per country.
- `.env.example`, `.env.pl.example`, `.env.it.example` are templates only. Populated
  `.env`, `.env.*`, local general `compose.yaml`, `.local/`, and IDE metadata are ignored.
  Never stage secrets, generated output, or host-local infrastructure.

## Build and verification

Use JDK 27, selected patch 27.0.1.1+4, and the Maven Wrapper (3.9.16, Wrapper 3.3.4).
Retain Maven 3.9.16 for the existing Eagle Eye IntelliJ importer compatibility constraint.
Do not silently downgrade tools. Use the same JDK for IDE compilation and Maven.

```bash
./mvnw --version
./mvnw generate-sources
./mvnw verify
./mvnw spring-boot:run
java -jar target/eagle-eye-collector-0.1.0.jar
python3 -m unittest discover -s .github/tests -v
```

Windows uses mvnw.cmd. Default startup must reach Started EagleEyeCollectorApplication
without credentials, enabled collection targets, a broker, or upstream requests. Stop
smoke processes afterward. Embedded Kafka is test-only; runtime topics are provisioned by the Kafka binder.
Add tests for behavior/regressions, not boilerplate record accessors.

Pin stable releases; exclude snapshots, milestones, RCs, early-access builds, and
floating ranges. Verify version changes against official release notes, compatibility
requirements, and Maven Central. Use Boot-managed dependency/plugin versions;
pin only unmanaged tools. Import Cloud 2026.0.0 BOM (Stream 5.1.0), compatible with
Boot 4.2.0, matching Eagle Eye. Keep README, compiler release, CI, Docker and Wrapper aligned.
Record verification gaps. CI setup-java uses `27.0.1+100000004` for Temurin 27.0.1.1+4;
`27.0.1.1` gets normalized to an unavailable build selector. Docker uses
`27.0.1.1_4-jdk-resolute` / `27.0.1.1_4-jre-resolute`.

## Implementation boundary and semantics

Follow KISS, DRY and YAGNI. Prefer records, enums, direct configuration and small
interfaces. Keep all packages under com.osint and create packages only for concrete types.
Use Boot-managed Jackson 3 and inject JsonMapper. Keep Lombok on the compiler processor
path and out of the executable JAR. MapStruct 1.6.3 and lombok-mapstruct-binding 0.2.0
are pinned processors; never edit generated implementations.

The implemented flow is one explicit/scheduled AllNewsAPI page -> RawReport per article
-> country-specific Kafka topic. Do not copy Mongo entities, repositories, feed endpoints,
or graph storage into this worker. Eagle Eye remains unchanged by the extraction;
consumption/storage of these Kafka reports must be implemented separately there.

- Source classification, publication channel and delivery mode remain independent.
  AllNewsAPI reports use API and the owner's explicit OFFICIAL classification;
  this is a label, not evidence that claims are verified or an inference from aggregation.
- Nation/requestedArea are collection context only. Provider country/region describe
  publisher geography; never copy internal area IDs into those upstream filters.
  AllNewsAPI has no city parameter; FeedSearchRequest.query becomes q with
  title,description,content search attributes. Every target must match this deployment's nation.
- Preserve the full generated article, attribution, unknown fields, truncated content,
  and upstream timestamp strings unchanged. No article ID/default timezone is inferred.
  RawReport.messageId is a UUID for this observation, not an upstream/event identity.
- FeedListener accepts either request form and publishes on subscription, one shared
  collection timestamp per page. It returns reports only after acknowledgement.
  First-page-only acquisition is intentional; do not silently follow pagination.
- Retry HTTP once, jittered 60–100 seconds, only for 408/500/502/503/504 and non-TLS
  network I/O failures. Fail fast for authentication, 429, TLS and decoding errors.
  Preserve original exhaustion errors. Keep publication downstream of HTTP retries.
- Kafka publication uses Spring Cloud Stream's regular Kafka binder through injected
  StreamOperations (StreamBridge). Country topic is the validated dynamic binding name.
  Keep bindings lazy: no output-bindings, function beans or function autodetection.
  Inject JsonMapper to serialize UTF-8 JSON; native encoding/StringSerializer keep the
  payload unchanged with no Java payload type headers. Key is sourceId (`allnewsapi`).
  Configure kafka.default.producer.sync=true, acks=all and idempotence. Binding setup,
  metadata waits and synchronous acknowledgement waits run on boundedElastic. A rejected
  send or binder exception must propagate. No global ordering is promised. This does not provide exactly-once delivery across collection
  runs, crash recovery or cancelled/partially acknowledged batches.
- The Kafka binder creates missing country topics on first publication. Broker
  auto.create.topics.enable may stay false; binder uses Kafka Admin. Keep Boot Kafka
  admin auto-create and binder auto-add-partitions false. Do not add NewTopic beans
  or dummy endpoints.
- Scheduling is conditional on eagle-eye.collection.enabled=true, hourly UTC by default,
  sequential targets with five-minute per-target timeout. Validate key, country and targets
  before registering jobs. No immediate startup collection. Overlap guard is per JVM,
  acquired at subscription; Mono.using eager cleanup releases it before downstream sees
  completion. Never move cleanup to doFinally. Failure/timeout must allow the next target
  and future runs. Log error classes, never credential-bearing request URIs/messages.
- Do not add Kafka Streams, SSE, placeholder beans, canned adapters,
  UnsupportedOperationException stubs, geocoding, filtering, normalization, deduplication,
  credibility scoring, AI enrichment, webhooks or other providers without assignment.

## Configuration and deployment

Configuration must be bound/declared, contain no secrets and follow Spring conventions.
Optional .env import uses Java properties syntax: unquoted values. SPRING_APPLICATION_JSON
must be a real environment variable for direct JVM runs; Compose forwards it explicitly.
Keep the source registry empty by default and collection disabled. No local profile is needed.

Use Docker Compose 2.20+ and validate both example country configurations before changes.
Deploy the same verified image into separate `eagle-eye-collector-pl` and
`eagle-eye-collector-it` projects. All instances sharing a provider account share its quota.
Never stop the existing Eagle Eye API, MongoDB, APISIX, runner or unrelated containers.

CI verifies the wrapper build, embedded Kafka, disabled startup, Docker build and Compose.
Deployment only packages the verified JAR and updates compose.collector.yaml's collector
service, once per country, after merged PR verification or a manual main deployment.
Runtime env files live on the Docker host at `/etc/eagle-eye-collector/pl.env` and `it.env`;
EAGLE_EYE_COLLECTOR_ENV_DIR can override the directory. Read host secrets through the
existing Docker fallback when the socket-mounted runner lacks the host mount. Never print
or source those files as shell scripts. Verify rendered country/topic before deployment.
The org runner group must grant this repository access and supply self-hosted/linux/eagle-eye.
Temporary Contabo deployments additionally require the contabo runner label. CI and
release publication run on GitHub-hosted ubuntu-24.04. Prepare the host and country
env files before merging migration changes; merged PRs trigger deployment. Keep host
infrastructure, maintenance scripts and populated env files outside Git.
Tag releases publish verified artifacts; never merge a PR without user authorization.

Deployment and smoke checks use pinned composite actions in the private
`eagleeye-framework/eagle-eye-actions` repository. Keep deployment orchestration
tests alongside the shared action scripts; do not reintroduce local copies.
