// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.architecture;

import ai.kumbuka.auth.SystemRoles;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The community edition's role mapping is the permission catalogue's table,
 * and nothing beside it.
 *
 * <p>The expectation is {@link #CATALOGUE}, the rows of the platform's
 * permission catalogue that carry a permission of this service, written here
 * role by role from the catalogue and never read from the mapping: permission
 * catalogue, platform-specs commit {@value #CATALOGUE_COMMIT}, sections A.3.4
 * (the permissions of this service), A.4.2 and A.4.3 (the roles). Three
 * statements are held against it:
 *
 * <ol>
 *   <li>every role of the table grants exactly the permissions of its row;</li>
 *   <li>the roles the catalogue gives no permission of this service grant none,
 *       the transitional realm roles {@code admin} and {@code member}
 *       expressly among them;</li>
 *   <li>the mapping names no role beyond the table, so every other role a
 *       token carries grants nothing here.</li>
 * </ol>
 *
 * <p>Which method declares which permission is held by
 * {@code FacadeConformanceTest}.
 */
public class PermissionCatalogueTest {

    /** The commit of platform-specs whose catalogue this table is taken from. */
    static final String CATALOGUE_COMMIT = "f73b33e9f462b9839517be030d4b3cddb57746e9";

    /** The permissions of this service that address the tag vocabulary (A.3.4). */
    public static final Set<String> TAG = Set.of(
        "platform.tag.read", "platform.tag.declare", "platform.tag.withdraw");

    /** The permissions of this service that address the tenant (A.3.4). */
    public static final Set<String> ADMINISTRATION = Set.of(
        "platform.tenant.read", "platform.tenant.configure",
        "platform.scope.create", "platform.scope.update", "platform.scope.delete",
        "platform.member.read", "platform.member.admit", "platform.member.end",
        "platform.group.read", "platform.group.update",
        "platform.role.read", "platform.role.define",
        "platform.assignment.read", "platform.assignment.update",
        "platform.identity.read", "platform.identity.suspend",
        "platform.directory.sync");

    /** Every permission of this service (A.3.4). */
    public static final Set<String> ALL = union(TAG, ADMINISTRATION);

    /** The roles that carry a permission of this service, and those permissions (A.4.2, A.4.3). */
    public static final Map<String, Set<String>> CATALOGUE = Map.of(
        "owner", ALL,
        "administration", ADMINISTRATION,
        "memory-reader", Set.of("platform.tag.read"),
        "worklist-reader", Set.of("platform.tag.read"),
        "dispatch-reader", Set.of("platform.tag.read"),
        "platform-tag-steward", Set.of("platform.tag.declare", "platform.tag.withdraw"));

    /**
     * Roles the catalogue gives no permission of this service: the
     * transitional realm roles the administration checked before, and roles of
     * other services.
     */
    static final List<String> WITHOUT_A_PERMISSION_HERE = List.of("admin", "member",
        "memory-author", "memory-curator", "offline_access", "uma_authorization");

    @Test
    void the_role_mapping_is_the_catalogue_s_table() {
        assertThat(offences(SystemRoles.mapped(), SystemRoles::permissionsOf))
            .as("the community edition maps the system roles to the permissions of the "
                + "catalogue at %s and to nothing else. Change the catalogue first, then this "
                + "table and the mapping together", CATALOGUE_COMMIT)
            .isEmpty();
    }

    @Test
    void the_service_knows_twenty_permissions() {
        assertThat(ALL).as("A.3.4 lists twenty permissions of this service").hasSize(20);
    }

    /**
     * The red state, observed on every build: a planted mapping wrong in every
     * way the three statements exist for.
     */
    @Test
    void the_checks_report_each_offence_they_exist_for() {
        Map<String, Set<String>> planted = new LinkedHashMap<>();
        planted.put("owner", ADMINISTRATION);
        planted.put("administration", union(ADMINISTRATION, Set.of("platform.tag.read")));
        planted.put("memory-reader", Set.of("platform.tag.read"));
        planted.put("worklist-reader", Set.of("platform.tag.read"));
        planted.put("dispatch-reader", Set.of("platform.tag.read"));
        planted.put("platform-tag-steward", Set.of("platform.tag.declare", "platform.tag.withdraw"));
        planted.put("admin", Set.of("platform.member.read"));
        planted.put("team-lead", Set.of("platform.tenant.read"));

        assertThat(offences(planted.keySet(), roles -> grants(planted, roles)))
            .as("RED STATE, observed: a role short of permissions of its row, a role with one "
                + "beyond it, a transitional role that grants one here, and a role the "
                + "catalogue does not have are each reported")
            .containsExactlyInAnyOrder(
                "administration grants " + sorted(union(ADMINISTRATION, Set.of("platform.tag.read")))
                    + "; the catalogue's row is " + sorted(ADMINISTRATION),
                "owner grants " + sorted(ADMINISTRATION) + "; the catalogue's row is " + sorted(ALL),
                "admin grants [platform.member.read]; the catalogue grants it no permission of "
                    + "this service",
                "admin is mapped and is no row of the catalogue",
                "team-lead is mapped and is no row of the catalogue");
    }

    // -----------------------------------------------------------------------

    static List<String> offences(Set<String> mapped,
                                 Function<Collection<String>, Set<String>> grants) {
        List<String> offences = new ArrayList<>();
        CATALOGUE.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(row -> {
            Set<String> granted = grants.apply(List.of(row.getKey()));
            if (!granted.equals(row.getValue())) {
                offences.add(row.getKey() + " grants " + sorted(granted) + "; the catalogue's "
                    + "row is " + sorted(row.getValue()));
            }
        });
        for (String role : WITHOUT_A_PERMISSION_HERE) {
            Set<String> granted = grants.apply(List.of(role));
            if (!granted.isEmpty()) {
                offences.add(role + " grants " + sorted(granted) + "; the catalogue grants it "
                    + "no permission of this service");
            }
        }
        mapped.stream().filter(role -> !CATALOGUE.containsKey(role)).sorted()
            .forEach(role -> offences.add(role + " is mapped and is no row of the catalogue"));
        return offences;
    }

    private static Set<String> grants(Map<String, Set<String>> mapping, Collection<String> roles) {
        Set<String> granted = new TreeSet<>();
        roles.forEach(role -> granted.addAll(mapping.getOrDefault(role, Set.of())));
        return granted;
    }

    private static Set<String> union(Set<String> one, Set<String> other) {
        Set<String> all = new TreeSet<>(one);
        all.addAll(other);
        return Set.copyOf(all);
    }

    private static List<String> sorted(Set<String> permissions) {
        return List.copyOf(new TreeSet<>(permissions));
    }
}
