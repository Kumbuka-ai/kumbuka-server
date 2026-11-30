// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.security.quarkus;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.StringJoiner;

/** Reads the reason a test service refused to start, across the wrappers the framework puts around it. */
final class StartFailure {

    private StartFailure() {
    }

    /** The messages of the failure and all its causes, one per line. */
    static String messages(Throwable failure) {
        StringJoiner messages = new StringJoiner("\n");
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Throwable t = failure; t != null && seen.add(t); t = t.getCause()) {
            messages.add(t.getClass().getName() + ": " + t.getMessage());
        }
        return messages.toString();
    }
}
