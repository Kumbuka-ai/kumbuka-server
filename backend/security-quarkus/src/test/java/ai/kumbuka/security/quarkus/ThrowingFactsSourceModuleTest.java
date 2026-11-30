// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.security.quarkus;

import ai.kumbuka.security.quarkus.testapp.EntryFacade;
import ai.kumbuka.security.quarkus.testapp.EntryResource;
import ai.kumbuka.security.quarkus.testapp.TestTokenIdentityProvider;
import ai.kumbuka.security.quarkus.testapp.TestTokenMechanism;
import ai.kumbuka.security.quarkus.testapp.TestTokenRequest;
import ai.kumbuka.security.quarkus.testapp.ThrowingCallFactsSource;
import io.quarkus.test.QuarkusUnitTest;
import io.restassured.response.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * A facts source that fails is no facts source: the call is answered as an
 * unauthenticated one, 401 with the mechanism's challenge, and reaches no
 * declared method. The application below is the test service with
 * {@link ThrowingCallFactsSource} in place of the fixed table; {@code reader}
 * would be admitted to both routes by the fixed table. Neither a
 * scope-addressing nor a scopeless method may answer, and neither may run: the
 * status is 401, the facade's counter stays at zero, and the body carries no
 * trace of the failure (the source's exception names itself and its message,
 * both of which stay in the server).
 *
 * <p>RED STATE, observed 2026-11-29 against the augmentor before this change,
 * which let the source's exception fail the authentication step: both tests
 * failed on the status, 500 where 401 was expected.
 */
class ThrowingFactsSourceModuleTest {

    @RegisterExtension
    static final QuarkusUnitTest APP = new QuarkusUnitTest()
            .withApplicationRoot(jar -> jar.addPackage(CallFactsAugmentor.class.getPackage()).addClasses(EntryFacade.class, EntryResource.class,
                    ThrowingCallFactsSource.class, TestTokenMechanism.class, TestTokenIdentityProvider.class,
                    TestTokenRequest.class));

    @BeforeEach
    void reset() {
        EntryFacade.EXECUTED.set(0);
    }

    @Test
    void a_scope_addressing_method_is_answered_401_and_not_executed_when_the_facts_source_fails() {
        Response response = given().auth().oauth2("reader").get("/api/alpha/entry");

        assertUnauthenticated(response);
        assertThat(EntryFacade.EXECUTED.get()).as("calls that reached the facade").isZero();
    }

    @Test
    void a_scopeless_method_is_answered_401_and_not_executed_when_the_facts_source_fails() {
        Response response = given().auth().oauth2("reader").get("/api/list");

        assertUnauthenticated(response);
        assertThat(EntryFacade.EXECUTED.get()).as("calls that reached the facade").isZero();
    }

    private static void assertUnauthenticated(Response response) {
        String body = response.asString();
        assertThat(response.statusCode()).as("status, body: %s", body).isEqualTo(401);
        assertThat(response.header("WWW-Authenticate")).as("the mechanism's challenge").isEqualTo("Bearer");
        assertThat(body).as("the body of the refusal")
                .doesNotContain("entry of alpha")
                .doesNotContain("IllegalStateException")
                .doesNotContain("the facts source is unavailable")
                .doesNotContain("\tat ")
                .doesNotContain("ai.kumbuka");
    }
}
