<!--
Copyright (c) 2027 JBAConsult - Architekturberatung Johannes Bayer-Albert
SPDX-License-Identifier: AGPL-3.0-only
This file is part of Kumbuka and is licensed under the GNU Affero
General Public License v3.0 only. See the LICENSE file in the
repository root for the full licence text.
-->

# Architecture of kumbuka-server

This document describes the server as its code stands in this repository.
Every statement names its source: a path in this repository, in parentheses,
or a public document. Paths of Java classes of the module `server` are given
below `backend/server/src/main/java/ai/kumbuka/` as `<package>/<Class>.java`;
paths of migrations below `backend/server/src/main/resources/db/migration/`;
paths of tests below `backend/server/src/test/java/ai/kumbuka/`. Classes of
the other three modules are named with their module directory. The diagrams
are rendered from [workspace.dsl](workspace.dsl) and are never edited by hand.

## Purpose and state

The server keeps the directory of an installation: the team (the tenant), its
scopes, its members and its settings (`domain/Team.java`, `domain/Scope.java`,
`domain/UserAccount.java`, `domain/TeamSettings.java`), and the tag vocabulary
of each scope (`domain/Tag.java`, `V26__platform_tag_vocabulary.sql`). It
serves the REST API of the admin console under `/api` (the resources in
`admin/`) and publishes, in its database, the read contract through which the
other services of Kumbuka learn which scopes and tags a caller may address
(`V24__platform_read_contract.sql`, `V26__platform_tag_vocabulary.sql`).

What is built at this commit:

- **The console API**: sign-in through the server as a backend for the
  frontend, the caller's profile, sessions and credentials, the overview, the
  settings, the scopes, the members and the connector card (the resources in
  `admin/`; `application.properties`, keys `quarkus.oidc.admin.*`).
- **One permission check for every method of the administration**: each
  method declares one permission, and the check of the module
  `security-quarkus` decides it against the facts of the call
  (`admin/PlatformPermission.java`,
  `backend/security-quarkus/src/main/java/ai/kumbuka/security/quarkus/DeclaredPermissionCheck.java`).
- **Fixed system roles** mapped to permissions in code (`auth/SystemRoles.java`).
- **Tenant isolation in two layers**: the tenant discriminator of the ORM on
  every entity and row-level security bound per transaction
  (`application.properties`, `quarkus.hibernate-orm.multitenant=DISCRIMINATOR`;
  `tenancy/TenantDatabaseBinding.java`; `V3__tenancy_rls.sql`).
- **An append-only governance audit** of scope lock and unlock, member erasure
  and cancelled invitations (`audit/TeamAuditService.java`,
  `V14__governance_audit.sql`; the actions `scope.lock`, `scope.unlock`,
  `member.erase` and `member.invite_cancel` in `admin/`).
- **The tag vocabulary** (declare, list, withdraw) as a repository without a
  REST endpoint, called in-process by a build that embeds the server
  (`repo/TagRepository.java`, its class documentation).
- **Two internal erasure endpoints** that refuse every valid call with 503
  before anything changes, because the erasure across the services is not
  built (`erasure/ErasurePathIncomplete.java`,
  `erasure/EraseSubjectResource.java`, `erasure/PurgeTenantResource.java`).

A standalone installation runs one tenant, whose id is configured
(`tenancy/DefaultSingleTenantResolver.java`; `application.properties`,
`kumbuka.tenant-id`). The server holds no memory entries and serves no MCP
endpoint; a test rejects the return of either (`boundary/MemoryEngineIsOutOfTheCoreTest.java`,
see [Components](#components)). The tables `memory` and `content_relation`
that earlier migrations created stay in the schema `public` and are read or
written by no class of this repository (see [Data model](#data-model)).

## Context

![Context](diagrams/context.svg)

| Neighbour | What it does with the server | Protocol | Source |
|---|---|---|---|
| Administrator | manages scopes, members, settings and the connector card through the admin console | HTTPS, REST with a session cookie | the resources in `admin/` |
| Member | signs in, reads and changes the own profile, ends the own sessions, removes the own credentials | HTTPS, REST with a session cookie | `admin/SessionResource.java`, `admin/SessionsResource.java`, `admin/CredentialsResource.java` |
| Visitor | puts an email address on the waitlist | HTTPS, REST without a token | `waitlist/WaitlistIntakeResource.java` |
| Reverse proxy (Caddy) | terminates TLS, forwards `/api` and `/api/*` to the server and every other path to the console | HTTP | `Caddyfile`, `deploy/caddy/kumbuka.caddy` |
| Admin console | the separate web application of the console, on the same origin | HTTP behind the proxy | `Caddyfile` (`reverse_proxy kumbuka-console:3000`), `docker-compose.yml` (commented service) |
| Keycloak | signs administrators in (authorization code with PKCE, client `kumbuka-admin`); manages users, sessions and the connector secret through its Admin REST API (client `kumbuka-backend`, client credentials) | OIDC; Keycloak Admin REST API | `application.properties` (`quarkus.oidc.admin.*`, `quarkus.keycloak.admin-client.*`), `keycloak/KeycloakAdminService.java` |
| kumbuka-memory, kumbuka-worklist, kumbuka-dispatch | read the read contract in the database of the server, each under a role of its own | SQL over JDBC | `V24__platform_read_contract.sql`, `V26__platform_tag_vocabulary.sql` (the `GRANT` statements) |
| Provider tooling | calls the internal erasure endpoints with the shared bearer secret | HTTPS | `erasure/EraseSubjectResource.java`, `erasure/ErasureConfig.java` |
| Downstream composition build | embeds the published Maven artifacts in an application of its own | Maven | `.github/workflows/release.yml` (step "Deploy to GitHub Packages"), `backend/server/pom.xml` (`jandex-maven-plugin`) |
| Operator | configures and starts the stack, finishes a fresh installation, runs the upgrade steps and the deploy scripts | environment; `psql`; shell | `.env.example`, `deploy/upgrade/README.md`, `ops/scripts/` |

The server calls no other service over HTTP than Keycloak, and it emits or
consumes no events: `backend/server/pom.xml` carries no messaging extension
and no REST client beyond `quarkus-keycloak-admin-rest-client`, and no main
source names another client (`backend/*/src/main`, searched for `RestClient`,
`java.net.http`, `HttpClient`, `WebClient`, `URLConnection`, `kafka`, `amqp`,
`jms`, `@Incoming`, `@Outgoing` and `pg_notify`). The other
services never call the server; they read its decisions from the database
(the grants in `V21__platform_tenancy_directory.sql` to
`V26__platform_tag_vocabulary.sql`).

## Container

![Containers](diagrams/container.svg)

The one application is shipped in two roles, built from the same reactor
(`backend/pom.xml`, modules `spi`, `security-contract`, `security-quarkus`,
`server`).

| Role | What it is | Source |
|---|---|---|
| Standalone application | one Quarkus 3.33 application on Java 21, shipped as the container image `ghcr.io/kumbuka-ai/kumbuka-backend` on `eclipse-temurin:21-jre-alpine`, listening on port 8080, running as user 1000, behind a reverse proxy | `backend/pom.xml` (`quarkus.platform.version`), `backend/Dockerfile`, `.github/workflows/release.yml`, `docker-compose.yml`, `Caddyfile` |
| Library | the four modules published to GitHub Packages as `ai.kumbuka:kumbuka-spi`, `ai.kumbuka:kumbuka-security-contract`, `ai.kumbuka:kumbuka-security-quarkus` and `ai.kumbuka:kumbuka-server`, with the parent `ai.kumbuka:kumbuka-parent`; `kumbuka-server` carries a Jandex index, so a build that embeds it discovers its beans without configuration | `.github/workflows/release.yml` (`mvn ... -pl spi,security-contract,security-quarkus,server -am deploy`), `backend/pom.xml` (`distributionManagement`), `backend/server/pom.xml` (`jandex-maven-plugin`) |
| Store | one PostgreSQL database, migrated by the application at start with Flyway | `application.properties` (`quarkus.flyway.migrate-at-start`), `docker-compose.yml` (`postgres:16-alpine`), the migrations |

The Dockerfile takes the tested build as a named context (`app`), so CI and
the release ship the build the suite ran on; without that context it compiles
in its own Maven stage (`backend/Dockerfile`, stages `build` and `app`;
`.github/workflows/release.yml`, step "docker build"). The image runs the
Quarkus fast-jar (`backend/Dockerfile`, `ENTRYPOINT`).

In the library role the server reports two versions: the version of the
application that embeds it and the version of the module itself
(`version/VersionResource.java`; `backend/server/pom.xml`, the filtered
resource `META-INF/kumbuka-server.version`).

The local stack runs PostgreSQL, Keycloak, the server and Caddy
(`docker-compose.yml`, `justfile`); `docker-compose.prod.yml` is the reference
for a deployment behind an existing reverse proxy, and `ops/` holds the
scripts that deploy released images on a host (`ops/README.md`,
`ops/scripts/deploy.sh`).

## Components

![Components](diagrams/components.svg)

One component per Maven module and one per package of the module `server`
below `backend/server/src/main/java/ai/kumbuka/`. The arrows of the diagram are
the dependencies of the `pom.xml` files and the imports between the packages
at this commit.

| Module | What it holds | Depends on |
|---|---|---|
| `spi` (`kumbuka-spi`) | the tenancy interfaces a composing build may implement, in the package `ai.kumbuka.tenancy` | nothing (`backend/spi/pom.xml`) |
| `security-contract` (`kumbuka-security-contract`) | the facts of a call, the elements of its scope set, the refusal reasons and the facts interface, in plain Java | nothing outside the test scope (`backend/security-contract/pom.xml`) |
| `security-quarkus` (`kumbuka-security-quarkus`) | the Quarkus binding of the permission check, the token-free path list, the producer of the current facts and the facade conformance guard | `security-contract`; Quarkus in scope `provided` (`backend/security-quarkus/pom.xml`) |
| `server` (`kumbuka-server`) | the application, in the packages below | `spi`, `security-contract`, `security-quarkus` (`backend/server/pom.xml`) |

| Package of `server` | What it holds | Depends on |
|---|---|---|
| `admin` | the REST resources of the console API under `/api`, the permission constants, the request and answer records, the mapping of scope errors to HTTP | `audit`, `config`, `domain`, `erasure`, `keycloak`, `repo`, `service`, `tenancy`, `util`; `security-contract`, `security-quarkus` |
| `audit` | the writer of the governance audit | `domain`, `tenancy` |
| `auth` | the selection of the OIDC tenant by path, the console's role claims, the system roles and the community facts of a call | `admin`, `config`, `repo`; `security-contract`, `security-quarkus` |
| `config` | the typed configuration under `kumbuka.*` and the start-up guard of the principal claim | nothing of this service |
| `domain` | the entities of the directory and their enumerations | `tenancy` |
| `erasure` | the internal erasure endpoints, the member erasure and the tenant purge | `domain`, `tenancy`; `spi` |
| `keycloak` | the wrapper of the Keycloak Admin REST client and its tenant seam | `config` |
| `repo` | the repositories of scopes, settings and tags and the read of the scope view | `config`, `domain`, `tenancy`, `util` |
| `service` | the write policy of the team and the write gate of a member | `domain`, `repo` |
| `tenancy` | the binding of the tenant to every request, transaction and migration | `config`; `spi` |
| `util` | the validators and the pattern of scope slugs and tag tokens | nothing of this service |
| `version` | the version endpoint and the version header | nothing of this service |
| `waitlist` | the public waitlist intake | nothing of this service |

The direction is acyclic: no package imports one that imports it, directly or
through others (the imports in `backend/server/src/main/java/ai/kumbuka/`).
`auth` depends on `admin` for the permission constants alone (the static
imports in `backend/server/src/main/java/ai/kumbuka/auth/`). The module `spi`
and the package `tenancy` of `server` share the package name
`ai.kumbuka.tenancy`, and the package `tenancy` carries the default
implementations of the interfaces of `spi` (see [Interfaces](#interfaces)).

No test checks the direction of the packages. Three tests check rules about
the packages and the modules:

- `boundary/MemoryEngineIsOutOfTheCoreTest.java` rejects, in the shipped
  sources, the build files, the Dockerfile, the operational files and the
  workflows (comments stripped, Markdown and the migrations not searched), a
  memory verb, the route `/mcp`, the MCP server extension, the named types of
  the former memory engine and the packages `ai.kumbuka.mcp`,
  `ai.kumbuka.overlay` and `ai.kumbuka.wellknown`.
- `tenancy/TenantRawSqlArchitectureTest.java` rejects a class of the main tree
  that issues native SQL or raw JDBC without carrying `@TenantBound`, other
  than the three classes of the packages `tenancy` and `waitlist` on the
  allowlist written in the test.
- The enforcer rule `contract-has-no-dependency` of
  `backend/security-contract/pom.xml` rejects every dependency of
  `security-contract` outside the test scope, transitively;
  `BannedDependencyCasesTest` and the invoker projects under
  `backend/security-contract/src/test/resources/banned-dependency/` build a
  dependency in scope `compile`, `runtime` and `provided` and expect each to be
  rejected.

## Interfaces

**REST.** The resources under `/api` and the permission each method declares:

| Path | Methods | Permission | Source |
|---|---|---|---|
| `/api/auth/login` | GET | authenticated (an anonymous call is redirected to the sign-in) | `admin/AuthLoginResource.java` |
| `/api/auth/callback`, `/api/auth/logout` | GET | the OIDC flow of Quarkus | `application.properties` (`quarkus.oidc.admin.authentication.redirect-path`, `quarkus.oidc.admin.logout.path`) |
| `/api/auth/me` | GET, PATCH | authenticated | `admin/SessionResource.java` |
| `/api/sessions`, `/api/sessions/{id}`, `/api/sessions/logout-others` | GET, DELETE, POST | authenticated (own sessions) | `admin/SessionsResource.java` |
| `/api/credentials`, `/api/credentials/{id}` | GET, DELETE | authenticated (own credentials) | `admin/CredentialsResource.java` |
| `/api/overview` | GET | `platform.tenant.read` | `admin/AdminOverviewResource.java` |
| `/api/settings` | GET / PATCH | `platform.tenant.read` / `platform.tenant.configure` | `admin/AdminSettingsResource.java` |
| `/api/scopes` | GET / POST | `platform.tenant.read` / `platform.scope.create` | `admin/AdminScopesResource.java` |
| `/api/scopes/{slug}`, `{slug}:archive`, `:unarchive`, `:lock`, `:unlock` | PATCH, POST | `platform.scope.update` | `admin/AdminScopesResource.java` |
| `/api/users`, `/api/users/directory` | GET | `platform.member.read` | `admin/AdminUsersResource.java` |
| `/api/users` | POST | `platform.member.admit` | `admin/AdminUsersResource.java` |
| `/api/users/{id}` | PATCH / DELETE | `platform.assignment.update` / `platform.member.admit` | `admin/AdminUsersResource.java` |
| `/api/users/{id}/resend-invite` | POST | `platform.member.admit` | `admin/AdminUsersResource.java` |
| `/api/users/{id}/erase` | POST | `platform.member.end` | `admin/AdminUsersResource.java` |
| `/api/connector`, `/api/connector/secret/rotate` | GET / POST | `platform.tenant.read` / `platform.tenant.configure` | `admin/AdminConnectorResource.java` |
| `/api/version` | GET | none | `version/VersionResource.java` |
| `/api/public/waitlist-intake` | POST | none | `waitlist/WaitlistIntakeResource.java` |
| `/api/internal/erase-subject`, `/api/internal/purge-tenant` | POST | the shared bearer secret `kumbuka.internal.erasure.token`; 503 when it is unset | `erasure/EraseSubjectResource.java`, `erasure/PurgeTenantResource.java`, `erasure/ErasureConfig.java` |

The sign-in is the OIDC web-application tenant `admin`, selected for every
path below `/api/` (`auth/PathBasedTenantResolver.java`): the server keeps the
tokens, the browser holds a secure cookie with `SameSite=Lax`, and an expired
access token is refreshed from the stored refresh token
(`application.properties`, `quarkus.oidc.admin.*`). The principal is the
token's `sub`; the start is refused when that pin is not effective
(`config/OidcPrincipalClaimGuard.java`).

**The permission check.** Every public method of the five administration
resources (`admin/AdminConnectorResource.java`, `admin/AdminOverviewResource.java`,
`admin/AdminScopesResource.java`, `admin/AdminSettingsResource.java`,
`admin/AdminUsersResource.java`) declares one permission of the form `platform.<object>.<act>` and addresses
the tenant (`@PermissionsAllowed` with
`backend/security-quarkus/src/main/java/ai/kumbuka/security/quarkus/ScopelessPermission.java`
in the resources; `admin/PlatformPermission.java`). The check decides it
against the facts of the call: no facts, a permission the facts do not hold,
or a declaration in another form is refused
(`backend/security-quarkus/src/main/java/ai/kumbuka/security/quarkus/DeclaredPermissionCheck.java`,
its class documentation). A method without a declaration is refused by
`quarkus.security.deny-unannotated-members=true`
(`backend/security-quarkus/src/main/resources/META-INF/microprofile-config.properties`).
An anonymous call is refused unless its path is on the token-free list: the
health and metrics paths under `/q` and the four paths of
`kumbuka.security.token-free-paths` (`application.properties`;
`backend/security-quarkus/src/main/java/ai/kumbuka/security/quarkus/TokenFreePaths.java`,
`TokenRequiredPolicy.java`). The roles and what they grant: `owner` every
permission of the table, `administration` every permission but the three of
the tag vocabulary, `memory-reader`, `worklist-reader` and `dispatch-reader`
`platform.tag.read`, `platform-tag-steward` `platform.tag.declare` and
`platform.tag.withdraw`; every other role nothing (`auth/SystemRoles.java`).

**Extension points.** Interfaces with a default implementation that a build
which embeds the server may replace by a bean of its own; a default marked
`@DefaultBean` stands down when such a bean exists
([Quarkus CDI reference](https://quarkus.io/guides/cdi-reference), "Default
beans").

| Interface | What it decides | Default here |
|---|---|---|
| `TenantResolver` (`backend/spi/src/main/java/ai/kumbuka/tenancy/TenantResolver.java`) | the tenant of the current request | `tenancy/DefaultSingleTenantResolver.java` (`@DefaultBean`): the configured `kumbuka.tenant-id` |
| `TenantContext` (`backend/spi/src/main/java/ai/kumbuka/tenancy/TenantContext.java`) | the effective tenant of a thread, and a programmatic binding of another one; the ORM and the database binding read the tenant only here | `tenancy/RequestScopedTenantContext.java` (`@ApplicationScoped`, not `@DefaultBean`) |
| `CallFactsSource` (`backend/security-contract/src/main/java/ai/kumbuka/security/contract/CallFactsSource.java`) | the facts of a call: subject, actor, roles, permissions, scopes, tenant, channel, authentication | `auth/CommunityCallFacts.java` (`@DefaultBean`): from the verified token, the system roles and the shared scopes of `platform.scope_access` |
| `TenantUserScope` (`keycloak/TenantUserScope.java`) | which Keycloak users a user operation may touch, and how a new user is enrolled in the tenant | `keycloak/DefaultTenantUserScope.java` (`@DefaultBean`): every realm user, no enrolment |

The Quarkus binding of the facts (`security-quarkus`) ships no
`CallFactsSource`: a service that embeds it without one does not build
(`backend/security-quarkus/src/main/java/ai/kumbuka/security/quarkus/CallFactsAugmentor.java`,
class documentation). A service that embeds the binding checks its own
facade against a catalogue written in its tests with
`backend/security-quarkus/src/main/java/ai/kumbuka/security/quarkus/conformance/FacadeConformanceGuard.java`;
this repository does so in `architecture/FacadeConformanceTest.java`.

**The read contract.** What the migrations publish in the schema `platform`
for the other services, and to whom:

| Object | Answers | Granted to | Source |
|---|---|---|---|
| `platform.scope_access` (view) | the scopes the subject bound in `app.subject` may enter in the tenant bound in `app.tenant_id`, with `scope_id`, `tenant_id`, `slug`, `archived`, `kind`, `locked` and `can_write`; `global` and `project` for every active member, `private` for its author where one is recorded and for every active member where none is; `can_write` false on a locked scope and, on a shared scope, for a muted member | `kumbuka_worklist`, `kumbuka_dispatch`, `kumbuka_memory` | `V24__platform_read_contract.sql` (sections 4 and 5), `V21__platform_tenancy_directory.sql`, `V22__memory_service_directory_reader.sql` |
| `platform.tag_access` (view) | the tags of the scopes `platform.scope_access` answers for the caller, with `tag_id`, `scope_id`, `token`, `description` and `status` | the same three roles | `V26__platform_tag_vocabulary.sql` (sections 3 and 4) |
| `platform.tenant_id_by_alias(text)` (function) | the tenant id behind a tenant alias, or none | the three service roles and the server's runtime role `kumbuka` | `V24__platform_read_contract.sql` (section 3), `V25__core_runtime_role_executes_alias_resolution.sql` |

Both views carry no `security_invoker` and read their tables with the
privileges of their owner; the tenant predicate stands in the definition of
`platform.scope_access` itself, and an unset setting answers no row
(`V24__platform_read_contract.sql`, section 4; `V26__platform_tag_vocabulary.sql`,
header). The function is owned by the role `kumbuka_alias_resolver`, which
cannot log in and holds `SELECT` on the columns `tenant_id` and `alias` of
`platform.team` and one policy addressed to it alone
(`V24__platform_read_contract.sql`, section 2). The server reads
`platform.scope_access` itself for the scope set of the facts of a call and
for the tag vocabulary (`repo/ScopeAccessRepository.java`,
`repo/TagRepository.java`). The measurements that shaped the contract and the
shell probes are in
[deploy/read-contract/README.md](../../deploy/read-contract/README.md); the
probes check `platform.scope_access` and `platform.tenant_id_by_alias` as each
role, with red probes (`deploy/read-contract/test/read-contract-probe.sh`), and
do not cover `platform.tag_access`. The grants of `platform.tag_access` are
checked by the integration test
`backend/server/src/test/java/ai/kumbuka/repo/TagVocabularyIT.java`.

**Self-description.** `GET /api/version` answers the name of the running
application, its version and the version of this module
(`version/VersionResource.java`); every response carries the header
`X-Kumbuka-Version`, on the JAX-RS and on the Vert.x routes
(`version/VersionHeaderFilter.java`, `version/VersionRouteHeaderFilter.java`).
`/q/health` is served by the SmallRye Health extension without checks of the
server's own (`application.properties`, `quarkus.smallrye-health.root-path`;
`backend/server/pom.xml`).

## Data model

The store is one PostgreSQL database. Its tables, policies, functions, roles
and grants are written by the migration line `V1` to `V26` in
`backend/server/src/main/resources/db/migration/`; there is no `V5`
(`V6__scope_stats_projection.sql`, header). Hibernate only validates the
mapping (`application.properties`,
`quarkus.hibernate-orm.database.generation=validate`).

| Schema | Object | Purpose | Created in |
|---|---|---|---|
| `platform` | `team` | the tenant, with its `alias`, the routing key of the tenant | `V1`, `alias` in `V7__team_alias.sql` |
| `platform` | `user_account` | a member: Keycloak `sub`, email, display name, role, status, mute flag, locale, onboarding state, presentation settings | `V1`, columns in `V2`, `V9`, `V11`, `V15`, `V17`, `V18` |
| `platform` | `scope` | a scope: id, slug, name, description, kind `private`, `project` or `global`, `fixed`, `archived`, `locked`, `created_by` | `V1`, columns in `V2` and later |
| `platform` | `team_settings` | one row per tenant: write policy, default scope, who may create scopes | `V2__scope_settings_source.sql`, key in `V4` |
| `platform` | `scope_stats` | per-scope entry counts of shared scopes | `V6__scope_stats_projection.sql` |
| `platform` | `governance_audit` | the append-only governance audit | `V14__governance_audit.sql` |
| `platform` | `tag` | the tag vocabulary of a scope | `V26__platform_tag_vocabulary.sql` |
| `platform` | `scope_access`, `tag_access`, `tenant_id_by_alias` | the read contract (see [Interfaces](#interfaces)) | `V21`, `V24`, `V26` |
| `public` | `memory`, `content_relation` | the entries of the former memory engine; no class of this repository maps or reads them | `V1`, `V16__contentunit_mnemonic_head.sql` |

The schema `platform` was created by `V21__platform_tenancy_directory.sql`;
`V23__relocate_to_platform.sql` moved the six tables `governance_audit`,
`scope`, `scope_stats`, `team`, `team_settings` and `user_account` into it
from `public`. The entities name their tables without a schema
(`domain/*.java`, `@Table`); the runtime role finds them through its
`search_path` `platform, public`, which `postgres/init-db.sh` sets on the role
and `deploy/upgrade/stage-f-relocate-history.sql` sets on an existing
installation. Flyway's history table `flyway_schema_history` is moved into
`platform` by that upgrade step, not by a migration
(`V23__relocate_to_platform.sql`, header; `deploy/upgrade/README.md`).

**Tenancy in the store.** Each of the nine tables the chain creates (the table
above) carries `tenant_id`; row-level security is enabled and forced on each, with a policy that compares `tenant_id` with
`current_setting('app.tenant_id', true)` and so matches no row when nothing
bound a tenant (`V3__tenancy_rls.sql`, `V6`, `V14`, `V16`, `V26`). The ORM
filters on the tenant as a second layer (`application.properties`,
`quarkus.hibernate-orm.multitenant=DISCRIMINATOR`;
`tenancy/HibernateTenantResolver.java`). The binding sets `app.tenant_id`
transaction-locally in every method marked `@TenantBound`
(`tenancy/TenantBindingInterceptor.java`, `tenancy/TenantDatabaseBinding.java`)
and before every migration (`tenancy/TenantyMigrationCallback.java`,
registered in `application.properties`, `quarkus.flyway.callbacks`).

**The governance audit is append-only.** Two triggers refuse every update and
delete of `governance_audit` (`V14__governance_audit.sql`,
`governance_audit_no_update`, `governance_audit_no_delete`).

**Roles the chain creates or names.** `kumbuka_ops_reader`, `BYPASSRLS`, with
`SELECT` on `scope_stats`, `user_account`, `team_settings`, `team` and on
listed columns of `scope` (`V6__scope_stats_projection.sql`); the service roles
`kumbuka_worklist`, `kumbuka_memory` and `kumbuka_dispatch`, the last created
or renamed from `kumbuka_logbook` (`V21`, `V22`, `V24` section 1);
`kumbuka_alias_resolver` (`V24`, section 2); the server's runtime role
`kumbuka`, created where absent (`V25__core_runtime_role_executes_alias_resolution.sql`).
`postgres/init-db.sh` creates the roles of `V6`, `V21` and `V22` in advance,
because the runtime role that migrates in the local stack may not create
roles (its header).

**The rules of the line.** A workflow refuses a pull request that modifies,
deletes, renames or retypes a migration that existed at the last release tag
(`.github/workflows/migration-immutability.yml`). The line is not additive
throughout: `V16__contentunit_mnemonic_head.sql` drops columns and an index of
`memory`, and `V20__drop_protected_delete_block.sql` drops a trigger and its
function.

## Configuration and operation

| Setting | Default | Meaning | Source |
|---|---|---|---|
| `QUARKUS_DATASOURCE_JDBC_URL`, `_USERNAME`, `_PASSWORD` | none | the database; without them Quarkus Dev Services starts one in tests and development | `application.properties` (comment above `quarkus.datasource.db-kind`) |
| `KUMBUKA_OIDC_ISSUER`, `KUMBUKA_ADMIN_CLIENT_ID`, `KUMBUKA_ADMIN_CLIENT_SECRET` | a development issuer, `kumbuka-admin`, a placeholder | the realm and the confidential client of the console sign-in | `application.properties` (`quarkus.oidc.admin.*`) |
| `KUMBUKA_KEYCLOAK_URL`, `KUMBUKA_BACKEND_CLIENT_ID`, `KUMBUKA_BACKEND_CLIENT_SECRET` | a development URL, `kumbuka-backend`, a placeholder | the Admin REST client and its service account | `application.properties` (`quarkus.keycloak.admin-client.*`) |
| `KUMBUKA_PUBLIC_BASE_URL`, `KUMBUKA_AUTH_BASE_URL`, `KUMBUKA_REALM`, `KUMBUKA_CONNECTOR_CLIENT_ID`, `KUMBUKA_MCP_PUBLIC_URL_TEMPLATE` | development values, `kumbuka`, `kumbuka-connector`, empty | what the console shows about the installation and the connector | `application.properties` (`kumbuka.*`), `config/MemoryConfig.java` |
| `kumbuka.console-base-url` | unset | where Keycloak sends a user after the password setup; unset: Keycloak's own page | `config/MemoryConfig.java`, `keycloak/KeycloakAdminService.java` |
| `kumbuka.tenant-id` | `00000000-0000-0000-0000-000000000001` | the tenant of a standalone installation | `application.properties`, `tenancy/DefaultSingleTenantResolver.java` |
| `KUMBUKA_INTERNAL_ERASURE_TOKEN`, `KUMBUKA_INTERNAL_ERASURE_TOMBSTONE` | empty, `__former-member__` | the bearer secret of the internal erasure endpoints, and the subject that replaces an erased member in scope provenance | `application.properties`, `erasure/ErasureConfig.java` |
| `kumbuka.security.token-free-paths` | the four paths named in [Interfaces](#interfaces) | the paths an anonymous call may reach beside `/q` | `application.properties`, `backend/security-quarkus/src/main/java/ai/kumbuka/security/quarkus/SecurityBindingConfig.java` |

The full list with the compose variables is in the
[README](../../README.md#configuration).

**Start.** On start the server migrates the database with Flyway, binding the
tenant before every migration, and refuses a non-empty schema without a
history rather than baselining it (`application.properties`, `quarkus.flyway.*` and the
comment above `quarkus.flyway.baseline-on-migrate`). It refuses to start when
the principal of the OIDC tenant `admin` is not pinned to `sub`
(`config/OidcPrincipalClaimGuard.java`) and when a declared token-free path is
not a literal path below the root
(`backend/security-quarkus/src/main/java/ai/kumbuka/security/quarkus/TokenRequiredPolicy.java`).

**A fresh installation and an upgrade.** After the first start of a fresh
installation, `deploy/upgrade/finish-fresh-install.sh` moves the Flyway
history into `platform`; without it the second start is refused. An existing
installation runs `deploy/upgrade/stage-f-relocate-history.sql` before the
image that carries `V23`. Both are described, with their tests under
`deploy/upgrade/test/`, in [deploy/upgrade/README.md](../../deploy/upgrade/README.md).
`postgres/init-db.sh` creates the databases `keycloak` and `kumbuka`, their
users and the roles the chain grants to, and sets the `search_path` of the
runtime role (its header).

**Deployment.** `docker-compose.yml` runs the local stack, in which only Caddy
and, under the profile `dev-mail`, MailHog publish ports; `docker-compose.prod.yml` and
`deploy/caddy/kumbuka.caddy` are the reference for a host with a reverse proxy
of its own. `ops/` holds a host's deploy, rollback and backup scripts that
pull released images by tag (`ops/scripts/deploy.sh`, `ops/scripts/rollback.sh`,
`ops/scripts/backup.sh`, `ops/compose.prod.yml`).

**Logs.** Every line has the form `HH:mm:ss LEVEL [category] (thread) message`;
the category `ai.kumbuka` logs at DEBUG (`application.properties`,
`quarkus.log.*`). The security binding logs a refusal with the declared
permission and the reason, never the subject
(`backend/security-quarkus/src/main/java/ai/kumbuka/security/quarkus/SecurityLog.java`).

**Release.** A tag `vX.Y.Z` is refused without a section in `CHANGELOG.md`;
otherwise the suite runs at the tag, the image is built from that build,
checked for its application, scanned and pushed under the tag, the bare
version and `latest`, the libraries are deployed to GitHub Packages from the
same classes, and a GitHub release carries the section
(`.github/workflows/release.yml`).

## Quality and tests

| Level | What it proves | Where |
|---|---|---|
| Unit and component tests (Surefire; at this commit 42 classes `*Test` in `server`, 15 in `security-quarkus`, 4 in `security-contract`) | logic, resources with mocked collaborators, the binding in small Quarkus applications, the architecture rules | `backend/server/src/test/java/ai/kumbuka/`, `backend/security-quarkus/src/test/java/`, `backend/security-contract/src/test/java/` |
| Integration tests (Failsafe; at this commit 16 classes `*IT` in `server`) | calls and statements against a real PostgreSQL started by Quarkus Dev Services or Testcontainers | `backend/server/src/test/java/ai/kumbuka/` (`backend/server/pom.xml`, `maven-failsafe-plugin`, profile `integration`) |
| Read-contract probes | `platform.scope_access` and `platform.tenant_id_by_alias` as each role, with red probes, against throwaway PostgreSQL containers; not `platform.tag_access` | `deploy/read-contract/test/read-contract-probe.sh`, [deploy/read-contract/README.md](../../deploy/read-contract/README.md) |
| Grants of `platform.tag_access` (Failsafe) | `SELECT` on the view and no privilege on `platform.tag` for each service role, asked of the catalogue and measured as the role | `backend/server/src/test/java/ai/kumbuka/repo/TagVocabularyIT.java` |
| Upgrade probe | the relocation of the Flyway history | `deploy/upgrade/test/stage-f-probe.sh` |
| Mutation tests | the plain unit tests of a listed set of classes, on request | `backend/server/pom.xml`, profile `mutation` |

What is proven against a real database, by the tests named:

- tenant isolation on the ORM path, on the row-level security path and for a
  write under a foreign tenant (`tenancy/CrossTenantIsolationIT.java`), and
  that `app.tenant_id` is set inside the transaction of a `@TenantBound`
  method (`tenancy/TenantGucBindingIT.java`);
- that the migration callback fires, with the chain migrated by an
  unprivileged role (`tenancy/MigrationCallbackWitnessIT.java`);
- the answers of `platform.scope_access` under a non-superuser owner, run in CI
  against PostgreSQL 16 and 18.6 (`tenancy/PlatformScopeAccessIT.java`;
  `.github/workflows/ci.yml`, job `tenancy-directory-matrix`), the scope set of
  the facts read under the runtime role `kumbuka`
  (`repo/ScopeAccessRepositoryIT.java`) and the tag vocabulary with
  `platform.tag_access` (`repo/TagVocabularyIT.java`);
- the checks of `team.alias` (`tenancy/TeamAliasConstraintIT.java`) and the
  idempotency of `V19` (`migration/ContentUnitChannelDeletedFlagMigrationIT.java`);
- the permission check of every administration method under the catalogue
  roles (`admin/AdminPermissionCheckIT.java`), the console's role claims
  (`auth/ConsoleTokenIT.java`), a failing facts source
  (`auth/ThrowingFactsSourceIT.java`) and the token-free paths
  (`auth/TokenFreePathsIT.java`);
- that both erasure endpoints refuse before any row changes
  (`erasure/ErasureEndpointsRefuseIT.java`,
  `erasure/ErasureUnconfiguredRefusalIT.java`), the scope lock through REST
  (`admin/ScopeLockRestIT.java`) and the waitlist intake
  (`waitlist/WaitlistIntakeIT.java`).

Tests that hold the code against a table written in the test:
`architecture/FacadeConformanceTest.java` rejects a public method of the five
administration resources that declares no permission, another permission than
its row, or has no row; `architecture/PermissionCatalogueTest.java` rejects a
role mapping in `auth/SystemRoles.java` that differs from the table in the
test; `tenancy/TenantIdCompletenessTest.java` rejects one of the entities
`Scope`, `Tag`, `Team`, `TeamSettings` and `UserAccount` without `@TenantId`;
`util/SlugPatternsPinTest.java` rejects a change of the slug pattern string.

CI runs `mvn -B -ntp verify -Pintegration`, builds the image from the tested
build, checks that the application is in it, scans it, runs the code-quality
analysis, validates the Caddyfile and renders the compose configuration
(`.github/workflows/ci.yml`); further workflows run the shared security gates
(`.github/workflows/security.yml`), the check for internal references in
tracked sources (`.github/workflows/no-internal-ids.yml`), the migration gate
(`.github/workflows/migration-immutability.yml`), the trailers of a pull
request description (`.github/workflows/pr-trailers.yml`) and the check of the
documentation fragment (`.github/workflows/docs-fragment-check.yml`).

## Open points and risks

- **No test of the package direction.** The direction in
  [Components](#components) is measured from the imports at this commit; no
  test rejects a new import against it. Is a rule wanted?
- **`scope_stats` without a writer.** The table and the grant of
  `kumbuka_ops_reader` stand (`V6__scope_stats_projection.sql`), and
  `backend/server/pom.xml` still carries `quarkus-scheduler` with the comment
  that it serves the refresher of that table, but no class of the main tree
  is scheduled or writes `scope_stats` (`backend/server/src/main/java`,
  searched for `@Scheduled` and `scope_stats`). Who keeps the table current?
- **The grants of `kumbuka_ops_reader` after the move.** `V6` granted the role
  `USAGE` on `public` and `SELECT` on tables that `V23` moved to `platform`;
  the chain grants it no `USAGE` on `platform` (`V21` and `V23`, headers). How
  does that role reach the moved tables?
- **The tables left in `public`.** `memory` and `content_relation` are read by
  no class of this repository, and `TenantDataPurgeService` no longer deletes
  them (`erasure/TenantDataPurgeService.java`, class documentation). When are
  they removed, and by which migration line?
- **The erasure path.** Both internal erasure endpoints refuse every valid
  call until the erasure across the services is built
  (`erasure/ErasurePathIncomplete.java`); `POST /api/users/{id}/erase`
  tombstones the scope provenance and deletes the Keycloak user, but erases no
  content (`admin/AdminUsersResource.java`, documentation of `erase`).
- **Placeholder passwords.** `V21`, `V22`, `V24`, `V25` and
  `postgres/init-db.sh` create roles with fixed placeholder passwords that a
  deployment has to replace; nothing in the server checks that it did.
- **One tenant per installation.** The standalone tenant is configured, not
  derived from the caller (`tenancy/DefaultSingleTenantResolver.java`); how an
  installation with several tenants resolves them is left to a build that
  replaces `TenantResolver`.
- **Stale sentences in kept documents.** `ops/README.md` describes a host that
  routes `/mcp` and `/.well-known/*` to this server, which serves neither
  (`boundary/MemoryEngineIsOutOfTheCoreTest.java`); `deploy/read-contract/README.md`
  names two objects of the read contract, while `V26` added `platform.tag_access`.
  Several records under `docs/adr/` describe the memory engine that left the
  server. `docs/adr/0010-keycloak-theme.md` and `design/keycloak/index.html`
  point at `docs/keycloak-skin-handoff.md`, a design handover removed from
  `docs/` as working material. Which of them are updated, and where?
- **The waitlist table.** `waitlist/WaitlistIntakeResource.java` inserts into
  `ops.waitlist_entry`, which no migration of this repository creates; the
  test creates a copy of its shape (`waitlist/WaitlistIntakeIT.java`). Where
  is the definition an installation of this repository alone gets it from?
