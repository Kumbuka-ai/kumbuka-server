// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.repo;

import ai.kumbuka.tenancy.TenantBound;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * The scopes a subject may address, as the platform's scope view
 * {@code platform.scope_access} answers them, and from nowhere else -- the
 * same view the services and {@link TagRepository} read.
 *
 * <p>The read binds {@code app.subject} transaction-locally; {@code
 * app.tenant_id} is bound by {@link TenantBound} as for every other
 * repository, so the view answers for the tenant of the installation and the
 * subject of the call, and for nobody else.
 */
@Transactional
@TenantBound
@ApplicationScoped
public class ScopeAccessRepository {

    @Inject EntityManager em;

    /** One scope as the view answers it: its technical identity and its slug. */
    public record ScopeAccess(UUID scopeId, String slug) {}

    /**
     * The shared scopes of the view for {@code subject}: every scope it
     * answers except the private one, sorted by slug. Empty for a subject the
     * view does not know as an active member of the tenant.
     */
    @Transactional
    public List<ScopeAccess> sharedScopes(String subject) {
        em.createNativeQuery("SELECT set_config('app.subject', ?1, true)")
            .setParameter(1, subject)
            .getSingleResult();
        @SuppressWarnings("unchecked")
        List<Object[]> rows = em.createNativeQuery(
                "SELECT scope_id, slug FROM platform.scope_access WHERE kind <> 'private' ORDER BY slug")
            .getResultList();
        return rows.stream()
            .map(row -> new ScopeAccess((UUID) row[0], (String) row[1]))
            .toList();
    }
}
