// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.admin;
import ai.kumbuka.tenancy.TenantBound;

import ai.kumbuka.admin.dto.AdminDtos.MemberSummary;
import ai.kumbuka.admin.dto.AdminDtos.OverviewView;
import ai.kumbuka.domain.ScopeKind;
import ai.kumbuka.domain.UserAccount;
import ai.kumbuka.repo.ScopeRepository;
import ai.kumbuka.security.contract.CallFacts;
import ai.kumbuka.security.quarkus.CurrentCallFacts;
import ai.kumbuka.security.quarkus.ScopelessPermission;
import io.quarkus.security.PermissionsAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.function.Supplier;

/**
 * Dashboard aggregate. Scope counts and the member summary. Needs
 * {@code platform.tenant.read}.
 *
 * <p>The entry total, the per-type distribution and the recent-activity feed
 * were built from the entry tables and left with the memory engine. They are
 * <em>absent</em> from the response rather than reported as {@code 0} or an
 * empty list: a zero would assert that the team has no entries, which this
 * service can no longer know; leaving the field out says only that it does not
 * speak for that number, which is true.
 */
@TenantBound
@Transactional
@Path("/api/overview")
@Produces(MediaType.APPLICATION_JSON)
public class AdminOverviewResource {

    @Inject ScopeRepository scopes;
    @Inject CurrentCallFacts call;

    @GET
    @PermissionsAllowed(value = PlatformPermission.TENANT_READ + PlatformPermission.AT_TENANT,
        permission = ScopelessPermission.class)
    public OverviewView get() {
        var allScopes = scopes.listAll();
        long scopesTotal = allScopes.stream()
            .filter(s -> s.kind != ScopeKind.PRIVATE)
            .count();
        long scopesArchived = scopes.find(
            "archived = true and kind != ?1", ScopeKind.PRIVATE
        ).count();

        List<MemberSummary> members = membersFor(call.facts(), () ->
            UserAccount.<UserAccount>list("order by email").stream()
                .map(u -> new MemberSummary(
                    u.id, u.subject, u.email, u.displayName,
                    u.role, u.status.dbValue(), Boolean.TRUE.equals(u.muted)))
                .toList());

        return new OverviewView(scopesTotal, scopesArchived, members);
    }

    /**
     * The member summary as the facts of the call project it. It carries
     * roster data such as email and role, so it is the roster only for a call
     * whose facts hold {@code platform.member.read}, the permission of the
     * roster itself, and empty for every other; the roster is not read then.
     * A projection of the answer from the facts the check already decided, not
     * a second check: the call is admitted either way.
     */
    static List<MemberSummary> membersFor(CallFacts facts, Supplier<List<MemberSummary>> roster) {
        return facts.permissions().contains(PlatformPermission.MEMBER_READ) ? roster.get() : List.of();
    }
}
