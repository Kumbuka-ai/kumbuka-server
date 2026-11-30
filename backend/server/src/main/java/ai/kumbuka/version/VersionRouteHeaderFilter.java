// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.version;

import io.quarkus.vertx.web.RouteFilter;
import io.vertx.ext.web.RoutingContext;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Vert.x equivalent of {@link VersionHeaderFilter}. The JAX-RS filter only
 * fires on responses that traverse the RESTEasy pipeline; a surface served
 * from raw Vert.x routes — the management endpoints under {@code /q}, and any
 * future non-JAX-RS route — never reaches a
 * {@link jakarta.ws.rs.ext.Provider}. The bearer MCP surface was the original
 * reason for this filter and is gone; the filter stays because the reason
 * generalises and the header is an ops affordance on every response.
 *
 * <p>This route-filter runs <em>before</em> downstream handlers (priority
 * higher than 0 → runs first), and before the authentication (200) and
 * authorization (100) handlers of the security layer, so that a call the
 * token policy refuses before it reaches JAX-RS carries the header as well.
 * It registers an end-handler that stamps
 * {@link VersionHeaderFilter#HEADER} just before the response is sent.
 * Late-stamping is the only way to add a header to a streaming response;
 * putting it in the early phase would race the handler's own writes.
 *
 * <p>Coexists with the JAX-RS filter: both put the same header value;
 * if a request hits both pipelines (shouldn't, but defence in depth),
 * the values agree by construction so the duplicate is harmless.
 */
@ApplicationScoped
public class VersionRouteHeaderFilter {

    @ConfigProperty(name = "quarkus.application.version", defaultValue = "unknown")
    String version;

    @RouteFilter(250)
    public void stampVersion(RoutingContext ctx) {
        ctx.addHeadersEndHandler(v -> ctx.response().putHeader(VersionHeaderFilter.HEADER, version));
        ctx.next();
    }
}
