// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.security.quarkus;

import ai.kumbuka.security.quarkus.testapp.CatchingAdapter;
import ai.kumbuka.security.quarkus.testapp.EntryFacade;
import ai.kumbuka.security.quarkus.testapp.EntryResource;
import ai.kumbuka.security.quarkus.testapp.TestTokenIdentityProvider;
import ai.kumbuka.security.quarkus.testapp.TestTokenMechanism;
import ai.kumbuka.security.quarkus.testapp.TestTokenRequest;
import ai.kumbuka.security.quarkus.testapp.ThrowingCallFactsSource;
import ai.kumbuka.security.quarkus.testapp.UnexpectedFailureMapper;
import io.quarkus.test.QuarkusUnitTest;
import io.restassured.response.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.io.PrintWriter;
import java.io.StringWriter;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * A facts source that fails is an unexpected failure of the call, not a
 * missing authentication: the failure reaches the service's own way of
 * answering one, and no declared method runs. The application below is the
 * test service with {@link ThrowingCallFactsSource} in place of the fixed
 * table; {@code reader} would be admitted to the facade's routes by the fixed
 * table.
 *
 * <ul>
 *   <li>On REST the failure reaches the service's catch-all,
 *       {@link UnexpectedFailureMapper}: 500 with the mapper's code.</li>
 *   <li>An adapter that makes the call itself inside
 *       {@code catch (RuntimeException ...)}, {@link CatchingAdapter}, receives
 *       it in its catch block, also where it reads the facts of the call
 *       directly.</li>
 * </ul>
 *
 * <p>Neither a scope-addressing nor a scopeless method may run: the facade's
 * counter stays at zero. Nothing of the source's failure leaves the binding:
 * the body carries no trace of it, and the failure the adapter catches names
 * neither the source's exception nor its message (both stay in the server).
 *
 * <p>RED STATE, observed 2026-12-15 against the augmentor before this change,
 * which answered the source's failure as a missing authentication: every test
 * failed on the status, 401 where 500 or the adapter's 200 was expected.
 */
class ThrowingFactsSourceModuleTest {

    private static final String SOURCE_MESSAGE = "the facts source is unavailable";

    @RegisterExtension
    static final QuarkusUnitTest APP = new QuarkusUnitTest()
            .withApplicationRoot(jar -> jar.addPackage(CallFactsAugmentor.class.getPackage()).addClasses(EntryFacade.class, EntryResource.class,
                    ThrowingCallFactsSource.class, TestTokenMechanism.class, TestTokenIdentityProvider.class,
                    TestTokenRequest.class, UnexpectedFailureMapper.class, CatchingAdapter.class));

    @BeforeEach
    void reset() {
        EntryFacade.EXECUTED.set(0);
        CatchingAdapter.LAST_CAUGHT.set(null);
    }

    @Test
    void a_scope_addressing_method_reaches_the_catch_all_and_is_not_executed_when_the_facts_source_fails() {
        Response response = given().auth().oauth2("reader").get("/api/alpha/entry");

        assertMappedAsUnexpected(response);
        assertThat(EntryFacade.EXECUTED.get()).as("calls that reached the facade").isZero();
    }

    @Test
    void a_scopeless_method_reaches_the_catch_all_and_is_not_executed_when_the_facts_source_fails() {
        Response response = given().auth().oauth2("reader").get("/api/list");

        assertMappedAsUnexpected(response);
        assertThat(EntryFacade.EXECUTED.get()).as("calls that reached the facade").isZero();
    }

    @Test
    void an_adapter_catching_the_call_receives_the_failure_in_its_catch_block() {
        Response response = given().auth().oauth2("reader").get("/adapter/list");

        assertCaughtByAdapter(response);
        assertThat(EntryFacade.EXECUTED.get()).as("calls that reached the facade").isZero();
    }

    @Test
    void reading_the_facts_of_the_call_fails_with_the_failure_and_never_yields_empty_facts() {
        Response response = given().auth().oauth2("reader").get("/adapter/facts");

        assertCaughtByAdapter(response);
    }

    private static void assertMappedAsUnexpected(Response response) {
        String body = response.asString();
        assertThat(response.statusCode()).as("status, body: %s", body).isEqualTo(500);
        assertThat(body).as("the answer of the service's catch-all").isEqualTo(UnexpectedFailureMapper.CODE);
        assertNoTrace(body);
    }

    private static void assertCaughtByAdapter(Response response) {
        String body = response.asString();
        assertThat(response.statusCode()).as("status, body: %s", body).isEqualTo(200);
        assertThat(body).as("the answer of the adapter's catch block").isEqualTo(CatchingAdapter.CAUGHT);
        RuntimeException caught = CatchingAdapter.LAST_CAUGHT.get();
        assertThat(caught).as("the failure the catch block received").isNotNull();
        StringWriter trace = new StringWriter();
        caught.printStackTrace(new PrintWriter(trace));
        assertThat(trace.toString()).as("the failure the binding hands to the adapter, with its causes")
                .doesNotContain(SOURCE_MESSAGE)
                .doesNotContain(ThrowingCallFactsSource.class.getName())
                .doesNotContain(IllegalStateException.class.getName());
    }

    private static void assertNoTrace(String body) {
        assertThat(body).as("the body of the answer")
                .doesNotContain("entry of alpha")
                .doesNotContain("IllegalStateException")
                .doesNotContain(SOURCE_MESSAGE)
                .doesNotContain("\tat ")
                .doesNotContain("ai.kumbuka");
    }
}
