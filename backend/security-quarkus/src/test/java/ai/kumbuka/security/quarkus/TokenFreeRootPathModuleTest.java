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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

/**
 * The root path {@code /} declared as token-free refuses the start of the
 * service, naming the property and the reason: below it lies every path, so it
 * would switch the token off. If the service starts, the extension fails the
 * class; the test method below runs only then, and fails as well.
 *
 * <p>RED STATE, observed 2026-11-29 before the declaration was read: the
 * service started, and the class failed on the expected start failure.
 */
class TokenFreeRootPathModuleTest {

    @RegisterExtension
    static final QuarkusUnitTest APP = new QuarkusUnitTest()
            .withApplicationRoot(jar -> jar.addPackage(CallFactsAugmentor.class.getPackage())
                    .addClasses(EntryFacade.class, EntryResource.class, PlainResource.class,
                            FixedCallFactsSource.class, TestTokenMechanism.class, TestTokenIdentityProvider.class,
                            TestTokenRequest.class, StartFailure.class))
            .overrideConfigKey("kumbuka.security.token-free-paths", "/")
            .assertException(failure -> assertThat(StartFailure.messages(failure))
                    .contains("kumbuka.security.token-free-paths")
                    .contains("'/'")
                    .contains("is the root"));

    @Test
    void the_service_does_not_start() {
        fail("the service started with the root path declared as token-free");
    }
}
