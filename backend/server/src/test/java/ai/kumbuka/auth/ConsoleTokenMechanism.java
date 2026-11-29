// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.auth;

import io.quarkus.security.identity.IdentityProviderManager;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.security.identity.request.AuthenticationRequest;
import io.quarkus.vertx.http.runtime.security.ChallengeData;
import io.quarkus.vertx.http.runtime.security.HttpAuthenticationMechanism;
import io.smallrye.mutiny.Uni;
import io.vertx.ext.web.RoutingContext;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A console sign-in for the tests that goes the way of a real one: the header
 * {@code Authorization: Console <subject> <role>,<role>} is authenticated
 * through Quarkus' identity provider manager ({@link ConsoleTokenIdentityProvider}),
 * so every augmentor of the service runs on the identity, in the order Quarkus
 * gives them -- unlike a {@code @TestSecurity} identity, to which Quarkus
 * applies none. The roles stand for those of the access token; the principal
 * is an ID token without them, as the web-application tenant builds it.
 *
 * <p>An alternative, enabled only by {@link ConsoleTokenProfile}; every other
 * test runs without it. No header, no identity.
 */
@Alternative
@ApplicationScoped
public class ConsoleTokenMechanism implements HttpAuthenticationMechanism {

    static final String SCHEME = "Console ";

    @Override
    public Uni<SecurityIdentity> authenticate(RoutingContext context, IdentityProviderManager identityProviderManager) {
        String header = context.request().getHeader("Authorization");
        if (header == null || !header.startsWith(SCHEME)) {
            return Uni.createFrom().nullItem();
        }
        String[] parts = header.substring(SCHEME.length()).trim().split(" ", 2);
        Set<String> roles = parts.length < 2 ? Set.of()
            : Arrays.stream(parts[1].split(",")).map(String::trim).filter(r -> !r.isEmpty())
                .collect(Collectors.toSet());
        return identityProviderManager.authenticate(new ConsoleTokenRequest(parts[0], roles));
    }

    @Override
    public Uni<ChallengeData> getChallenge(RoutingContext context) {
        return Uni.createFrom().item(new ChallengeData(401, "WWW-Authenticate", "Console"));
    }

    @Override
    public Set<Class<? extends AuthenticationRequest>> getCredentialTypes() {
        return Set.of(ConsoleTokenRequest.class);
    }

    @Override
    public int getPriority() {
        return 2000;
    }
}
