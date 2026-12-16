// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.config;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;
import io.smallrye.config.WithName;

import java.util.Optional;
import java.util.UUID;

/**
 * Typed configuration for the kumbuka app. Backed by `kumbuka.*` keys in
 * application.properties (which are in turn fed from environment variables).
 *
 * Note: the write-scope policy and the create-scopes policy live in the
 * {@code team_settings} table, and the admin UI manages them at runtime. Only
 * deployment-time wiring stays in this interface.
 */
@ConfigMapping(prefix = "kumbuka")
public interface MemoryConfig {

    /** Public base URL of the service (used to build resource metadata URLs). */
    @WithName("public-base-url")
    String publicBaseUrl();

    /**
     * Template for the public connector endpoint URL shown to the team, and —
     * by its presence alone — the signal that this deployment is a hosted
     * multi-tenant platform rather than a self-hosted single-tenant install.
     *
     * <p>Empty (the self-hosted default) now means the console shows no endpoint: the
     * core stopped serving a connector surface when the memory engine left it,
     * so there is no address it can derive from its own base URL that would
     * answer. The hosted image sets this to the generic platform endpoint.
     */
    @WithName("mcp.public-url-template")
    Optional<String> mcpPublicUrlTemplate();

    /**
     * Public base URL of the identity provider. In the canonical deployment
     * Keycloak runs on its own subdomain (e.g. https://auth.kumbuka.ai), so
     * this is distinct from {@link #publicBaseUrl()}. Used to build the
     * OIDC issuer / account-console URLs that the UI and connector see.
     */
    @WithName("auth-base-url")
    String authBaseUrl();

    /**
     * Public base URL of the team console (e.g. https://console.kumbuka.ai/).
     * Used as the {@code redirect_uri} on the invite / password-setup email
     * action so Keycloak returns the user to the console after they set their
     * password (otherwise the flow ends on Keycloak's generic "account updated"
     * page). Empty in the self-hosted single-tenant default → the email omits the
     * redirect and Keycloak shows its own confirmation page. The value must be
     * a registered redirect URI of the {@code kumbuka-admin} client.
     */
    @WithName("console-base-url")
    Optional<String> consoleBaseUrl();

    /**
     * Singleton-tenant id of this install. Every tenant-scoped table carries a
     * {@code tenant_id} from the first migration on, so a single-tenant install
     * and a multi-tenant one share one schema.
     */
    @WithName("tenant-id")
    UUID tenantId();

    /** Keycloak realm name. A single realm serves the install. */
    @WithName("realm")
    @WithDefault("kumbuka")
    String realm();

    /**
     * OAuth client_id of the MCP connector: a confidential client that uses
     * PKCE (S256) and a client secret.
     */
    @WithName("connector-client-id")
    @WithDefault("kumbuka-connector")
    String connectorClientId();
}
