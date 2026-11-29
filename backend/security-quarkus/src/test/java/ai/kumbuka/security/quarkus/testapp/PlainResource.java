// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.security.quarkus.testapp;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;

/**
 * Two routes of the test service outside {@code /api} that reach no facade
 * method, so that only the token and the declared token-free paths decide:
 * {@code /version}, and its neighbour {@code /version2}, which begins with the
 * same letters.
 */
@Path("/")
public class PlainResource {

    @GET
    @Path("version")
    public String version() {
        return "version";
    }

    @GET
    @Path("version2")
    public String version2() {
        return "version2";
    }
}
