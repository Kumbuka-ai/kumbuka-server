// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.security.quarkus;

import ai.kumbuka.security.quarkus.testapp.EntryFacade;
import ai.kumbuka.security.quarkus.testapp.EntryResource;
import ai.kumbuka.security.quarkus.testapp.FixedCallFactsSource;
import ai.kumbuka.security.quarkus.testapp.PlainResource;
import ai.kumbuka.security.quarkus.testapp.ServicePrefixConfig;
import ai.kumbuka.security.quarkus.testapp.TestTokenIdentityProvider;
import ai.kumbuka.security.quarkus.testapp.TestTokenMechanism;
import ai.kumbuka.security.quarkus.testapp.TestTokenRequest;
import io.quarkus.test.QuarkusUnitTest;
import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

/**
 * A service that maps the whole {@code kumbuka} prefix itself
 * ({@link ServicePrefixConfig}) starts with a declared token-free path, and the
 * path answers without a token: the binding's key is taken by a mapping of the
 * binding's own, so SmallRye does not refuse it as unmapped.
 *
 * <p>This application does not reproduce SmallRye's refusal of an unmapped
 * key: with the binding's mapping moved to another prefix it still started
 * (observed 2026-11-30). The refusal itself, SRCFG00050 "... does not map to any
 * root", was observed in kumbuka-server's own suite, which this mapping
 * answers; this test holds only that the declared path works beside a service
 * mapping of the whole prefix.
 */
class TokenFreePathsUnderMappedPrefixModuleTest {

    @RegisterExtension
    static final QuarkusUnitTest APP = new QuarkusUnitTest()
            .withApplicationRoot(jar -> jar.addPackage(CallFactsAugmentor.class.getPackage())
                    .addClasses(EntryFacade.class, EntryResource.class, PlainResource.class,
                            FixedCallFactsSource.class, TestTokenMechanism.class, TestTokenIdentityProvider.class,
                            TestTokenRequest.class, ServicePrefixConfig.class)
                    .addAsResource(new StringAsset("kumbuka.name=a service\n"
                            + "kumbuka.security.token-free-paths=/version\n"), "application.properties"));

    @Test
    void the_declared_path_answers_without_a_token() {
        given().get("/version").then().statusCode(200).body(equalTo("version"));
        given().get("/version2").then().statusCode(401);
    }
}
