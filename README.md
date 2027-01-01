<!--
Copyright (c) 2026-2027 JBAConsult - Architekturberatung Johannes Bayer-Albert
SPDX-License-Identifier: AGPL-3.0-only
This file is part of Kumbuka and is licensed under the GNU Affero
General Public License v3.0 only. See the LICENSE file in the
repository root for the full licence text.
-->

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://raw.githubusercontent.com/Kumbuka-ai/kumbuka-designsystem/main/assets/brand/kumbuka-logo-white.svg">
    <img src="https://raw.githubusercontent.com/Kumbuka-ai/kumbuka-designsystem/main/assets/brand/kumbuka-logo-navy.svg" alt="kumbuka.ai" width="200">
  </picture>
</p>

<h1 align="center">kumbuka-server</h1>

<p align="center">
  <b>The governance core of a self-hostable Kumbuka installation.</b><br>
  The management service for teams, scopes, members and settings, and the tenancy directory every other Kumbuka service reads.
</p>

<p align="center">
  <a href="https://github.com/Kumbuka-ai/kumbuka-server/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/Kumbuka-ai/kumbuka-server/ci.yml?branch=main&style=flat-square&label=CI&color=FF5B1F" alt="CI"></a>
  <a href="https://github.com/Kumbuka-ai/kumbuka-server/releases"><img src="https://img.shields.io/github/v/release/Kumbuka-ai/kumbuka-server?style=flat-square&color=15233F&label=release" alt="Release"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0--only-FF5B1F?style=flat-square" alt="License: AGPL-3.0-only"></a>
  <a href="https://sonarcloud.io/summary/new_code?id=Kumbuka-ai_kumbuka-server"><img src="https://sonarcloud.io/api/project_badges/measure?project=Kumbuka-ai_kumbuka-server&metric=alert_status" alt="Quality gate"></a>
  <img src="https://img.shields.io/badge/Java-21-15233F?style=flat-square&logo=openjdk&logoColor=white" alt="Java 21">
  <img src="https://img.shields.io/badge/Quarkus-3.33-15233F?style=flat-square&logo=quarkus&logoColor=white" alt="Quarkus 3.33">
  <img src="https://img.shields.io/badge/PostgreSQL-16-15233F?style=flat-square&logo=postgresql&logoColor=white" alt="PostgreSQL 16">
</p>

<p align="center">
  <a href="#quick-start">Quick start</a> ·
  <a href="#how-it-works">How it works</a> ·
  <a href="#configuration">Configuration</a> ·
  <a href="#development">Development</a> ·
  <a href="#project-layout">Project layout</a> ·
  <a href="#architecture">Architecture</a> ·
  <a href="#license">License</a>
</p>

---

## What it is

A team that lets AI assistants work with its knowledge needs to know who may
see and change what, and needs that answer to hold everywhere at once. In
Kumbuka that answer lives in one place: this service. It owns the team, its
**scopes** (one global scope, project scopes, private scopes), the member
roster, the team-wide settings, and the permission check behind every
administrative call.

kumbuka-server is a Quarkus application that serves a **REST API** for the
admin console. It holds no memory entries and serves no MCP tools: the content
services (memory, worklist, dispatch) run as services of their own and read
the scope and tenancy decisions from this service's database through a small,
published read contract. The server is self-hostable with Docker Compose,
PostgreSQL and Keycloak, so the directory of who may do what stays on your
infrastructure.

The same build also publishes four Maven libraries, so a downstream
composition build can embed the server and the shared permission check rather
than re-implementing them.

## Highlights

- **One permission check for every call.** Each administrative endpoint
  declares exactly one permission (`platform.scope.update`,
  `platform.member.admit`, ...); a single central check decides it. A call
  without a token is refused unless its path is on a short, declared list.
- **Fixed system roles.** Roles such as `owner` and `administration` map to
  permissions in code (`SystemRoles`), not in configuration.
- **Tenant isolation in two layers.** Hibernate's tenant discriminator on every
  entity, and PostgreSQL row-level security bound per transaction.
- **A published read contract.** Three objects in the `platform` schema
  (`scope_access`, `tag_access`, `tenant_id_by_alias`) tell the content
  services which scopes and tags a subject may see and use; the services hold
  no privilege on the tables behind them.
- **Append-only governance audit.** Scope lock and unlock, member erasure and
  cancelled invitations are recorded under the acting admin's subject; a
  database trigger refuses every update and delete.
- **Browser holds no tokens.** The console signs in through the server as a
  backend-for-frontend; the server keeps the OIDC session and issues an
  HttpOnly cookie.
- **Immutable migrations.** A CI gate fails any pull request that modifies,
  deletes, renames or retypes a migration that existed at the last release tag
  reachable from the head; a migration added after that tag is not covered
  ([`migration-immutability.yml`](.github/workflows/migration-immutability.yml)).

## How it works

kumbuka-server plays two roles, built from the same code:

1. **A standalone application.** It serves the REST API of the admin console
   behind a reverse proxy, signs administrators in, and writes the directory
   of scopes and members into PostgreSQL.
2. **A library.** A downstream composition build embeds the published Maven
   modules and calls the server's repositories in-process. Some capabilities
   exist only on this path: the tag vocabulary (`TagRepository`: declare,
   list, withdraw) has no REST endpoint here; it is published by the
   composition that embeds it.

Either way, the content services never call this server. They read its
decisions from the database, through a read contract it publishes and
grants.

```mermaid
flowchart LR
    subgraph edge["Reverse proxy (Caddy)"]
        direction TB
        r1["/api/*"]
        r2["everything else"]
    end
    browser["Browser"] --> edge
    r1 --> server["kumbuka-server<br/>REST API, OIDC session"]
    r2 --> console["Admin console<br/>(separate web app)"]
    server -->|"OIDC sign-in<br/>Admin REST API"| kc["Keycloak<br/>realm kumbuka"]
    server -->|"Flyway, JPA<br/>row-level security"| core[("PostgreSQL<br/>schema platform")]
    core -->|"scope_access<br/>tag_access<br/>tenant_id_by_alias"| services["Content services<br/>memory, worklist, dispatch"]
    composition["Downstream<br/>composition build"] -. "embeds the libraries" .-> server
```

**Identity.** The server is a confidential OIDC web-app client
(`kumbuka-admin`) of the Keycloak realm `kumbuka`. The console sends the user to
`/api/auth/login`; after the authorization-code flow with PKCE the server keeps
the tokens and the browser only holds a secure, `SameSite=Lax` session cookie.
Expired access tokens are refreshed from the stored refresh token while the
Keycloak session lives. User management (invite, resend, cancel, sessions,
credentials) goes through the Keycloak Admin REST API with the service-account
client `kumbuka-backend`.

**Authorization.** For each authenticated call the server establishes the
*facts* of the call (subject, realm roles, the permissions those roles grant,
the scopes the subject may enter) and checks them against the one permission
the endpoint declares. The contract for these facts lives in
`kumbuka-security-contract`; the Quarkus binding that every service embeds is
`kumbuka-security-quarkus`. A call without a token is refused unless its path
is on the declared token-free list (`kumbuka.security.token-free-paths`).

**Tenancy.** A standalone installation runs a single tenant (the id is fixed
in `application.properties`). Every tenant-bound transaction sets
`app.tenant_id`, and the row-level-security policies filter on it; Hibernate's
tenant discriminator filters the same axis a second time. The `TenantResolver`
interface in `kumbuka-spi` lets a composition build supply a different
resolver.

**Scopes.** Three kinds: `global` (one per team), `project` (team-shared,
addressed by a kebab-case slug) and `private`. Admins can archive and lock
scopes.

**The read contract.** Three objects in the `platform` schema are the only
surface the content services see. The server's migrations grant them to the
database roles of the memory, worklist and dispatch services; another service
(documents, for example) is granted `scope_access` by the stack that deploys
it.

| Object | Answers | Rules |
|---|---|---|
| `platform.scope_access` (view) | which scopes the calling subject may enter in the current tenant, and whether it may write there | `global` and `project`: every active member. `private`: its author where one is recorded; a private scope without a recorded author is visible to every active member. `can_write` is false on a locked scope, and on a shared scope for a muted member. Never a scope of another tenant: the tenant predicate sits in the view's own definition. |
| `platform.tag_access` (view) | the declared tag vocabulary of the scopes the subject may see | joined on `scope_access`, so a tag is visible exactly when its scope is |
| `platform.tenant_id_by_alias(text)` (function) | the tenant id behind a tenant alias | executable by the server and the three services |

The views are evaluated with the caller's `app.tenant_id` and `app.subject`
bound in the transaction; the services hold no privilege on the underlying
tables.

<details>
<summary><b>REST endpoints</b></summary>

| Path | Methods | Permission |
|---|---|---|
| `/api/auth/login`, `/api/auth/logout`, `/api/auth/callback` | GET | sign-in flow |
| `/api/auth/me` | GET, PATCH | authenticated |
| `/api/sessions`, `/api/sessions/{id}`, `/api/sessions/logout-others` | GET, DELETE, POST | authenticated (own sessions) |
| `/api/credentials`, `/api/credentials/{id}` | GET, DELETE | authenticated (own credentials) |
| `/api/overview` | GET | `platform.tenant.read` |
| `/api/settings` | GET / PATCH | `platform.tenant.read` / `platform.tenant.configure` |
| `/api/scopes` | GET / POST | `platform.tenant.read` / `platform.scope.create` |
| `/api/scopes/{slug}`, `{slug}:archive`, `:unarchive`, `:lock`, `:unlock` | PATCH, POST | `platform.scope.update` |
| `/api/users`, `/api/users/directory` | GET | `platform.member.read` |
| `/api/users` | POST | `platform.member.admit` |
| `/api/users/{id}` | PATCH / DELETE | `platform.assignment.update` / `platform.member.admit` |
| `/api/users/{id}/resend-invite` | POST | `platform.member.admit` |
| `/api/users/{id}/erase` | POST | `platform.member.end` |
| `/api/connector`, `/api/connector/secret/rotate` | GET / POST | `platform.tenant.read` / `platform.tenant.configure` |
| `/api/version` | GET | none |
| `/api/public/waitlist-intake` | POST | none (rate-limited at the edge) |
| `/api/internal/erase-subject`, `/api/internal/purge-tenant` | POST | shared bearer secret; refused with 503 when unset |
| `/q/health` | GET | none |

</details>

<details>
<summary><b>Team settings</b></summary>

A single `team_settings` row per tenant holds runtime policy, edited through
`/api/settings`:

| Setting | Values | Meaning |
|---|---|---|
| `writePolicy` | `ask` (default), `project`, `global` | The team's default target for a write that names no scope; `private` is not an allowed value. Stored and served here; applying it is up to the service that receives the write. |
| `defaultScopeSlug` | a project slug | Required when `writePolicy` is `project`; must be an active project scope. |
| `createScopes` | `admins` (default), `members` | Who may create new project scopes. |

</details>

## Quick start

You need JDK 21, Maven 3.9 and a running Docker (the tests start PostgreSQL
containers).

```bash
git clone https://github.com/Kumbuka-ai/kumbuka-server.git
cd kumbuka-server/backend
mvn -B -ntp verify -Pintegration
```

This builds all four modules and runs the unit tests and the integration tests
against a real PostgreSQL.

### Run the stack locally

```bash
cp .env.example .env     # set KUMBUKA_DOMAIN, KC_HOSTNAME and every secret
just up                  # postgres + keycloak + kumbuka-backend + caddy
```

Caddy terminates TLS with an internal certificate and serves the API under
`https://$KUMBUKA_DOMAIN/api/` and Keycloak under `https://$KC_HOSTNAME/`.
Without `just`, run `docker compose --profile app up -d --build`.

> [!IMPORTANT]
> **Keycloak image.** The compose files expect a Keycloak image that already
> carries the realm `kumbuka` with the clients `kumbuka-admin` (confidential,
> standard flow) and `kumbuka-backend` (a service account that may manage the
> realm's users). That image is not published publicly; point the
> `keycloak` service at an image or realm import of your own.

> [!IMPORTANT]
> **Finish a fresh installation once.** After the first successful start, move
> Flyway's history into the `platform` schema, or the second start is refused:
>
> ```bash
> PSQL="docker compose exec -T postgres psql" ./deploy/upgrade/finish-fresh-install.sh
> ```
>
> Pass `KUMBUKA_DB_USER` and `KUMBUKA_DB_NAME` if you changed them in `.env`.
> The script is idempotent. Background and the matching upgrade step for an
> existing installation are in [`deploy/upgrade/README.md`](deploy/upgrade/README.md).

The admin console is a separate web application. Caddy forwards every path
outside `/api` to the console service on port 3000 and answers 502 while none
is running; the API stays fully usable.

<details>
<summary><b>Other <code>just</code> targets</b></summary>

```bash
just infra          # only postgres + keycloak + caddy
just logs [service] # follow logs, e.g. just logs kumbuka-backend
just ps             # running services
just psql           # psql shell into the kumbuka database
just test           # backend unit tests
just test-it        # backend unit + integration tests
just caddy-validate # check the Caddyfile
just clean          # tear down and DROP the volumes (destroys data)
```

To catch Keycloak's e-mails locally, add MailHog:
`docker compose --profile app --profile dev-mail up -d` (UI on
`http://localhost:8025`).

</details>

### Production shape

[`docker-compose.prod.yml`](docker-compose.prod.yml) is a reference for a
deployment behind an existing reverse proxy: no Caddy of its own, images pulled
from GHCR by tag (`KUMBUKA_VERSION`), healthchecks on every service. The server
image is `ghcr.io/kumbuka-ai/kumbuka-backend:<version>`.
[`deploy/caddy/kumbuka.caddy`](deploy/caddy/kumbuka.caddy) is the matching
snippet to `import` into the host Caddyfile, and
[`.env.prod.example`](.env.prod.example) the environment template.

## Configuration

The server reads these environment variables (defaults from
[`application.properties`](backend/server/src/main/resources/application.properties)).

| Variable | Default | Meaning |
|---|---|---|
| `QUARKUS_DATASOURCE_JDBC_URL`, `_USERNAME`, `_PASSWORD` | none | PostgreSQL connection. When absent (e.g. in tests), Quarkus Dev Services starts a container. |
| `KUMBUKA_OIDC_ISSUER` | `https://dev.kumbuka.ai/auth/realms/kumbuka` | Issuer of the realm the console signs in against. |
| `KUMBUKA_ADMIN_CLIENT_ID` | `kumbuka-admin` | Confidential web-app client of the console. |
| `KUMBUKA_ADMIN_CLIENT_SECRET` | placeholder | Its secret. Change it. |
| `KUMBUKA_KEYCLOAK_URL` | `https://dev.kumbuka.ai/auth` | Keycloak base URL for the Admin REST client. |
| `KUMBUKA_BACKEND_CLIENT_ID` | `kumbuka-backend` | Service-account client for user management. |
| `KUMBUKA_BACKEND_CLIENT_SECRET` | placeholder | Its secret. Change it. |
| `KUMBUKA_PUBLIC_BASE_URL` | `https://dev.kumbuka.ai` | Public base URL of the console and API. |
| `KUMBUKA_AUTH_BASE_URL` | `https://auth.dev.kumbuka.ai` | Public base URL of Keycloak. |
| `KUMBUKA_REALM` | `kumbuka` | Realm name. |
| `KUMBUKA_CONNECTOR_CLIENT_ID` | `kumbuka-connector` | Client id the console's connector card shows. |
| `KUMBUKA_MCP_PUBLIC_URL_TEMPLATE` | empty | Connector endpoint the console shows. Empty: none is shown, since this service serves no MCP endpoint itself. |
| `KUMBUKA_INTERNAL_ERASURE_TOKEN` | empty | Bearer secret of the two internal erasure endpoints. Empty: both refuse with 503. |
| `KUMBUKA_INTERNAL_ERASURE_TOMBSTONE` | `__former-member__` | Subject that replaces an erased member in scope provenance. |

The compose files additionally use `KUMBUKA_DOMAIN`, `KC_HOSTNAME`,
`ACME_EMAIL`, the database names, users and passwords, and
`KEYCLOAK_VERSION`; see [`.env.example`](.env.example).

### Security

- Never expose the service without TLS. Keep secrets in `.env`, which is
  ignored by git; the repository ships only `.env.example` and
  `.env.prod.example` with placeholders. Change every default password and
  client secret before deploying anywhere but your laptop.
- Bind PostgreSQL, Keycloak and the server to the internal Docker network only;
  in the local stack only Caddy publishes ports.
- Set `KUMBUKA_INTERNAL_ERASURE_TOKEN` only where the internal erasure
  endpoints are meant to be called, and to a long random value.

## Development

```bash
cd backend
mvn -B -ntp test                    # unit and @QuarkusTest suites
mvn -B -ntp verify -Pintegration    # plus the *IT integration tests
```

| Layer | Where | What it runs against |
|---|---|---|
| Unit and component | `src/test/java/**/*Test.java` (Surefire) | Quarkus test runtime; PostgreSQL via Dev Services where a test needs a database |
| Integration | `src/test/java/**/*IT.java` (Failsafe, profile `integration`) | Real PostgreSQL containers; the tenancy and read-contract tests run under the service roles and their grants |
| Read-contract probes | [`deploy/read-contract/`](deploy/read-contract/README.md) | Shell probes that migrate throwaway PostgreSQL containers and check `platform.scope_access` and `platform.tenant_id_by_alias` as each role, including red probes; the grants of `platform.tag_access` are checked by the integration test `backend/server/src/test/java/ai/kumbuka/repo/TagVocabularyIT.java` |

Boundary tests also run on every build: one fails if code of the former
memory engine reappears in this service (`MemoryEngineIsOutOfTheCoreTest`),
others hold the declared permissions against the catalogue.

CI ([`ci.yml`](.github/workflows/ci.yml)) runs `mvn verify -Pintegration`,
builds the image from the tested build, checks that the application is in it,
scans it with Trivy, runs SonarCloud, validates the Caddyfile and renders the
compose config. Further workflows: `security` (Semgrep, Trivy, Gitleaks),
`source hygiene`, `migration hygiene` and `docs fragment check`.

A release is a tag `vX.Y.Z`. [`release.yml`](.github/workflows/release.yml)
refuses a tag whose version has no section in [`CHANGELOG.md`](CHANGELOG.md),
runs the suite at the tag, pushes the scanned image as
`ghcr.io/kumbuka-ai/kumbuka-backend:{vX.Y.Z,X.Y.Z,latest}`, deploys the
libraries to GitHub Packages, and creates the GitHub release with that section
as its text:

| Artifact | Contents |
|---|---|
| `ai.kumbuka:kumbuka-server` | The Quarkus application as a library (with a Jandex index) |
| `ai.kumbuka:kumbuka-spi` | Tenancy interfaces (`TenantResolver`, `TenantContext`); no runtime dependencies |
| `ai.kumbuka:kumbuka-security-contract` | The facts of a call, the refusal reasons, the facts interface; pure Java |
| `ai.kumbuka:kumbuka-security-quarkus` | The Quarkus binding of the permission check and its conformance guard |

### Contributing

Pull requests are welcome. Three rules are worth knowing before you start:

- **Applied migrations are immutable.** Add a new `V<n>__*.sql`; never edit one
  that has shipped. The `migration hygiene` workflow enforces it.
- **Public source carries no internal references.** Explain the reasoning in
  words in code comments. The `source hygiene` workflow enforces it.
- **Every database path gets an integration test** against a real PostgreSQL,
  not only a mocked one.

## Project layout

```
backend/
  pom.xml                  reactor parent (Java 21, Quarkus 3.33.5.1)
  Dockerfile               runtime image (Temurin 21 JRE)
  spi/                     kumbuka-spi
  security-contract/       kumbuka-security-contract
  security-quarkus/        kumbuka-security-quarkus
  server/                  kumbuka-server
    src/main/java/ai/kumbuka/
      admin/               REST resources of the console API
      audit/               governance audit writer
      auth/                OIDC tenant selection, call facts, system roles
      config/              typed configuration (kumbuka.*)
      domain/              entities: team, scope, settings, user, tag, audit
      erasure/             member erasure and tenant purge
      keycloak/            Keycloak Admin REST wrapper
      repo/                repositories, including the scope-access view
      service/             write policy and scope rules
      tenancy/             tenant resolution and database binding
      util/                validators of scope slugs and tag tokens
      version/, waitlist/  version endpoint, public waitlist intake
    src/main/resources/db/migration/   Flyway migrations
docs/
  architecture/            architecture documentation, C4 model, rendered diagrams
  adr/                     architecture decision records
deploy/
  caddy/                   snippet for a host Caddy
  upgrade/                 one-off database steps (fresh install, upgrades)
  read-contract/           probes for the published read contract
postgres/init-db.sh        creates the keycloak and kumbuka databases
ops/                       operator-side deploy scripts consuming released images
docker-compose.yml         local stack
docker-compose.prod.yml    production reference
Caddyfile                  TLS and routing for the local stack
justfile                   common targets
```

## Architecture

One Quarkus application in a Maven reactor of four modules, shipped as a
container image and as libraries, on a PostgreSQL database whose schema
`platform` holds the directory and the read contract the other services read.
The architecture documentation is in [docs/architecture](docs/architecture/README.md).

## Part of Kumbuka

| Repository | What it is |
|---|---|
| [kumbuka](https://github.com/Kumbuka-ai/kumbuka) | Start here: what Kumbuka is, its concepts and documentation |
| [kumbuka-server](https://github.com/Kumbuka-ai/kumbuka-server) | **(this repository)** The core management service: scopes, members, settings and the tenancy directory |
| [kumbuka-memory](https://github.com/Kumbuka-ai/kumbuka-memory) | Memory service: curated rules, decisions and conventions |
| [kumbuka-dispatch](https://github.com/Kumbuka-ai/kumbuka-dispatch) | Dispatch service: commissioned work and its returns |
| [kumbuka-worklist](https://github.com/Kumbuka-ai/kumbuka-worklist) | Worklist service: the inventory of what is to be done |
| [kumbuka-documents](https://github.com/Kumbuka-ai/kumbuka-documents) | Documents service: documents filed in the folders of a scope |
| [kumbuka-guards](https://github.com/Kumbuka-ai/kumbuka-guards) | Conformance kit: one set of guards run against every service |
| [kumbuka-designsystem](https://github.com/Kumbuka-ai/kumbuka-designsystem) | Design tokens, components and rules for the Kumbuka interfaces |
| [cimd-proxy](https://github.com/Kumbuka-ai/cimd-proxy) | OAuth 2.1 server that lets MCP clients connect by URL alone |
| [workflows](https://github.com/Kumbuka-ai/workflows) | Shared CI security gates as reusable GitHub workflows |

## License

[GNU Affero General Public License v3.0 only](LICENSE) (`AGPL-3.0-only`).

© 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
