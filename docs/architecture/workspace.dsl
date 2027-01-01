# Copyright (c) 2027 JBAConsult - Architekturberatung Johannes Bayer-Albert
# SPDX-License-Identifier: AGPL-3.0-only
# This file is part of Kumbuka and is licensed under the GNU Affero
# General Public License v3.0 only. See the LICENSE file in the
# repository root for the full licence text.
#
# The model of kumbuka-server and its views: the single source of every
# diagram under diagrams/. Neighbours are external elements with the name they
# use for themselves. The elements are explained, with their sources in this
# repository, in README.md beside this file; the relations between the
# components are the imports between the Maven modules and the packages of
# backend/server/src/main/java/ai/kumbuka/.
workspace "kumbuka-server" "Architecture of kumbuka-server" {

    !identifiers hierarchical

    model {
        administrator = person "Administrator" "Manages the scopes, members and settings of the team through the admin console."
        member = person "Member" "Signs in through the console and manages the own profile, sessions and credentials."
        visitor = person "Visitor" "Puts an email address on the waitlist through the public intake."
        operator = person "Operator" "Runs the installation: configures and starts the stack, finishes a fresh installation and runs the upgrade steps."

        proxy = softwareSystem "Reverse proxy" "Caddy: terminates TLS, forwards /api to the server and every other path to the console." {
            tags "External"
        }
        console = softwareSystem "Admin console" "The web application of the console, a separate application behind the same origin." {
            tags "External"
        }
        keycloak = softwareSystem "Keycloak" "The identity provider: realm kumbuka with the clients kumbuka-admin and kumbuka-backend." {
            tags "External"
        }
        memory = softwareSystem "kumbuka-memory" "Memory service: curated rules, decisions and conventions." {
            tags "External"
        }
        worklist = softwareSystem "kumbuka-worklist" "Worklist service: the inventory of what is to be done." {
            tags "External"
        }
        dispatch = softwareSystem "kumbuka-dispatch" "Dispatch service: commissioned work and its returns." {
            tags "External"
        }
        provider = softwareSystem "Provider tooling" "A server-to-server caller of the internal erasure endpoints, holding their shared bearer secret." {
            tags "External"
        }
        composition = softwareSystem "Downstream composition build" "A build that embeds the published libraries of this repository in an application of its own." {
            tags "External"
        }

        server = softwareSystem "kumbuka-server" "The governance core: the directory of tenants, scopes, members and settings, and the read contract every other service reads." {
            app = container "kumbuka-server" "Serves the REST API of the admin console under /api, keeps the OIDC session, decides the declared permission of every call and writes the directory; shipped as the image kumbuka-backend and as four Maven libraries." "Java 21, Quarkus 3.33" {
                properties {
                    "modules" "server"
                }

                spi = component "kumbuka-spi" "Module spi: the tenancy interfaces a composing build may implement." "Java, no dependency"
                contract = component "kumbuka-security-contract" "Module security-contract: the facts of a call, the refusal reasons and the facts interface." "Java, no dependency"
                binding = component "kumbuka-security-quarkus" "Module security-quarkus: the permission check, the token-free path list and the facade conformance guard." "Quarkus"

                admin = component "admin" "The REST resources of the console API, the permission constants and the request and answer records." "JAX-RS"
                audit = component "audit" "Writes the rows of the governance audit." "CDI"
                auth = component "auth" "The OIDC tenant selection, the console role claims, the system roles and the community facts of a call." "Quarkus OIDC, CDI"
                config = component "config" "The typed configuration under kumbuka.* and the start-up guard of the principal claim." "SmallRye Config"
                domain = component "domain" "The entities of the directory and their enumerations." "Hibernate ORM with Panache"
                erasure = component "erasure" "The internal erasure endpoints, the member erasure and the tenant purge." "JAX-RS, CDI"
                keycloak_ = component "keycloak" "The wrapper of the Keycloak Admin REST client and its tenant seam." "Keycloak Admin REST client"
                repo = component "repo" "The repositories of scopes, settings and tags and the read of the scope view." "Panache, native SQL"
                service = component "service" "The write policy of the team and the write gate of a member." "CDI"
                tenancy = component "tenancy" "Binds the tenant to every request, transaction and migration." "Hibernate, CDI, Flyway"
                util = component "util" "The validators of scope slugs and tag tokens." "Java"
                version = component "version" "The version endpoint and the version header." "JAX-RS, Vert.x"
                waitlist = component "waitlist" "The public waitlist intake." "JAX-RS, native SQL"
            }
            store = container "platform database" "The PostgreSQL database of the installation: the schema platform with the directory, the tag vocabulary and the read contract, and the tables left in public." "PostgreSQL 16" {
                tags "Database" "External"
            }
        }

        administrator -> proxy "Uses the console and its API" "HTTPS"
        member -> proxy "Signs in, manages the own sessions" "HTTPS"
        visitor -> proxy "Submits the waitlist form" "HTTPS"
        proxy -> server.app.admin "Forwards /api" "HTTP"
        proxy -> server.app.waitlist "Forwards /api/public/waitlist-intake" "HTTP"
        proxy -> server.app.version "Forwards /api/version" "HTTP"
        proxy -> console "Forwards every other path" "HTTP"
        provider -> server.app.erasure "Calls the internal erasure endpoints" "HTTPS, bearer secret"
        operator -> server.store "Finishes a fresh installation, runs the upgrade steps" "psql"
        composition -> server.app "Embeds the published Maven artifacts" "Maven"

        server.app.admin -> server.app.audit "Records governance events through"
        server.app.admin -> server.app.config "Reads the configuration of"
        server.app.admin -> server.app.domain "Reads and writes the entities of"
        server.app.admin -> server.app.erasure "Erases a member through"
        server.app.admin -> server.app.keycloak_ "Manages users and sessions through"
        server.app.admin -> server.app.repo "Reads and writes scopes and settings through"
        server.app.admin -> server.app.service "Resolves the write policy through"
        server.app.admin -> server.app.tenancy "Is marked tenant-bound by"
        server.app.admin -> server.app.util "Validates slugs with"
        server.app.admin -> server.app.binding "Declares its permissions with"
        server.app.admin -> server.app.contract "Reads the facts of a call from"
        server.app.audit -> server.app.domain "Writes the entity of"
        server.app.audit -> server.app.tenancy "Is marked tenant-bound by"
        server.app.auth -> server.app.admin "Maps the permission constants of"
        server.app.auth -> server.app.config "Reads the tenant from"
        server.app.auth -> server.app.repo "Reads the scope view through"
        server.app.auth -> server.app.contract "Implements the facts interface of"
        server.app.auth -> server.app.binding "Maps the failure of"
        server.app.domain -> server.app.tenancy "Converts the tenant column with"
        server.app.erasure -> server.app.domain "Writes the entities of"
        server.app.erasure -> server.app.tenancy "Is marked tenant-bound by"
        server.app.erasure -> server.app.spi "Reads the tenant from"
        server.app.keycloak_ -> server.app.config "Reads the configuration of"
        server.app.repo -> server.app.config "Reads the tenant from"
        server.app.repo -> server.app.domain "Maps the entities of"
        server.app.repo -> server.app.tenancy "Is marked tenant-bound by"
        server.app.repo -> server.app.util "Validates tag tokens with"
        server.app.service -> server.app.domain "Reads the entities of"
        server.app.service -> server.app.repo "Reads scopes and settings through"
        server.app.tenancy -> server.app.config "Reads the tenant from"
        server.app.tenancy -> server.app.spi "Implements the interfaces of"
        server.app.binding -> server.app.contract "Decides on the facts of"

        server.app.domain -> server.store "Maps the tables of the directory" "JDBC"
        server.app.repo -> server.store "Reads and writes, reads platform.scope_access" "JDBC"
        server.app.tenancy -> server.store "Sets app.tenant_id per transaction and migration, migrates the schema" "JDBC, Flyway"
        server.app.erasure -> server.store "Tombstones scope provenance, deletes a purged tenant" "JDBC"
        server.app.waitlist -> server.store "Inserts into ops.waitlist_entry" "JDBC"
        server.app.auth -> keycloak "Signs administrators in" "OIDC, authorization code with PKCE"
        server.app.keycloak_ -> keycloak "Manages users, sessions and the connector secret" "Keycloak Admin REST API"

        memory -> server.store "Reads the read contract as role kumbuka_memory" "SQL over JDBC"
        worklist -> server.store "Reads the read contract as role kumbuka_worklist" "SQL over JDBC"
        dispatch -> server.store "Reads the read contract as role kumbuka_dispatch" "SQL over JDBC"
    }

    views {
        systemContext server "context" {
            include *
            include administrator member visitor console
            autoLayout lr
        }
        container server "container" {
            include *
            include administrator member visitor console
            autoLayout lr
        }
        component server.app "components" {
            include *
            autoLayout lr
        }
        # Colours and strokes come from kumbuka-c4.puml at render time. The one
        # style here is the shape of a store: without it the C4-PlantUML export
        # writes a store as a plain container, and the theme's store styles
        # (container_db, system_db) never apply.
        styles {
            element "Database" {
                shape cylinder
            }
        }
    }
}
