// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.security.quarkus.testapp;

import io.smallrye.config.ConfigMapping;

/**
 * A service's own mapping of the whole {@code kumbuka} prefix, as kumbuka-server
 * carries one: SmallRye then refuses the start for any key under that prefix
 * that no mapping takes.
 */
@ConfigMapping(prefix = "kumbuka")
public interface ServicePrefixConfig {

    /** One key of the service's own. */
    String name();
}
