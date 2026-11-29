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
import ai.kumbuka.security.quarkus.testapp.TestTokenIdentityProvider;
import ai.kumbuka.security.quarkus.testapp.TestTokenMechanism;
import ai.kumbuka.security.quarkus.testapp.TestTokenRequest;
import io.quarkus.test.QuarkusUnitTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

/**
 * A service that declares a token-free path of its own: the declared path
 * answers without a token, its neighbour with the same first letters does not,
 * and everything the binding fixes stays as it is. The service declares
 * {@code /version} under {@code kumbuka.security.token-free-paths}.
 *
 * <p>RED STATE, observed 2026-11-29 before the declaration was read: the first
 * test failed on the status, 401 where 200 was expected.
 */
class DeclaredTokenFreePathsModuleTest {

    @RegisterExtension
    static final QuarkusUnitTest APP = new QuarkusUnitTest()
            .withApplicationRoot(jar -> jar.addPackage(CallFactsAugmentor.class.getPackage())
                    .addClasses(EntryFacade.class, EntryResource.class, PlainResource.class,
                            FixedCallFactsSource.class, TestTokenMechanism.class, TestTokenIdentityProvider.class,
                            TestTokenRequest.class))
            .overrideConfigKey("kumbuka.security.token-free-paths", "/version");

    @Test
    void the_declared_path_answers_without_a_token() {
        given().get("/version").then().statusCode(200).body(equalTo("version"));
    }

    @Test
    void a_neighbour_with_the_same_prefix_is_refused_without_a_token() {
        given().get("/version2").then().statusCode(401);
        given().auth().oauth2("reader").get("/version2").then().statusCode(200).body(equalTo("version2"));
    }

    @Test
    void every_other_path_still_requires_a_token() {
        given().get("/api/open").then().statusCode(401);
        given().get("/api/list").then().statusCode(401);
    }

    @Test
    void the_fixed_entries_stay_on_the_list() {
        given().get("/q/health").then().statusCode(200);
        given().get("/q/metrics").then().statusCode(200);
    }
}
