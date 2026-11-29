// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.security.quarkus;

import io.quarkus.runtime.Startup;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.vertx.http.runtime.security.HttpSecurityPolicy;
import io.smallrye.mutiny.Uni;
import io.vertx.ext.web.RoutingContext;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.List;
import java.util.Optional;

/**
 * Refuses every anonymous call to a path that is not on the service's
 * {@link TokenFreePaths}; the framework answers the refusal with the challenge
 * of the service's authentication mechanism (401 for a bearer token, the
 * redirect to the sign-in for a web application). An authenticated call passes
 * this policy and meets the declared permission of the method it reaches.
 *
 * <p>The list is read once, when the service starts, from the fixed entries and
 * the paths the service declares under {@link TokenFreePaths#DECLARED_PROPERTY};
 * a declared path that is not a literal path below the root refuses the start.
 *
 * <p>The policy carries no name, so Quarkus applies it to every request.
 */
@Startup
@ApplicationScoped
public class TokenRequiredPolicy implements HttpSecurityPolicy {

    @ConfigProperty(name = TokenFreePaths.DECLARED_PROPERTY)
    Optional<List<String>> declared;

    private TokenFreePaths paths;

    @PostConstruct
    void readTheList() {
        paths = TokenFreePaths.declaring(declared.orElse(List.of()));
    }

    @Override
    public Uni<CheckResult> checkPermission(RoutingContext request, Uni<SecurityIdentity> identity,
            AuthorizationRequestContext requestContext) {
        if (paths.admits(request.normalizedPath())) {
            return Uni.createFrom().item(CheckResult.PERMIT);
        }
        return identity.map(id -> id == null || id.isAnonymous() ? CheckResult.DENY : CheckResult.PERMIT);
    }
}
