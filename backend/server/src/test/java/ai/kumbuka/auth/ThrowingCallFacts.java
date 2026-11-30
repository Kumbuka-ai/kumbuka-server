// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.auth;

import ai.kumbuka.security.contract.CallFacts;
import ai.kumbuka.security.contract.CallFactsSource;
import ai.kumbuka.security.contract.PresentedCredential;
import io.quarkus.test.junit.QuarkusTestProfile;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;

import java.util.Optional;
import java.util.Set;

/**
 * A facts source that fails on every call, as one whose database is down
 * would; it replaces {@link CommunityCallFacts} only where {@link Profile}
 * enables it, together with the test console sign-in.
 */
@Alternative
@ApplicationScoped
public class ThrowingCallFacts implements CallFactsSource {

    /** The message of the failure, which must never reach the caller. */
    static final String MESSAGE = "the scope view is unavailable for console-throwing";

    @Override
    public Optional<CallFacts> factsOf(PresentedCredential credential) {
        throw new IllegalStateException(MESSAGE);
    }

    /** The test console sign-in with this source in place of the community one. */
    public static class Profile implements QuarkusTestProfile {

        @Override
        public Set<Class<?>> getEnabledAlternatives() {
            return Set.of(ConsoleTokenMechanism.class, ConsoleTokenIdentityProvider.class,
                ThrowingCallFacts.class);
        }
    }
}
