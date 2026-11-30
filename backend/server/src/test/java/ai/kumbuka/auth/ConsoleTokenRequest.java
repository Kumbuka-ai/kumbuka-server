// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.auth;

import io.quarkus.security.identity.request.BaseAuthenticationRequest;

import java.util.Set;

/** A console call of the tests: its subject, and the realm roles its access token carries. */
public final class ConsoleTokenRequest extends BaseAuthenticationRequest {

    private final String subject;
    private final Set<String> accessTokenRoles;

    public ConsoleTokenRequest(String subject, Set<String> accessTokenRoles) {
        this.subject = subject;
        this.accessTokenRoles = Set.copyOf(accessTokenRoles);
    }

    public String subject() {
        return subject;
    }

    public Set<String> accessTokenRoles() {
        return accessTokenRoles;
    }
}
