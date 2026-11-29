// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.auth;

import io.quarkus.security.identity.AuthenticationRequestContext;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.security.identity.SecurityIdentityAugmentor;
import io.quarkus.security.runtime.QuarkusSecurityIdentity;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.jwt.JsonWebToken;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Puts the realm roles of a console call where the permission check reads
 * them, before it reads them.
 *
 * <p>The console signs in through the web-application tenant {@code admin}.
 * Its principal is the ID token, while its realm roles come from the access
 * token ({@code quarkus.oidc.admin.roles.source=accesstoken}, claim path
 * {@code realm_access/roles}): Quarkus reads them there when it builds the
 * identity, and they are the identity's roles. The binding, however, hands the
 * facts source the claims of the principal only, and an ID token carries no
 * realm roles. So this augmentor replaces the principal by the same token with
 * one claim set from the identity: {@code realm_access.roles} is the identity's
 * roles, exactly the roles the administration's role checks read before it
 * declared permissions. Every other claim is the token's own, and the
 * identity's roles, attributes and credentials are untouched.
 *
 * <p>It decides nothing. It runs before the binding's augmentor, which asks
 * the facts source ({@link CommunityCallFacts}): an augmentor of higher
 * priority runs first, and the binding's has the default priority.
 */
@ApplicationScoped
public class ConsoleRoleClaims implements SecurityIdentityAugmentor {

    /** Above the default priority of the binding's augmentor, so this one runs first. */
    static final int PRIORITY = 100;

    private static final String REALM_ACCESS = "realm_access";

    @Override
    public int priority() {
        return PRIORITY;
    }

    @Override
    public Uni<SecurityIdentity> augment(SecurityIdentity identity, AuthenticationRequestContext context) {
        return Uni.createFrom().item(withRealmRoles(identity));
    }

    /** The identity with its roles as the realm roles of its principal; unchanged where it has no token. */
    static SecurityIdentity withRealmRoles(SecurityIdentity identity) {
        if (identity.isAnonymous() || !(identity.getPrincipal() instanceof JsonWebToken token)) {
            return identity;
        }
        return QuarkusSecurityIdentity.builder(identity)
            .setPrincipal(new RoleCarryingToken(token, identity.getRoles()))
            .build();
    }

    /** The token of the call, with the identity's roles as its realm roles. */
    static final class RoleCarryingToken implements JsonWebToken {

        private final JsonWebToken token;
        private final Map<String, Object> realmAccess;

        RoleCarryingToken(JsonWebToken token, Set<String> roles) {
            this.token = token;
            this.realmAccess = Map.of("roles", List.copyOf(roles));
        }

        @Override
        public String getName() {
            return token.getName();
        }

        @Override
        public Set<String> getClaimNames() {
            Set<String> names = new LinkedHashSet<>();
            if (token.getClaimNames() != null) {
                names.addAll(token.getClaimNames());
            }
            names.add(REALM_ACCESS);
            return names;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T getClaim(String claimName) {
            return REALM_ACCESS.equals(claimName) ? (T) realmAccess : token.getClaim(claimName);
        }
    }
}
