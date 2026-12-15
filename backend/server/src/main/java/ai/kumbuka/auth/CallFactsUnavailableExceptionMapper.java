// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.auth;

import ai.kumbuka.security.quarkus.CallFactsUnavailableException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import org.jboss.logging.Logger;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Answers a call whose facts could not be established, because the facts
 * source failed, as an unexpected failure: 500 with the code
 * {@code UNEXPECTED_FAILURE} and a fresh reference, and nothing of the failure.
 * One line is logged at ERROR with the reference and the exception's class
 * name, never its message or the exception object.
 *
 * <p>Narrow on purpose: it maps this one type of the security binding, so the
 * framework's own answer, which carries class, message and stack, is never
 * returned for it. It is not a catch-all of the server.
 */
@Provider
public class CallFactsUnavailableExceptionMapper implements ExceptionMapper<CallFactsUnavailableException> {

    private static final Logger LOG = Logger.getLogger(CallFactsUnavailableExceptionMapper.class);

    static final String CODE = "UNEXPECTED_FAILURE";

    @Override
    public Response toResponse(CallFactsUnavailableException failure) {
        String reference = UUID.randomUUID().toString();
        LOG.errorf("unexpected failure %s: %s", reference, failure.getClass().getName());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", CODE);
        body.put("reference", reference);
        return Response.serverError().type(MediaType.APPLICATION_JSON).entity(body).build();
    }
}
