// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.security.quarkus;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * THE DECLARED LIST of paths a call may reach without a token. Every other
 * path refuses an anonymous call ({@link TokenRequiredPolicy}).
 *
 * <p>Two parts. The binding fixes {@link #ENTRIES}: the endpoints of SmallRye
 * Health and of Micrometer under the default non-application root {@code /q}.
 * A service adds its own endpoints that run without a token under
 * {@link #DECLARED_PROPERTY}, a list in its configuration, empty unless it
 * declares one; a service that declares nothing has exactly the fixed list.
 *
 * <p>A path is on the list when it equals an entry or lies below one; a path
 * that merely begins with the same letters ({@code /q/healthz} beside
 * {@code /q/health}) is not. A declared entry is a literal path and nothing
 * else: one that does not begin with {@code /}, one that carries a pattern
 * ({@code *} or {@code ?}), and the root {@code /}, below which every path
 * lies, are refused, and the service does not start. A service that moves the
 * non-application root moves its health and metrics endpoints off this list,
 * and they then require a token like every other path.
 */
public final class TokenFreePaths {

    /** The entries the binding fixes, each with everything below it. */
    public static final List<String> ENTRIES = List.of("/q/health", "/q/metrics");

    /** The configuration property under which a service declares its own token-free paths. */
    public static final String DECLARED_PROPERTY = "kumbuka.security.token-free-paths";

    private final List<String> entries;

    private TokenFreePaths(List<String> entries) {
        this.entries = List.copyOf(entries);
    }

    /**
     * The list of a service that declares {@code declared} beside the fixed
     * entries.
     *
     * @throws IllegalArgumentException naming the property, the path and the
     *         reason, for the first declared path that is not a literal path
     *         below the root
     */
    public static TokenFreePaths declaring(Collection<String> declared) {
        List<String> entries = new ArrayList<>(ENTRIES);
        for (String path : declared) {
            refuseUnlessLiteral(path);
            entries.add(path);
        }
        return new TokenFreePaths(entries);
    }

    private static void refuseUnlessLiteral(String path) {
        if (!path.startsWith("/")) {
            throw invalid(path, "does not begin with /");
        }
        if (path.contains("*") || path.contains("?")) {
            throw invalid(path, "carries a pattern; an entry admits the path itself and what lies below it, nothing else");
        }
        if (path.equals("/")) {
            throw invalid(path, "is the root, below which every path lies");
        }
    }

    private static IllegalArgumentException invalid(String path, String reason) {
        return new IllegalArgumentException(DECLARED_PROPERTY + ": the declared token-free path '" + path + "' "
                + reason + ". Declare literal paths below the root, such as /api/version");
    }

    /** The entries of the list, the fixed ones first, each with everything below it. */
    public List<String> entries() {
        return entries;
    }

    /** Whether {@code path}, already normalised, is on the list. */
    public boolean admits(String path) {
        if (path == null) {
            return false;
        }
        for (String entry : entries) {
            if (path.equals(entry) || path.startsWith(entry + "/")) {
                return true;
            }
        }
        return false;
    }
}
