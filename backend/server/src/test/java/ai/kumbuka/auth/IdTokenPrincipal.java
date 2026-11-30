// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.auth;

import org.eclipse.microprofile.jwt.JsonWebToken;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * The principal of a console call as the web-application tenant builds it: the
 * ID token, which names the subject and the client and carries no realm roles.
 * The realm roles of the call are the identity's, read from the access token.
 */
public final class IdTokenPrincipal implements JsonWebToken {

    /** The client the console signs in with; the ID token names it as {@code azp}. */
    public static final String CONSOLE_CLIENT = "kumbuka-admin";

    private final String subject;
    private final Map<String, Object> claims;

    public IdTokenPrincipal(String subject) {
        this.subject = subject;
        Map<String, Object> carried = new LinkedHashMap<>();
        carried.put("sub", subject);
        carried.put("azp", CONSOLE_CLIENT);
        this.claims = Map.copyOf(carried);
    }

    @Override
    public String getName() {
        return subject;
    }

    @Override
    public Set<String> getClaimNames() {
        return claims.keySet();
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getClaim(String claimName) {
        return (T) claims.get(claimName);
    }
}
