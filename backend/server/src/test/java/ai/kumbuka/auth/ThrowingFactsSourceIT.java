// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.auth;

import ai.kumbuka.keycloak.KeycloakAdminService;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * A facts source that fails turns a console call into an unauthenticated one:
 * 401, no part of the failure in the body, and no method of the
 * administration runs. The call carries the roles of an owner, which would be
 * admitted everywhere with the community facts source.
 */
@QuarkusTest
@TestProfile(ThrowingCallFacts.Profile.class)
class ThrowingFactsSourceIT {

    @InjectMock KeycloakAdminService keycloak;

    @Test
    void the_roster_is_answered_401_and_not_read_when_the_facts_source_fails() {
        Response response = given()
            .header("Authorization", "Console console-throwing owner")
            .when().get("/api/users");

        assertUnauthenticated(response);
        verifyNoInteractions(keycloak);
    }

    @Test
    void the_overview_is_answered_401_when_the_facts_source_fails() {
        assertUnauthenticated(given()
            .header("Authorization", "Console console-throwing owner")
            .when().get("/api/overview"));
    }

    private static void assertUnauthenticated(Response response) {
        String body = response.asString();
        assertThat(response.statusCode()).as("status, body: %s", body).isEqualTo(401);
        assertThat(body).as("the body of the refusal")
            .doesNotContain(ThrowingCallFacts.MESSAGE)
            .doesNotContain("IllegalStateException")
            .doesNotContain("\tat ")
            .doesNotContain("ai.kumbuka");
    }
}
