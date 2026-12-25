# Eagle Eye Collector

For temporary Contabo hosting, see [the migration guide](docs/contabo-migration.md).
CI and release publication use GitHub-hosted ubuntu-24.04; deployment requires a
self-hosted runner with linux, eagle-eye and contabo labels. Container logs rotate
at 10 MB, three files per collector.

Eagle Eye Collector polls public reports for configured search areas and publishes
raw observations to Kafka. One Java application image runs independently for
Poland and Italy, using country-specific configuration and topics.

```text
AllNewsAPI /search / RSS -> country collector -> eagle-eye.raw-reports.pl
                                      -> eagle-eye.raw-reports.it
                                              |
                                 Eagle Eye consumer -> history/feed API
```

AllNewsAPI searches and configured RSS feeds are mapped to observations and published after Kafka acknowledgement.
Additional providers, bounded upstream pagination, incremental checkpoints,
article/event deduplication, geography resolution, claim verification, AI enrichment,
webhooks, persistence and a dashboard are separate work. There is no HTTP server here.
The [Eagle Eye service](https://github.com/eagleeye-framework/eagle-eye) consumes these topics into its database and API.

## Build and versions

| Tool | Selected version |
| --- | --- |
| Spring Boot | 4.2.0 |
| Spring Cloud BOM / Stream Kafka binder | 2026.0.0 / Cloud-managed 5.1.0 |
| Java release | 27 |
| Selected JDK/JRE | Temurin 27.0.1.1+4 |
| Maven distribution | 3.9.16 |
| Maven Wrapper | 3.3.4, only-script |
| MapStruct / Lombok binding processor | 1.6.3 / 0.2.0 |
| Lombok | Boot-managed 1.18.48 |
| Jackson | Boot-managed Jackson 3 (3.1.8) |
| Spring Kafka / Kafka clients | Boot-managed 4.2.0 / 4.4.0 |
| Frontend Maven plugin | 2.0.2 |
| Model-generation Node / npm | 26.15.0 / 12.2.3 |
| Modelina / YAML | 5.10.1 / 2.9.1 |

Versions align with Eagle Eye; no prereleases or floating version ranges are used.
Boot manages dependency and plugin versions where available; the Cloud BOM manages its
Stream dependencies. This includes the compiler,
Surefire, build-helper, test libraries and Kafka test broker. The Java release is explicit.
MapStruct and Lombok processors are configured; Lombok is excluded from the runtime JAR.

Verified on 2026-12-13 against [Boot releases](https://docs.spring.io/spring-boot/),
[4.2 release notes](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.2-Release-Notes),
[compatibility requirements](https://docs.spring.io/spring-boot/system-requirements.html),
[Maven Central](https://central.sonatype.com/artifact/org.springframework.boot/spring-boot-starter-parent),
[Maven release notes](https://maven.apache.org/docs/3.9.16/release-notes.html),
[Wrapper release](https://maven.apache.org/tools/wrapper/download.cgi),
[Temurin release](https://github.com/adoptium/temurin27-binaries/releases/tag/jdk-27.0.1.1%2B4),
[MapStruct stable documentation](https://mapstruct.org/documentation/reference-guide/),
[Spring Cloud 2026.0.0 release](https://github.com/spring-cloud/spring-cloud-release/releases/tag/v2026.0.0),
[Cloud BOM on Maven Central](https://central.sonatype.com/artifact/org.springframework.cloud/spring-cloud-dependencies),
and [Stream Kafka binder options](https://docs.spring.io/spring-cloud-stream/reference/kafka/kafka-binder/config-options.html).
Cloud 2026.0.0 targets Boot 4.2.0 and manages Stream 5.1.0, matching Eagle Eye's configuration.
Boot 4.2.0 supports Java 17–27 and Maven 3.6.3+. Maven 3.9.16 is intentionally retained
for Eagle Eye's IntelliJ Maven importer compatibility: its newer 3.10.3 setup produced
`org/apache/maven/project/ProjectUtils` sync failures. Set IDE SDK and Maven runner to JDK 27.
The Modelina/Node/npm/frontend-plugin pins are inherited from Eagle Eye's generator;
their latest compatible releases could not be independently reverified in this session.
Direct Maven Central XML metadata downloads were blocked by network/DNS access; Central's
Boot listing and official release pages were available. No unsupported latest-version claim
is made for tools whose current release could not be verified.

```bash
./mvnw --version
./mvnw generate-sources
./mvnw verify
./mvnw spring-boot:run
# Or, after verify:
java -jar target/eagle-eye-collector-0.1.0.jar
```

Use mvnw.cmd on Windows. Defaults start without credentials, enabled collection,
a broker, or upstream requests. The worker stays alive; Ctrl+C stops it.
The shared smoke action verifies disabled startup and stops the application.
Tests cover provider binding, HTTP failure policy, publication acknowledgements,
country isolation and scheduling. Integration tests start a real embedded Kafka broker
with explicit test topics and use the supplied AllNewsAPI sample, without live API calls.

## Layout

- `com.osint.EagleEyeCollectorApplication`: non-web bootstrap.
- `CollectorProperties`: nation, topic and empty source registry.
- `com.osint.source`: metadata with independent publisher classification/channel/delivery
  mode, geographic coverage and scope (CITY, REGION, NATION, GLOBAL).
- `com.osint.model`: provider requests/generated responses, FeedSearchRequest,
  RequestedArea and RawReport.
- `com.osint.mapper.feed.FeedMapper`: generated Spring MapStruct mapper.
- `com.osint.ingestion`: listener, Kafka publisher and optional scheduled job.
- `docs/allnewsapi-news-search-response.asyncapi.yaml`: upstream response contract;
  `docs/examples`: supplied sample. Modelina generates records in target, never source control.
- `docs/collector-raw-reports-publication.asyncapi.yaml`: country-topic message contract.
- `src/test/java/com/osint/unit` and `integration`: standard Maven test packages.
- `compose.collector.yaml`: application-only deployment, using an external backbone network.

## Configuration

| Key | Environment variable | Default |
| --- | --- | --- |
| eagle-eye.collector.nation-id | EAGLE_EYE_COLLECTOR_NATION_ID | pl |
| eagle-eye.collector.topic | EAGLE_EYE_COLLECTOR_TOPIC | eagle-eye.raw-reports.pl |
| eagle-eye.collector.sources | configuration list | empty |
| eagle-eye.allnewsapi.base-url | ALLNEWS_API_BASE_URL | https://api.allnewsapi.com |
| eagle-eye.allnewsapi.api-key | ALLNEWS_API_KEY | empty |
| spring.cloud.stream.kafka.binder.brokers | KAFKA_BOOTSTRAP_SERVERS | localhost:9092 (Compose: kafka:9092) |
| eagle-eye.collection.enabled | EAGLE_EYE_COLLECTION_ENABLED | false |
| eagle-eye.collection.cron | EAGLE_EYE_COLLECTION_CRON | 0 0 * * * * |
| eagle-eye.collection.zone | EAGLE_EYE_COLLECTION_ZONE | UTC |
| eagle-eye.collection.timeout | EAGLE_EYE_COLLECTION_TIMEOUT | PT5M |
| eagle-eye.collection.targets | SPRING_APPLICATION_JSON, nested configuration | empty |

Country IDs must be lowercase ISO 3166-1 alpha-2 codes. Topic must exactly match
`eagle-eye.raw-reports.<nationId>`, and each requested area must belong to that country.
These are collection labels, not resolved event locations or provider publisher filters.
The registry is metadata only; this first acquisition path explicitly uses AllNewsAPI.
Secrets must remain outside source control. Optional `.env` loading uses Java properties
syntax, so values are unquoted. Direct JVM startup must receive SPRING_APPLICATION_JSON
as an actual environment variable; Spring's early JSON processing does not read it from
the optional .env import. Docker Compose passes it explicitly.

The supplied country templates use illustrative searches `Polska` and `Italia` with
national context; they do not establish complete coverage. Use explicit city/region
searches with parent-scoped IDs when appropriate. For example, a Poland target can be:

```json
{"requestedArea":{"scope":"CITY","nationId":"pl","regionId":"slaskie","cityId":"katowice"},"query":"Katowice"}
```

AllNewsAPI has no city parameter. Only query text becomes q; internal area IDs never
become provider country/region filters. AllNewsAPI country/region identify publisher
geography. AI entities neither verify a claim nor resolve event location.

## Collection and delivery behavior

Collection defaults off. Enabling requires an API key, valid cron/zone/positive timeout,
nonempty targets, complete area IDs and matching country. The first run occurs at the
next cron firing, not startup. The no-argument job subscribes afresh, processes targets
sequentially and skips overlaps within that JVM. Errors/timeouts allow later targets and
future runs. The overlap guard is not a distributed lock: run one active instance per
country unless an explicit coordination mechanism is added.

Each target fetches one provider page, preserving its defaults (normally 5 articles).
`nextPage` is retained in the upstream model but not followed. Each article becomes a
RawReport with a unique observation UUID, sourceId `allnewsapi`, configured nation,
requestedArea, shared collection timestamp, API channel and OFFICIAL classification
as explicitly assigned by the owner. Publisher classification is independent of
channel and does not verify claims; publisher attribution remains in article.source.
Original strings, unknown fields, missing values and truncated content are preserved.
No article ID, default timezone, geolocation or replacement content is invented.

HTTP retries once with jittered 60–100 second backoff for 408, 500, 502, 503, 504
and non-TLS network I/O errors. Authentication, 429 quota/rate limits, TLS, other HTTP
errors and malformed responses fail immediately; exhaustion returns the original error.
Kafka publication follows that retry boundary, so Kafka errors never cause automatic
HTTP refetching or replay of an already acknowledged batch.

Kafka records use UTF-8 JSON with no payload Java type headers and sourceId as the key.
Publication uses Spring Cloud Stream's regular Kafka binder through StreamOperations
(the StreamBridge implementation). The validated country topic is also the dynamic
binding name. The binder creates that producer binding only on first send; no explicit
output-bindings property or function bean is used, and function autodetection is disabled.
Thus default disabled startup does not require a broker.

Publisher-side JSON serialization still uses the injected Jackson 3 JsonMapper. Native
encoding and StringSerializer keep that JSON unchanged on the wire. Defaults under
spring.cloud.stream.kafka.default.producer apply to country bindings, including sync=true
and a 30-second acknowledgement wait. Publication is sequential within a page and completes
only after the synchronous binder send succeeds. A rejected send or binder exception
propagates rather than being reported as success. The producer uses acks=all and
idempotence. Binding setup, metadata waits and synchronous sends run on boundedElastic,
off HTTP event-loop threads.
Kafka itself can retry within its configured delivery timeout (30 seconds); this does
not deduplicate repeated polls. Partial failures, cancellation, restarts or later polls
can produce duplicates; no exactly-once or durable checkpoint guarantee is claimed.
A timed-out send may still reach Kafka. Different collectors using one API account share
its quota, even with separate schedules. Log messages never include credential-bearing URLs.

## Containers and server setup

The image is identical for both countries. Separate project names isolate their lifecycle;
no application port is exposed. MongoDB, Kafka and APISIX are external and remain untouched.
There is no general infrastructure manifest in this repository. Docker Compose 2.20+ is required.

```bash
cp .env.pl.example .env.pl
cp .env.it.example .env.it
# Edit each file: credentials, Kafka address, targets, and enable collection when ready.
docker network create backbone  # once, if absent

docker compose --env-file .env.pl -f compose.collector.yaml config --quiet
docker compose --env-file .env.it -f compose.collector.yaml config --quiet
docker compose --env-file .env.pl -f compose.collector.yaml up -d --build
docker compose --env-file .env.it -f compose.collector.yaml up -d --build
```

The Spring Cloud Stream Kafka binder creates each missing country topic when the
collector first publishes. Binder partition expansion and Boot Kafka admin auto-creation
remain off. Broker-side `auto.create.topics.enable` can remain false: the binder uses
Kafka Admin to create topics. Grant the collector's broker identity create and describe
permissions. Configure retention, partitions, authentication and ACLs for that host.
Allow each deployment to write only its own country topic when broker authentication is set up.
Kafka listeners advertised to clients must be reachable from backbone. No local broker
or credentials are required for default startup. Budget disk retention on the deployment host.

Before moving collection out of Eagle Eye, disable its old collection schedule to avoid
parallel polling and duplicate provider usage. Keep collector templates disabled until
Kafka is configured. No production service or provider credentials were changed by this PR.

## CI/CD

Workflows mirror Eagle Eye with collector-specific names and paths:

- CI: wrapper clean verify, real embedded-Kafka integration, disabled startup smoke,
  shared-action regression tests in the actions repository, both Compose configurations, Docker image build,
  test reports and a verified JAR artifact keyed by commit SHA.
- Deploy: after a merged main PR (or manual main run), rerun verification, download the
  verified artifact, package exactly that JAR, and update the collector service for pl/it
  sequentially. There is no build from unverified source during deployment.
- Release: verify a v* tag and publish its verified JAR as a GitHub release.

All use the existing org runner labels `[self-hosted, linux, eagle-eye]`. Grant this repository
access in the organization's runner group; runner needs Docker, Compose, JDK setup support,
Python 3 and libatomic1 for model-generation Node. Actions are pinned to the same commit SHAs
as Eagle Eye. CI uses Temurin selector `27.0.1+100000004`, corresponding to JDK 27.0.1.1+4.

Create host-only `/etc/eagle-eye-collector/pl.env` and `/etc/eagle-eye-collector/it.env` from the
country templates, with directory mode 700 and file mode 600. Configure credentials there;
never upload them as repository files. Repository/environment variable
`EAGLE_EYE_COLLECTOR_ENV_DIR` can override that directory. The deployment script reads
files through Docker when a socket-mounted runner lacks the host filesystem mount,
cleans temporary secrets, checks effective nation/topic, and updates only the selected
`eagle-eye-collector-<nation>` project. It never deploys the general infrastructure stack.
`--wait` confirms container state, not broker/provider readiness; no synthetic health endpoint
is added. Runtime logs and the first acknowledged collection confirm actual delivery.

Run the deployment regression tests in the shared actions repository.

The next implementation task is the Eagle Eye Kafka consumer that persists RawReport
observations. Bounded upstream pagination and duplicate handling remain independent follow-ups.

After a successful country deployment, the deployment script removes unused older
commit-tagged images for this application. Images referenced by any container and
the current image are retained. Cleanup never removes volumes or unrelated images;
it reports cleanup failures without marking a successful service update as failed.

Deployment and startup smoke checks use pinned composite actions from the private
`eagleeye-framework/eagle-eye-actions` repository. Their deployment regression tests
run in that repository. Organization Actions access must permit this repository to
use the shared actions. The pinned commit is reviewed in the shared actions PR.

RSS polling is opt-in. Set `eagle-eye.collector.source-file=classpath:config/sources/pl.json` (for example via `SPRING_APPLICATION_JSON`) and enable collection to use the [Polish source registry](config/sources/pl.json). The registry includes independent outlets such as OKO.press and Notes from Poland, local newsrooms, regional broadcasters, Wyborcza city editions and official bulletins. City and regional sources span all 16 Polish voivodeships.

Each source's coverage describes the publisher's intended area. Scheduled RSS observations retain the national collection context. Each run publishes the items currently offered by each feed, including items also seen in earlier runs. The packaged registry is opt-in, and RSS-only collection needs no AllNewsAPI key or search target. RSS items are published in `rssItem`, while AllNewsAPI observations retain `article`.

## Automatic releases

Every update to `main` runs CI verification and publishes the verified artifact
through the pinned `eagle-eye-actions/release` action. The next stable patch tag is
selected from the commit's history, starting at `v0.1.0`. Explicit stable
`vMAJOR.MINOR.PATCH` tag pushes select that version instead. Release runs share a
repository-wide concurrency group; reruns preserve existing releases.

Write reviewed notes in `docs/releases/<tag>.md` before merging. Otherwise GitHub
generates notes from merged PRs using `.github/release.yml`. The shared action owns
versioning, download, packaging and publication; this repository owns verification,
triggers and project-specific notes. Releases identify the verified commit; build
filenames and application version fields remain those produced by that commit.

## Official politics, events and public warnings

The Polish registry now also includes official UOKiK regulatory/consumer news and
IMGW-PIB weather updates. These are institutional reports, not a complete political
situation assessment or a normalized active-alert service. Existing independent
sources remain available for other perspectives.

The opt-in Italian registry is `classpath:config/sources/it.json`: Governo Italiano
plus Protezione Civile news, press releases, criticality and weather bulletins.
Select the registry with `eagle-eye.collector.source-file` in the country's existing
`SPRING_APPLICATION_JSON`; preserve any other properties. Use `it.json` only with
the Italian deployment. RSS-only operation needs collection enabled and Kafka;
keep API search targets empty if no AllNewsAPI credentials are configured. This
change does not enable collection or modify server environment files.

RSS `pubDate` is preserved as the publication timestamp; `collectedAt` records
observation time only. The current view uses the last seven publication days;
recollecting an old report must not make it current. Alerts may remain valid past
the news window or be cancelled sooner: do not infer active status from recency.

See [official-source research](docs/research/official-government-sources.md) for
verified endpoints, limitations and the next government/parliament/RCB adapters.

## Expanded free Italian coverage

The Italy registry now has 31 feeds: the existing five government/Civil Protection
feeds plus 26 free national, regional, city and scientific feeds. Added publishers
include Open, Valigia Blu, Today/Citynews editions, AostaSera, Potenza News,
Cosenza Channel, SardiniaPost, Molise Network, isNews and INGVterremoti. Local/regional
publisher coverage spans all 20 Italian regions. Feeds and two sampled linked articles
per addition were checked without accounts or payment; publisher policies can change.
Paywall-focused, broken and unsupported-format candidates were left out. This is a
curated source list, not a runtime article-access or credibility guarantee.

RSS response buffering is capped at 1 MiB so the checked Valigia Blu feed fits.
Original RSS fields, source attribution and publication offsets remain intact. No
full-article crawler or warning processor is added. See
[verified source inventory](docs/research/italian-free-sources.md) and
[the in-memory CAP bulletin extraction proposal](docs/research/civil-protection-bulletin.md).

Eagle Eye's companion Italian location rules cover sourced city names and aliases;
they must be deployed and the Italy GeoNames file imported separately for live markers.
Civil Protection alert-zone codes are not city IDs; structured hazard overlays remain
separate work. Existing server configuration and disabled-by-default collection stay intact.

### Local source expansion (24 December 2026)

The committed registries now contain 64 Polish and 49 Italian RSS sources. New
coverage includes Chorzów, Bytom, Rybnik, Gliwice, Tychy, Zabrze and Ruda Śląska;
Italian additions include Como, Erba, Varese, Lecco, La Spezia, Lucca, Siena,
Terni, Grosseto and Bergamo, plus official Ferrara/Tuscany and RaiNews feeds.
ANSA is excluded. Shared-publisher editions are not independent corroboration.
See [feed URLs, free-access observations and deferred candidates](docs/research/source-expansion-2026-12-24.md).
Registry loading and country scheduling are unchanged: redeploy the collector
using its existing `pl.env` / `it.env` and retain enabled scheduling settings.
The DPC RSS works through the existing adapter; structured CAP/alert-zone processing
remains [separate, documented work](docs/research/civil-protection-bulletin.md).

### Eboli and Ladispoli sources (25 December 2026)

Six additional free RSS sources bring the Italian registry to 55 entries.
L’Ortica and Terzo Binario use their dedicated Ladispoli categories. Zerottonove
uses its Eboli tag feed. Voce di Strada, SalernoToday and Il Quotidiano di Salerno
add wider Sele/Salerno coverage under Campania. SalernoToday shares the Citynews
publisher group with existing Today editions.

Checks covered populated RSS2 within the 1 MiB collector limit, explicit-offset
publication timestamps and two accessible article samples per feed with no explicit
structured paywall flag. The [verification record](docs/research/eboli-ladispoli-sources-2026-12-25.json)
contains final feed URLs and sample metadata. This records access on the check date.
Configured final URLs avoid a dependency on HTTP redirect handling.

The Eboli feed is filtered by the publisher's tag. Municipality coverage metadata
provides collection context. Actual markers continue to depend on article evidence
and imported city coordinates. Massimo Del Mese and InfoCilento returned malformed
XML in this check. LadispoliNews and several Eboli URL candidates were unavailable
or incompatible, so they were left out. Dedicated category/tag editions are used
once per publisher to limit overlap with their general feeds.

### Polish local additions (25 December 2026)

Four additional free feeds bring the Polish registry to 68 sources. PetroNews and
Radio Płock FM cover Płock, portEl covers Elbląg, and Nowy Tydzień provides regional
coverage around Chełm, Krasnystaw and Włodawa. Validation checked populated RSS2,
explicit publication timezones, the collector size limit and two linked article
samples per feed. The [verification record](docs/research/polish-local-sources-2026-12-25.json)
contains the feed URLs and sample metadata. These checks record current access.

Candidates returning malformed XML, unavailable URLs or TLS certificate errors
were deferred. No TLS verification bypass or additional feed parser was introduced.
These four Polish feeds accompany the six Italian additions above.
