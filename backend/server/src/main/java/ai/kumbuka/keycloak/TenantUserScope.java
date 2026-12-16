// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.keycloak;

import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.UserRepresentation;

import java.util.List;

/**
 * Tenant-scoping seam for Keycloak user operations.
 *
 * <p>Keycloak is a single realm. In a single-tenant install every realm
 * user IS the team, so the default implementation is a pass-through. In the
 * multi-tenant deployment the realm is SHARED across tenants, so listing or
 * touching {@code realm().users()} unscoped would expose/allow management of
 * EVERY tenant's users. A multi-tenant downstream composition build supplies an implementation that scopes
 * every user operation to the caller's tenant by <strong>KC-Organization
 * membership</strong> — the same axis the {@code organization} claim
 * is sourced from — closing that cross-tenant gap.
 *
 * <p>This is the user-directory analogue of the data-layer tenant isolation
 * (Hibernate {@code @TenantId} + RLS): the directory lives in Keycloak, outside
 * the database, so it needs its own scoping seam.
 *
 * <p>Tenancy identity moved from the free {@code tenant_alias} user
 * attribute to KC-Organization membership; this seam moved with it. Membership
 * can only be bound <em>after</em> the user exists (it needs the user id), so the
 * create-time hook is {@link #enrolNewUser} (post-create), not a pre-create stamp.
 */
public interface TenantUserScope {

    /** The users visible to the caller. Single-tenant: all realm users. Multi-tenant: members of the caller's Org only. */
    List<UserRepresentation> listUsers(RealmResource realm);

    /**
     * Guard a user the caller is about to read or modify by id. Single-tenant: no-op.
     * Multi-tenant: throws {@link jakarta.ws.rs.NotFoundException} when
     * the user is not a member of the caller's Organization — so a tenant admin
     * cannot read, role-change, disable, or inspect the sessions of another
     * tenant's user.
     */
    void assertVisible(RealmResource realm, UserRepresentation user);

    /**
     * Bind tenant ownership onto a just-created user (console invite path).
     * Single-tenant: no-op. Multi-tenant: adds the user as a member of the caller's KC-Organization
     * so the user is bound to the caller's tenant (and the membership-sourced
     * {@code organization} claim resolves) — not an orphaned, tenant-less row.
     * Called <em>after</em> the Keycloak user is created (membership needs the id).
     */
    void enrolNewUser(RealmResource realm, String keycloakUserId);
}
