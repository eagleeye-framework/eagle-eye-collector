# Temporary Contabo deployment

CI and release publishing use GitHub-hosted `ubuntu-24.04`. Deployment requires the
labels `self-hosted`, `linux`, `eagle-eye`, `contabo` so the old host cannot receive
these deployments. Feature branches run CI through pull requests, avoiding duplicate
push-triggered runs for those branches. Existing shared action pins are unchanged.

Prepare the Contabo host before merging: merged PRs trigger deployment. Provide
Docker, Compose 2.23.1+ and the external `backbone` network. Register a fresh organization
runner with a unique registration/state volume, add its custom `contabo` label and
grant its runner group access to both repositories. The shared action repository must
remain accessible from both applications' workflows, including GitHub-hosted CI.

Securely transfer or create `/etc/eagle-eye-collector/pl.env` and `it.env`. Preserve
country IDs, topics, source registry configuration and provider settings. Keep
collection disabled while preparing and restoring infrastructure. The same image
continues to deploy as separate PL/IT Compose projects, and `kafka:9092` continues to
work when the broker shares `backbone` on the same host. Container logs rotate at
10 MB with three files per instance.

MongoDB, Kafka and APISIX are prepared outside Git with the host-local general
Compose file. Preserve the Kafka cluster ID when restoring existing broker data;
its consumer offsets and retained messages are not supplied by an empty new broker.
The application workflows do not install or migrate infrastructure.

Stop old collectors before enabling new ones. Enable each country only after its
sources and Kafka connectivity are verified and the new Eagle Eye consumer is ready.
Check at least one collection/publication/persistence cycle. For rollback, stop new
collectors before restarting old ones; account for data collected on Contabo before
returning to an older database or broker. Retain all original volumes and backups.

The companion Eagle Eye repository's `docs/contabo-migration.md` contains the host
preparation and cutover sequence. Host env files and maintenance scripts are local
operator assets and are not included in these branches.
