// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.security.quarkus.testapp;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

/**
 * The catch-all of the test service, as a service maps an unexpected failure:
 * 500 with its own code, {@link #CODE}, and nothing of the failure.
 */
@Provider
public class UnexpectedFailureMapper implements ExceptionMapper<Throwable> {

    /** The code the body carries, so a test can tell this mapper's answer from the framework's. */
    public static final String CODE = "TEST_UNEXPECTED_FAILURE";

    @Override
    public Response toResponse(Throwable failure) {
        return Response.serverError().type(MediaType.TEXT_PLAIN).entity(CODE).build();
    }
}
