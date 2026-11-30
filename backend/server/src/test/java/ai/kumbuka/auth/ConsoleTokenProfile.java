// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.auth;

import io.quarkus.test.junit.QuarkusTestProfile;

import java.util.Set;

/** Enables the test console sign-in ({@link ConsoleTokenMechanism}) for the class that names it. */
public class ConsoleTokenProfile implements QuarkusTestProfile {

    @Override
    public Set<Class<?>> getEnabledAlternatives() {
        return Set.of(ConsoleTokenMechanism.class, ConsoleTokenIdentityProvider.class);
    }
}
