// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.auth;

import ai.kumbuka.security.quarkus.CallFactsAugmentor;
import io.quarkus.security.identity.AuthenticationRequestContext;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.security.runtime.QuarkusSecurityIdentity;
import io.quarkus.test.security.TestSecurityIdentityAugmentor;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.lang.annotation.Annotation;

/**
 * The console token a {@code @TestSecurity} identity stands for, and the facts
 * of its calls, established as a deployment establishes them.
 *
 * <p>The suite supplies its identities with {@code @TestSecurity} and no realm
 * (the admin tenant is switched off in the tests). Such an identity carries the
 * subject and the roles the annotation names, but no token, and Quarkus applies
 * no augmentor to it. This bean gives it what the web-application tenant gives
 * a console call: a principal that is the ID token -- the subject as
 * {@code sub} and no realm roles, as Keycloak issues an ID token -- while the
 * annotation's roles stay the identity's roles, as Quarkus reads them from the
 * access token. Then it runs the two augmentors of a deployment in their order:
 * {@link ConsoleRoleClaims}, then the binding's {@link CallFactsAugmentor},
 * which asks the service's own facts source ({@link CommunityCallFacts}). So
 * every test call is decided by the real check on the real facts; nothing here
 * grants or refuses anything.
 *
 * <p>Where the facts cannot be established, the identity keeps its token and
 * carries no facts, and every declared method refuses it.
 */
@ApplicationScoped
public class TestConsoleToken implements TestSecurityIdentityAugmentor {

    @Inject ConsoleRoleClaims consoleRoles;
    @Inject CallFactsAugmentor facts;

    @Override
    public SecurityIdentity augment(SecurityIdentity identity, Annotation[] annotations) {
        if (identity.isAnonymous()) {
            return identity;
        }
        SecurityIdentity signedIn = QuarkusSecurityIdentity.builder(identity)
            .setPrincipal(new IdTokenPrincipal(identity.getPrincipal().getName()))
            .build();
        AuthenticationRequestContext here = supplier -> Uni.createFrom().item(supplier);
        SecurityIdentity withRoles = consoleRoles.augment(signedIn, here).await().indefinitely();
        try {
            return facts.augment(withRoles, here).await().indefinitely();
        } catch (RuntimeException noFacts) {
            return withRoles;
        }
    }
}
