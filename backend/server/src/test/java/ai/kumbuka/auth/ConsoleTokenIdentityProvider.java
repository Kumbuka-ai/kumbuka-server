// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.auth;

import io.quarkus.security.identity.AuthenticationRequestContext;
import io.quarkus.security.identity.IdentityProvider;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.security.runtime.QuarkusSecurityIdentity;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;

/**
 * Builds the identity of a test console call as the web-application tenant
 * builds one: the principal is the ID token ({@link IdTokenPrincipal}, no realm
 * roles), the roles are those of the access token. An alternative, enabled
 * only by {@link ConsoleTokenProfile}.
 */
@Alternative
@ApplicationScoped
public class ConsoleTokenIdentityProvider implements IdentityProvider<ConsoleTokenRequest> {

    @Override
    public Class<ConsoleTokenRequest> getRequestType() {
        return ConsoleTokenRequest.class;
    }

    @Override
    public Uni<SecurityIdentity> authenticate(ConsoleTokenRequest request, AuthenticationRequestContext context) {
        return Uni.createFrom().item(QuarkusSecurityIdentity.builder()
            .setPrincipal(new IdTokenPrincipal(request.subject()))
            .addRoles(request.accessTokenRoles())
            .build());
    }
}
