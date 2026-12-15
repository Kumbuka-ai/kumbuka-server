// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.security.quarkus;

import ai.kumbuka.security.contract.Refusal;
import org.jboss.logging.Logger;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.StringJoiner;

/**
 * The binding's only logger. A line names the declared permission, the reason
 * and, for a scope outside the set, the slug the call addressed, or, for a
 * failing facts source, the classes of the failure; it never
 * names the subject, the actor or anything else that identifies the caller,
 * and nothing here counts per identity.
 */
final class SecurityLog {

    private static final Logger LOG = Logger.getLogger("ai.kumbuka.security");

    private static final String SCOPE_OUTSIDE_SET =
            "refused: permission %s, scope slug %s, reason %s; answered as a scope that does not exist";
    private static final String REFUSED = "refused: permission %s, reason %s";
    private static final String FACTS_SOURCE_FAILED =
            "the facts source failed (%s); the call fails as an unexpected failure";

    private SecurityLog() {
    }

    /**
     * The one place a failing facts source is written: one line per failed
     * call, naming the classes of the exception and of its causes, never their
     * messages, which may carry what the source read. WARN, because the caller
     * sees the service's answer to an unexpected failure and nothing of the
     * reason.
     */
    static void factsSourceFailed(RuntimeException failure) {
        LOG.warnf(FACTS_SOURCE_FAILED, classNames(failure));
    }

    private static String classNames(Throwable failure) {
        StringJoiner names = new StringJoiner(" <- ");
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Throwable t = failure; t != null && seen.add(t); t = t.getCause()) {
            names.add(t.getClass().getName());
        }
        return names.toString();
    }

    /**
     * The one place the reason of a scope outside the set is written: the
     * caller is answered as for a scope that does not exist. WARN, because the
     * answer hides the reason from everybody but the operator.
     */
    static void scopeOutsideSet(Refusal.ScopeOutsideSet refusal) {
        LOG.warnf(SCOPE_OUTSIDE_SET, refusal.permission(), refusal.scopeSlug(), refusal.reason());
    }

    /** Every other refusal, which the caller is answered as a refused permission. Always {@code false}. */
    static boolean refused(Refusal refusal) {
        LOG.debugf(REFUSED, refusal.permission(), refusal.reason());
        return false;
    }
}
