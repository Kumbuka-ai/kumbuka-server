// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.security.quarkus;

import ai.kumbuka.security.contract.CallFactsSource;

/**
 * The facts of the call could not be established, because the service's
 * {@link CallFactsSource} failed. Thrown inside the call, wherever its facts
 * are read: by the check of a declared permission, before the method body, and
 * by {@link CurrentCallFacts}. It is an unexpected failure of the service, not
 * a refusal, so it reaches the service's catch-all, or the catch block of an
 * adapter that makes the call itself.
 *
 * <p>It carries nothing of the source's failure: no cause, and a fixed message.
 * The source's failure is written once, by {@link CallFactsAugmentor}, by its
 * class names only.
 */
public final class CallFactsUnavailableException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    CallFactsUnavailableException() {
        super("the facts of this call could not be established");
    }
}
