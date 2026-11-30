// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.auth;

import static ai.kumbuka.admin.PlatformPermission.ASSIGNMENT_READ;
import static ai.kumbuka.admin.PlatformPermission.ASSIGNMENT_UPDATE;
import static ai.kumbuka.admin.PlatformPermission.DIRECTORY_SYNC;
import static ai.kumbuka.admin.PlatformPermission.GROUP_READ;
import static ai.kumbuka.admin.PlatformPermission.GROUP_UPDATE;
import static ai.kumbuka.admin.PlatformPermission.IDENTITY_READ;
import static ai.kumbuka.admin.PlatformPermission.IDENTITY_SUSPEND;
import static ai.kumbuka.admin.PlatformPermission.MEMBER_ADMIT;
import static ai.kumbuka.admin.PlatformPermission.MEMBER_END;
import static ai.kumbuka.admin.PlatformPermission.MEMBER_READ;
import static ai.kumbuka.admin.PlatformPermission.ROLE_DEFINE;
import static ai.kumbuka.admin.PlatformPermission.ROLE_READ;
import static ai.kumbuka.admin.PlatformPermission.SCOPE_CREATE;
import static ai.kumbuka.admin.PlatformPermission.SCOPE_DELETE;
import static ai.kumbuka.admin.PlatformPermission.SCOPE_UPDATE;
import static ai.kumbuka.admin.PlatformPermission.TAG_DECLARE;
import static ai.kumbuka.admin.PlatformPermission.TAG_READ;
import static ai.kumbuka.admin.PlatformPermission.TAG_WITHDRAW;
import static ai.kumbuka.admin.PlatformPermission.TENANT_CONFIGURE;
import static ai.kumbuka.admin.PlatformPermission.TENANT_READ;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * The community edition's mapping from the platform's system roles to this
 * service's permissions: code, not configuration.
 *
 * <p>The community edition knows the fixed system roles and nothing else: no
 * role of a tenant's own, no role per scope. A role it maps grants its
 * permissions tenant-wide. Every role this mapping does not name grants
 * nothing here -- among them the transitional realm roles {@code admin} and
 * {@code member}, which the administration checked before it declared
 * permissions -- so a token that carries only them reaches no method of the
 * administration.
 *
 * <p>The table is the platform's permission catalogue, and a test holds it
 * against the catalogue's own table ({@code PermissionCatalogueTest}). A
 * change here is a change of the catalogue first.
 */
public final class SystemRoles {

    private static final Set<String> TAG = Set.of(TAG_READ, TAG_DECLARE, TAG_WITHDRAW);

    /** Every permission of this service that addresses the tenant, none of the tag vocabulary. */
    private static final Set<String> ADMINISTRATION = Set.of(
        TENANT_READ, TENANT_CONFIGURE,
        SCOPE_CREATE, SCOPE_UPDATE, SCOPE_DELETE,
        MEMBER_READ, MEMBER_ADMIT, MEMBER_END,
        GROUP_READ, GROUP_UPDATE,
        ROLE_READ, ROLE_DEFINE,
        ASSIGNMENT_READ, ASSIGNMENT_UPDATE,
        IDENTITY_READ, IDENTITY_SUSPEND,
        DIRECTORY_SYNC);

    private static final Map<String, Set<String>> PERMISSIONS = mapping();

    private SystemRoles() {
        // A fixed table and its reading; nothing to instantiate.
    }

    private static Map<String, Set<String>> mapping() {
        Set<String> all = new TreeSet<>(ADMINISTRATION);
        all.addAll(TAG);
        Map<String, Set<String>> roles = new LinkedHashMap<>();
        roles.put("owner", Set.copyOf(all));
        roles.put("administration", ADMINISTRATION);
        roles.put("memory-reader", Set.of(TAG_READ));
        roles.put("worklist-reader", Set.of(TAG_READ));
        roles.put("dispatch-reader", Set.of(TAG_READ));
        roles.put("platform-tag-steward", Set.of(TAG_DECLARE, TAG_WITHDRAW));
        return Map.copyOf(roles);
    }

    /** The roles this mapping grants a permission for. */
    public static Set<String> mapped() {
        return PERMISSIONS.keySet();
    }

    /**
     * The permissions a set of roles grants: the union over the roles this
     * mapping names. A role it does not name contributes nothing.
     */
    public static Set<String> permissionsOf(Collection<String> roles) {
        Set<String> granted = new TreeSet<>();
        for (String role : roles) {
            granted.addAll(PERMISSIONS.getOrDefault(role, Set.of()));
        }
        return Set.copyOf(granted);
    }
}
