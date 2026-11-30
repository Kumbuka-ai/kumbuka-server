// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.security.quarkus;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithName;

import java.util.List;
import java.util.Optional;

/**
 * The configuration a service gives the binding, under {@code kumbuka.security}.
 * A mapping of its own, so that a service which maps {@code kumbuka.*} itself
 * and refuses unmapped keys under that prefix accepts these.
 */
@ConfigMapping(prefix = "kumbuka.security")
public interface SecurityBindingConfig {

    /** The service's own token-free paths ({@link TokenFreePaths#DECLARED_PROPERTY}); none unless it declares some. */
    @WithName("token-free-paths")
    Optional<List<String>> tokenFreePaths();
}
