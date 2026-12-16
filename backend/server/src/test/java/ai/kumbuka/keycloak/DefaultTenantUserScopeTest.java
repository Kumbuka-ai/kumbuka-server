// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.keycloak;

import org.junit.jupiter.api.Test;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.admin.client.resource.UsersResource;
import org.keycloak.representations.idm.UserRepresentation;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The single-tenant {@link DefaultTenantUserScope} is a pass-through:
 * listing returns the whole realm, there is no visibility guard, and there is
 * no tenant enrolment. These pin that contract so the single-tenant default can
 * never silently turn into a partial tenant filter (a multi-tenant build
 * supplies its own membership-scoped implementation).
 */
class DefaultTenantUserScopeTest {

    private final DefaultTenantUserScope scope = new DefaultTenantUserScope();

    @Test
    void listUsers_returnsTheWholeRealmUnfiltered() {
        RealmResource realm = mock(RealmResource.class);
        UsersResource users = mock(UsersResource.class);
        UserRepresentation u = new UserRepresentation();
        when(realm.users()).thenReturn(users);
        when(users.list()).thenReturn(List.of(u));

        assertThat(scope.listUsers(realm)).containsExactly(u);
    }

    @Test
    void assertVisible_andEnrolNewUser_areNoOps() {
        RealmResource realm = mock(RealmResource.class);

        assertThatCode(() -> scope.assertVisible(realm, new UserRepresentation()))
            .doesNotThrowAnyException();
        assertThatCode(() -> scope.enrolNewUser(realm, "any-id"))
            .doesNotThrowAnyException();

        // The single-tenant default touches no Organization / user API for the guard or enrol.
        verifyNoInteractions(realm);
    }
}
