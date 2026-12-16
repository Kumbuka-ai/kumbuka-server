// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.admin;
import ai.kumbuka.tenancy.TenantBound;

import ai.kumbuka.config.MemoryConfig;
import ai.kumbuka.keycloak.KeycloakAdminService;
import ai.kumbuka.security.quarkus.ScopelessPermission;
import io.quarkus.security.PermissionsAllowed;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * Connector card backend.
 *
 * <p><strong>Self-hosted</strong> (no URL template): a single confidential connector client
 * ({@code kumbuka-connector}) with a rotatable secret — the resource surfaces
 * the client_id + masked secret and lets a caller holding
 * {@code platform.tenant.configure} rotate it; reading the card needs
 * {@code platform.tenant.read}.
 *
 * <p><strong>The endpoint it names is no longer the core's.</strong> The card
 * used to fall back to {@code publicBaseUrl + /mcp} whenever no URL template
 * was configured, because the core served that path itself. It does not any
 * more: the memory engine left, and with it the only tool surface a connector
 * could reach here. The fallback is therefore {@code null} rather than an
 * address that answers 404 — see {@link #resolveMcpUrl}, which no longer even
 * receives this service's base URL, so there is nothing left to derive one
 * from. Which address a self-hosted
 * install should show instead is a composition question (which participant
 * serves the connector, and under which host), and inventing a config key for
 * it here would answer it by accident.
 *
 * <p><strong>Hosted</strong> (URL template set): the connector is the same single generic
 * {@code kumbuka-connector} client (confidential + PKCE), shared across every
 * tenant — a later revision retired the per-tenant {@code kumbuka-connector-<alias>}
 * client. Its secret is <em>provider-managed</em>: rendered into the realm
 * config by the platform and never held by a team, so the card neither exposes
 * nor rotates it. A hosted deployment is detected by the presence of the MCP URL template
 * (same signal {@link #resolveMcpUrl} uses).
 */
@TenantBound
@Transactional
@Path("/api/connector")
@Produces(MediaType.APPLICATION_JSON)
public class AdminConnectorResource {

    @Inject MemoryConfig config;
    @Inject KeycloakAdminService keycloak;
    @Inject SecurityIdentity identity;

    public record ConnectorView(
        String endpoint,
        String clientId,
        String clientSecretMasked,
        String idpName,
        String mcpUrl
    ) {}

    public record RotateResult(String clientSecretMasked) {}

    @GET
    @PermissionsAllowed(value = PlatformPermission.TENANT_READ + PlatformPermission.AT_TENANT,
        permission = ScopelessPermission.class)
    public ConnectorView get() {
        String template = config.mcpPublicUrlTemplate().orElse("");
        // Null when self-hosted: this service no longer serves a connector endpoint and
        // will not name one it cannot answer on.
        String mcpUrl = resolveMcpUrl(template);
        String clientId = resolveClientId(config.connectorClientId());
        // Hosted (template set): the connector secret is provider-managed
        // (rendered into the realm config), so it is never exposed from the
        // team console. Self-hosted keeps a rotatable masked secret on the card.
        String secretMasked = isSaas(template)
            ? null
            : keycloak.getConnectorSecretMasked(config.connectorClientId());
        return new ConnectorView(mcpUrl, clientId, secretMasked, "Keycloak", mcpUrl);
    }

    /** True when the deployment is hosted multi-tenant (the MCP URL template is set). */
    static boolean isSaas(String template) {
        return template != null && !template.isBlank();
    }

    /**
     * The connector's Keycloak client_id: always the configured base client
     * ({@code kumbuka-connector}). A later revision retired the per-tenant
     * {@code kumbuka-connector-<alias>} client, so self-hosted and hosted
     * deployments now address the one generic client. Package-private + static so it unit-tests without
     * CDI/DB.
     */
    static String resolveClientId(String baseClientId) {
        return baseClientId;
    }

    /**
     * The public connector URL the console displays. Hosted (template set): the
     * configured template verbatim — the single generic endpoint the platform
     * serves, with no per-tenant {@code <alias>} placeholder (tenant resolution
     * is token-derived). Self-hosted (empty template): {@code null}.
     *
     * <p>The self-hosted branch returned the public base URL plus the tool path while
     * the core served that path. Since it does not, the honest answer is no
     * answer: a string built from this service's own base URL would name a
     * route that 404s, and a team copying it into a client would get a failure
     * with no explanation. The base URL is not a parameter any more, so the old
     * fallback cannot return by accident. Pure — package-private + static so it
     * unit-tests without CDI/DB.
     */
    static String resolveMcpUrl(String template) {
        if (template == null || template.isBlank()) {
            return null;
        }
        return template;
    }

    // Note: an earlier draft suggested `/secret:rotate`. We use `/secret/rotate`
    // instead because RestAssured (and some HTTP libraries) interpret a
    // colon in the URI as a port separator. Behaviour is identical;
    // documentation should reflect the slash form.
    @POST
    @Path("/secret/rotate")
    @PermissionsAllowed(value = PlatformPermission.TENANT_CONFIGURE + PlatformPermission.AT_TENANT,
        permission = ScopelessPermission.class)
    public RotateResult rotate() {
        // Hosted: the connector secret is provider-managed, so there is nothing
        // for a team to rotate from the console.
        if (isSaas(config.mcpPublicUrlTemplate().orElse(""))) {
            throw new jakarta.ws.rs.WebApplicationException(
                "connector secret rotation is not available on the hosted platform — "
                + "the connector secret is provider-managed",
                jakarta.ws.rs.core.Response.Status.CONFLICT);
        }
        String actor = identity.getPrincipal().getName();
        String masked = keycloak.rotateConnectorSecret(config.connectorClientId(), actor);
        return new RotateResult(masked);
    }
}
