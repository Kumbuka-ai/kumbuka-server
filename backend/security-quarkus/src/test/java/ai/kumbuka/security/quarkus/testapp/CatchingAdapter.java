// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.security.quarkus.testapp;

import ai.kumbuka.security.quarkus.CurrentCallFacts;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;

import java.util.concurrent.atomic.AtomicReference;

/**
 * An adapter of the test service that makes its calls itself inside
 * {@code try ... catch (RuntimeException ...)}, as the MCP adapter of a
 * service does, and answers a failure with its own answer, {@link #CAUGHT}.
 * {@link #LAST_CAUGHT} keeps the failure its catch block received.
 */
@Path("/adapter")
public class CatchingAdapter {

    /** The answer of the catch block. */
    public static final String CAUGHT = "TEST_CAUGHT_BY_ADAPTER";

    /** The failure the catch block received last. */
    public static final AtomicReference<RuntimeException> LAST_CAUGHT = new AtomicReference<>();

    @Inject
    EntryFacade facade;

    @Inject
    CurrentCallFacts call;

    /** Calls the facade's scopeless method. */
    @GET
    @Path("list")
    public String list() {
        try {
            return facade.list();
        } catch (RuntimeException failure) {
            LAST_CAUGHT.set(failure);
            return CAUGHT;
        }
    }

    /** Reads the facts of the call directly, behind no declared permission. */
    @GET
    @Path("facts")
    public String facts() {
        try {
            return call.find().map(f -> f.tenant().toString()).orElse("no facts");
        } catch (RuntimeException failure) {
            LAST_CAUGHT.set(failure);
            return CAUGHT;
        }
    }
}
