// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.tenancy;

import ai.kumbuka.config.MemoryConfig;
import io.quarkus.arc.DefaultBean;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.UUID;

/**
 * Single-tenant {@link TenantResolver}: always returns the singleton tenant
 * id configured under {@code kumbuka.tenant-id}.
 *
 * <p>Registered as Quarkus' {@code @DefaultBean} so a downstream
 * composition build can replace it by registering its own
 * {@code @ApplicationScoped TenantResolver} — the non-default bean wins
 * automatically.
 */
@ApplicationScoped
@DefaultBean
public class DefaultSingleTenantResolver implements TenantResolver {

    @Inject MemoryConfig config;

    @Override
    public UUID currentTenant() {
        return config.tenantId();
    }
}
