// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.architecture;

import ai.kumbuka.admin.AdminConnectorResource;
import ai.kumbuka.admin.AdminOverviewResource;
import ai.kumbuka.admin.AdminScopesResource;
import ai.kumbuka.admin.AdminSettingsResource;
import ai.kumbuka.admin.AdminUsersResource;
import ai.kumbuka.security.quarkus.ScopePermission;
import ai.kumbuka.security.quarkus.ScopelessPermission;
import ai.kumbuka.security.quarkus.conformance.CatalogueEntry;
import ai.kumbuka.security.quarkus.conformance.FacadeConformanceGuard;
import ai.kumbuka.security.quarkus.conformance.Offence;
import ai.kumbuka.security.quarkus.conformance.ScopeBinding;
import io.quarkus.security.PermissionsAllowed;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every public method of the five resources of the administration declares the
 * permission of its row and addresses the tenant, and no public method of them
 * is left undeclared: the binding's facade conformance guard, run over the five
 * classes.
 *
 * <p>The expectation is {@link #CATALOGUE}, written here method by method from
 * the order that put the administration on the check, and never read from the
 * declarations: the roster and its directory {@code platform.member.read};
 * invite, resend and cancel an invite {@code platform.member.admit}; change an
 * account {@code platform.assignment.update}; erase a member
 * {@code platform.member.end}; list scopes, read the settings, the overview and
 * the connector card {@code platform.tenant.read}; create a scope
 * {@code platform.scope.create}; rename, archive, unarchive, lock and unlock a
 * scope {@code platform.scope.update}; change the settings and rotate the
 * connector secret {@code platform.tenant.configure}. The administration
 * addresses the tenant, never a scope, so every row binds the tenant.
 *
 * <p>A public method added to one of the classes without a declaration and a
 * row is reported here, and refused at run time by the binding as well.
 */
class FacadeConformanceTest {

    private static final ScopeBinding TENANT = new ScopeBinding.Tenant();

    static final List<Class<?>> FACADES = List.of(AdminUsersResource.class, AdminScopesResource.class,
        AdminSettingsResource.class, AdminOverviewResource.class, AdminConnectorResource.class);

    static final List<CatalogueEntry> CATALOGUE = List.of(
        new CatalogueEntry(AdminUsersResource.class, "list", "platform.member.read", TENANT),
        new CatalogueEntry(AdminUsersResource.class, "directory", "platform.member.read", TENANT),
        new CatalogueEntry(AdminUsersResource.class, "invite", "platform.member.admit", TENANT),
        new CatalogueEntry(AdminUsersResource.class, "update", "platform.assignment.update", TENANT),
        new CatalogueEntry(AdminUsersResource.class, "erase", "platform.member.end", TENANT),
        new CatalogueEntry(AdminUsersResource.class, "resendInvite", "platform.member.admit", TENANT),
        new CatalogueEntry(AdminUsersResource.class, "cancelInvite", "platform.member.admit", TENANT),
        new CatalogueEntry(AdminScopesResource.class, "list", "platform.tenant.read", TENANT),
        new CatalogueEntry(AdminScopesResource.class, "create", "platform.scope.create", TENANT),
        new CatalogueEntry(AdminScopesResource.class, "rename", "platform.scope.update", TENANT),
        new CatalogueEntry(AdminScopesResource.class, "archive", "platform.scope.update", TENANT),
        new CatalogueEntry(AdminScopesResource.class, "unarchive", "platform.scope.update", TENANT),
        new CatalogueEntry(AdminScopesResource.class, "lock", "platform.scope.update", TENANT),
        new CatalogueEntry(AdminScopesResource.class, "unlock", "platform.scope.update", TENANT),
        new CatalogueEntry(AdminSettingsResource.class, "get", "platform.tenant.read", TENANT),
        new CatalogueEntry(AdminSettingsResource.class, "update", "platform.tenant.configure", TENANT),
        new CatalogueEntry(AdminOverviewResource.class, "get", "platform.tenant.read", TENANT),
        new CatalogueEntry(AdminConnectorResource.class, "get", "platform.tenant.read", TENANT),
        new CatalogueEntry(AdminConnectorResource.class, "rotate", "platform.tenant.configure", TENANT));

    @Test
    void every_method_of_the_administration_declares_the_permission_of_its_row() {
        assertThat(FacadeConformanceGuard.offences(FACADES, CATALOGUE))
            .as("each method of the administration declares the permission of its row and "
                + "addresses the tenant, and the binding decides it before the method runs. "
                + "Declare the method, or give it a row through the order that changes it")
            .isEmpty();
    }

    /**
     * The red state, observed on every build: a planted resource wrong in every
     * way the guard exists for, held against rows of its own.
     */
    @Test
    void the_checks_report_each_offence_they_exist_for() {
        List<CatalogueEntry> rows = List.of(
            new CatalogueEntry(PlantedResource.class, "get", "platform.tenant.read", TENANT),
            new CatalogueEntry(PlantedResource.class, "update", "platform.tenant.configure", TENANT),
            new CatalogueEntry(PlantedResource.class, "rename", "platform.scope.update", TENANT),
            new CatalogueEntry(PlantedResource.class, "erase", "platform.member.end", TENANT),
            new CatalogueEntry(PlantedResource.class, "rotate", "platform.tenant.configure", TENANT));

        assertThat(FacadeConformanceGuard.offences(List.of(PlantedResource.class), rows).stream()
                .map(offence -> offence.method() + " " + offence.kind()).toList())
            .as("RED STATE, observed: a new method without a declaration and a row, a method "
                + "declaring another permission, one addressing nothing instead of the tenant, "
                + "one declaring through a scope, and a row no method answers to are each "
                + "reported")
            .containsExactlyInAnyOrder(
                "freshMethod " + Offence.Kind.UNDECLARED,
                "freshMethod " + Offence.Kind.NOT_IN_CATALOGUE,
                "update " + Offence.Kind.WRONG_PERMISSION,
                "rename " + Offence.Kind.WRONG_SCOPE_BINDING,
                "erase " + Offence.Kind.WRONG_SCOPE_BINDING,
                "rotate " + Offence.Kind.ROW_WITHOUT_METHOD);
    }

    /** A resource wrong in every way the guard exists for, and right in one. */
    static final class PlantedResource {

        @PermissionsAllowed(value = "platform.tenant.read:tenant", permission = ScopelessPermission.class)
        public String get() {
            return "get";
        }

        @PermissionsAllowed(value = "platform.tenant.read:tenant", permission = ScopelessPermission.class)
        public String update() {
            return "update";
        }

        @PermissionsAllowed(value = "platform.scope.update:none", permission = ScopelessPermission.class)
        public String rename() {
            return "rename";
        }

        @PermissionsAllowed(value = "platform.member.end", permission = ScopePermission.class,
            params = "slug")
        public String erase(String slug) {
            return slug;
        }

        public String freshMethod() {
            return "fresh";
        }
    }
}
