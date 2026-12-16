// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.admin;
import ai.kumbuka.tenancy.TenantBound;

import ai.kumbuka.admin.dto.AdminDtos.CreateScopeRequest;
import ai.kumbuka.admin.dto.AdminDtos.ScopeView;
import ai.kumbuka.admin.dto.AdminDtos.UpdateScopeRequest;
import ai.kumbuka.domain.Scope;
import ai.kumbuka.domain.ScopeKind;
import ai.kumbuka.repo.ScopeRepository;
import ai.kumbuka.util.ScopeSlugValidator;
import ai.kumbuka.security.quarkus.ScopelessPermission;
import io.quarkus.security.PermissionsAllowed;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.List;

/**
 * Scope CRUD over the admin REST API. Every method declares the one
 * permission it needs, and the binding's check decides it before the method
 * runs: listing needs {@code platform.tenant.read}, creating
 * {@code platform.scope.create}, every change of a scope
 * {@code platform.scope.update}. No method looks at a role. Private rows are
 * never exposed — listing filters them out, addressing the private slug 404s.
 *
 * <p>The team setting {@code createScopes} is kept as a field of the settings
 * and decides nothing here: whoever holds {@code platform.scope.create} creates
 * a scope, and nobody without it does.
 */
@TenantBound
@Transactional
@Path("/api/scopes")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class AdminScopesResource {

    @Inject ScopeRepository scopes;
    @Inject SecurityIdentity identity;
    @Inject ai.kumbuka.audit.TeamAuditService audit;   // lock/unlock governance event

    @GET
    @PermissionsAllowed(value = PlatformPermission.TENANT_READ + PlatformPermission.AT_TENANT,
        permission = ScopelessPermission.class)
    public List<ScopeView> list() {
        return scopes.listShared().stream()
            .map(ScopeView::from)
            .toList();
    }

    @POST
    @PermissionsAllowed(value = PlatformPermission.SCOPE_CREATE + PlatformPermission.AT_TENANT,
        permission = ScopelessPermission.class)
    @Transactional
    public Response create(CreateScopeRequest req) {
        if (req.slug() == null || req.slug().isBlank() || req.name() == null || req.name().isBlank()) {
            throw new BadRequestException("slug and name are required");
        }
        final String slug = req.slug().trim();
        // Off-shape slugs get a clean 400 here instead of falling through
        // to the DB CHECK constraint as an unmapped 500.
        ScopeSlugValidator.validate(slug);
        Scope s = scopes.createProject(
            slug,
            req.name().trim(),
            req.description() == null ? null : req.description().trim(),
            identity.getPrincipal().getName()
        );
        return Response.status(Response.Status.CREATED)
            .entity(ScopeView.from(s))
            .build();
    }

    @PATCH
    @Path("/{slug}")
    @PermissionsAllowed(value = PlatformPermission.SCOPE_UPDATE + PlatformPermission.AT_TENANT,
        permission = ScopelessPermission.class)
    @Transactional
    public ScopeView rename(@PathParam("slug") String slug, UpdateScopeRequest req) {
        requireSharedSlug(slug);
        scopes.rename(slug, req.name(), req.description());
        Scope s = scopes.requireBySlug(slug);
        return ScopeView.from(s);
    }

    @POST
    @Path("/{slug}:archive")
    @PermissionsAllowed(value = PlatformPermission.SCOPE_UPDATE + PlatformPermission.AT_TENANT,
        permission = ScopelessPermission.class)
    @Transactional
    public Response archive(@PathParam("slug") String slug) {
        requireSharedSlug(slug);
        scopes.archive(slug);
        return Response.noContent().build();
    }

    // reverse of:archive (reversible soft-hide, no delete). platform.scope.update,
    // same guards (requireSharedSlug + the repo's fixed/non-project checks → 409
    // SCOPE_FIXED). 204 on success — mirrors :archive and the console's void call.
    @POST
    @Path("/{slug}:unarchive")
    @PermissionsAllowed(value = PlatformPermission.SCOPE_UPDATE + PlatformPermission.AT_TENANT,
        permission = ScopelessPermission.class)
    @Transactional
    public Response unarchive(@PathParam("slug") String slug) {
        requireSharedSlug(slug);
        scopes.unarchive(slug);
        return Response.noContent().build();
    }

    // content-lock toggle. platform.scope.update, mirrors:archive
    // (requireSharedSlug → private 404; 204 on success). NO fixed/project
    // restriction — the lock axis is orthogonal, so a fixed scope (global) is
    // lockable (setLocked enforces nothing extra). Each toggle emits a
    // content-free governance-audit row (actor, scope). Idempotent.
    @POST
    @Path("/{slug}:lock")
    @PermissionsAllowed(value = PlatformPermission.SCOPE_UPDATE + PlatformPermission.AT_TENANT,
        permission = ScopelessPermission.class)
    @Transactional
    public Response lock(@PathParam("slug") String slug) {
        requireSharedSlug(slug);
        scopes.setLocked(slug, true);
        audit.append(identity.getPrincipal().getName(), "scope.lock", null,
            java.util.Map.of("scope", slug));
        return Response.noContent().build();
    }

    @POST
    @Path("/{slug}:unlock")
    @PermissionsAllowed(value = PlatformPermission.SCOPE_UPDATE + PlatformPermission.AT_TENANT,
        permission = ScopelessPermission.class)
    @Transactional
    public Response unlock(@PathParam("slug") String slug) {
        requireSharedSlug(slug);
        scopes.setLocked(slug, false);
        audit.append(identity.getPrincipal().getName(), "scope.unlock", null,
            java.util.Map.of("scope", slug));
        return Response.noContent().build();
    }

    /** Reject /api/scopes/private addressing up-front — admin code paths
     *  have no business reaching the private scope: private content is
     *  reachable only by its owner, never through an admin path. */
    private void requireSharedSlug(String slug) {
        Scope s = scopes.requireBySlug(slug);
        if (s.kind == ScopeKind.PRIVATE) {
            throw new jakarta.ws.rs.NotFoundException("scope not found: " + slug);
        }
    }
}
