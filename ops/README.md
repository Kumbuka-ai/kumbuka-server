<!--
  Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
  SPDX-License-Identifier: AGPL-3.0-only
  This file is part of Kumbuka and is licensed under the GNU Affero
  General Public License v3.0 only. See the LICENSE file in the
  repository root for the full licence text.
-->

# kumbuka — production deploy (operator runbook)

This directory is an example of **operator-side** deploy machinery for a
single-host kumbuka installation. It is a pure *consumer* of release
artifacts: images are pulled from GHCR by tag; nothing here is pushed back to
GitHub.

## Topology

- An existing **host Caddy** terminates TLS for everything and reverse-proxies
  kumbuka by container name. This stack ships **no Caddy** of its own; its
  containers join the host Caddy's docker network (`CADDY_NETWORK` in `.env`).
  This keeps one TLS terminator per host and lets kumbuka share it with other
  services.
- **Three public hosts**, each set in `.env`:
  | Variable | Serves |
  |----------|--------|
  | `CONSOLE_DOMAIN` | admin console UI + `/api/*` (the backend's REST API, same origin as the console) |
  | `KUMBUKA_DOMAIN` | the public base URL the backend is configured with (`KUMBUKA_PUBLIC_BASE_URL`) |
  | `KC_HOSTNAME` | Keycloak |

  The backend serves a REST API under `/api` and its health endpoints under
  `/q/health`; it serves no MCP endpoint. The `/api/*` routes live on the
  console host because the console's backend-for-frontend session cookie is
  same-origin.

## Layout

```
compose.prod.yml          the stack (postgres, keycloak, backend, console)
.env                      secrets + config (chmod 600, never commit)
postgres/init-db.sh       creates the two DBs + app users on first boot
caddy/kumbuka.caddy       host-Caddy snippet (3 vhosts) — imported by the host Caddyfile
scripts/
  _lib.sh                 shared helpers
  deploy.sh               deploy a version (+ snapshot + auto-rollback)
  rollback.sh             roll app services back to a tag
  backup.sh               scheduled DB backup
```

## Deploy

```sh
sudo ./scripts/deploy.sh v0.1.0
```

What it does: takes a single-flight lock; on an existing stack takes a
pre-deploy `pg_dump` of both DBs into `~/kumbuka/backups/` (keeps the last 10);
records the outgoing version as `KUMBUKA_PREVIOUS_VERSION`; flips
`KUMBUKA_VERSION`; `docker login ghcr.io`; `compose pull`; brings the app
services up (`--no-deps`, postgres untouched — full `up -d` on first boot);
waits for container health, then runs the public HTTPS healthchecks in
`scripts/_lib.sh` (`public_healthcheck_once`).

Container health is decided inside each container:

- backend: `http://127.0.0.1:8080/q/health/ready` (Quarkus readiness)
- console: `http://127.0.0.1:3000/api/health`
- keycloak: the realm's OIDC discovery document

The public checks request the console's `/api/health` on `CONSOLE_DOMAIN` and
`/realms/kumbuka/.well-known/openid-configuration` on `KC_HOSTNAME`. The check
on `KUMBUKA_DOMAIN` still requests `/.well-known/oauth-protected-resource`,
which the current backend no longer serves; align that check with your edge
before deploying a current release.

On success: prints `deployed <tag>`. On failure: runs `rollback.sh` and exits 1.

## Rollback

```sh
sudo ./scripts/rollback.sh            # back to KUMBUKA_PREVIOUS_VERSION
sudo ./scripts/rollback.sh v0.1.0     # back to an explicit tag
```

Image rollback only. **Schema is forward-only**: Flyway migrations are never
reverted, and every release stays compatible with the schema of the release
before it (N-1), so the previous image runs against the migrated schema. For a
schema problem, restore the pre-deploy dump by hand (dumps are custom format):

```sh
"${COMPOSE}" exec -T kumbuka-postgres pg_restore -U kumbuka -d kumbuka --clean --if-exists \
  < ~/kumbuka/backups/pre-deploy-<ts>-<tag>.kumbuka.dump
```

## Backups

- **Deploy-time snapshots:** `~/kumbuka/backups/pre-deploy-<ts>-<tag>.{kumbuka,keycloak}.dump`, last 10 kept.
- **Scheduled:** `scripts/backup.sh` → `scheduled-<ts>.{kumbuka,keycloak}.dump`, 14-day retention, e.g. run by a systemd timer every 6h.
- Both are **custom-format** (`pg_dump -Fc`) so `pg_restore --list <file>` works.
- Dumps run as the Postgres superuser: tables with FORCE ROW LEVEL SECURITY
  (tenant isolation) block `pg_dump` as the app/owner user, and the superuser
  bypasses RLS.

```sh
sudo ./scripts/backup.sh               # run one now
```

## Logs & health

```sh
docker compose -f compose.prod.yml ps                       # health column
docker compose -f compose.prod.yml logs -f kumbuka-backend  # or -keycloak / -console / -postgres
```

## When a healthcheck fails

`deploy.sh` already auto-rolls-back. To investigate:

1. `docker compose -f compose.prod.yml ps` — which service is unhealthy?
2. `... logs <service>` — backend: DB/OIDC; keycloak: realm import / DB; console: backend URL.
3. Public layer: confirm DNS for the three hosts points at this host, and that
   the host Caddy obtained certificates (its container log).

## Notes on this stack

- **Postgres runs as `kumbuka-postgres`** to avoid a network-alias clash with
  another `postgres` service on a shared Caddy network.
- **Keycloak health:** the published Keycloak image is built without the
  health endpoints (a build-time option); passing `KC_HEALTH_ENABLED` at runtime
  under `start --optimized` aborts the boot. The keycloak healthcheck therefore
  probes the realm OIDC endpoint instead.
- **Backend healthcheck uses `wget`.** The backend image's `/bin/sh` is busybox
  (no bash `/dev/tcp`); the image ships `wget`.
- **Network aliases on the host Caddy.** The backend reaches its OIDC issuer
  `https://<KC_HOSTNAME>` from inside the docker network. Give the host Caddy
  container network aliases for the public hostnames, so they resolve to Caddy
  (no hairpin to the host's public IP) and it serves the valid certificate.
- **deploy.sh / rollback.sh tolerate a non-zero `compose up`.** When a service
  stays unhealthy, `compose up` aborts (via a dependant's
  `depends_on: service_healthy`); under `set -e` that would kill the script
  before the healthcheck/rollback. The `up` failure is logged and the
  healthcheck remains the decision point.

## First-time bootstrap

Put a GHCR token in a file only root can read (`GHCR_PAT_FILE` in `.env`, chmod
600); wire the host Caddy (`import /etc/caddy/sites/*.caddy` plus
`KUMBUKA_DOMAIN`/`CONSOLE_DOMAIN`/`KC_HOSTNAME` in the Caddy container's
environment, and this stack on its network); point DNS for the three hosts at
the server; then run `./scripts/deploy.sh <tag>`.
