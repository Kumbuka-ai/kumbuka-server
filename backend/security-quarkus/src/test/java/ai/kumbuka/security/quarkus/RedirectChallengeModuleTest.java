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
import ai.kumbuka.security.quarkus.testapp.RedirectingTestMechanism;
import ai.kumbuka.security.quarkus.testapp.TestTokenIdentityProvider;
import ai.kumbuka.security.quarkus.testapp.TestTokenRequest;
import io.quarkus.test.QuarkusUnitTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

/**
 * The binding refuses an anonymous call by the challenge of the service's own
 * mechanism, never by a 401 of its own: behind a web application's sign-in,
 * whose challenge is a redirect to the identity provider, every path off the
 * list answers that redirect, so a browser that reaches a sign-in path without
 * a session is sent to sign in, exactly as an {@code @Authenticated} method
 * sends it. A declared token-free path answers without a session.
 *
 * <p>RED STATE, observed 2026-11-29 with the expected status of the redirects
 * turned to 401: both redirect tests failed, the service answered 302 with the
 * sign-in location.
 */
class RedirectChallengeModuleTest {

    @RegisterExtension
    static final QuarkusUnitTest APP = new QuarkusUnitTest()
            .withApplicationRoot(jar -> jar.addPackage(CallFactsAugmentor.class.getPackage())
                    .addClasses(EntryFacade.class, EntryResource.class, PlainResource.class,
                            FixedCallFactsSource.class, RedirectingTestMechanism.class,
                            TestTokenIdentityProvider.class, TestTokenRequest.class))
            .overrideConfigKey("kumbuka.security.token-free-paths", "/version");

    @Test
    void a_path_off_the_list_redirects_to_the_sign_in_without_a_session() {
        given().redirects().follow(false).get("/api/open")
                .then().statusCode(302).header("Location", RedirectingTestMechanism.SIGN_IN);
        given().redirects().follow(false).get("/version2")
                .then().statusCode(302).header("Location", RedirectingTestMechanism.SIGN_IN);
    }

    @Test
    void a_declared_method_redirects_to_the_sign_in_without_a_session() {
        given().redirects().follow(false).get("/api/list")
                .then().statusCode(302).header("Location", RedirectingTestMechanism.SIGN_IN);
    }

    @Test
    void with_a_session_the_same_paths_answer() {
        given().auth().oauth2("reader").get("/api/open").then().statusCode(200).body(equalTo("open"));
        given().auth().oauth2("reader").get("/api/list").then().statusCode(200).body(equalTo("list"));
    }

    @Test
    void a_declared_token_free_path_answers_without_a_session() {
        given().redirects().follow(false).get("/version").then().statusCode(200).body(equalTo("version"));
    }
}
