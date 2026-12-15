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
 * A facts source that fails makes a console call an unexpected failure, not an
 * unauthenticated one: 500, no part of the failure in the body, and no method
 * of the administration runs. The call carries the roles of an owner, which
 * would be admitted everywhere with the community facts source.
 */
@QuarkusTest
@TestProfile(ThrowingCallFacts.Profile.class)
class ThrowingFactsSourceIT {

    @InjectMock KeycloakAdminService keycloak;

    @Test
    void the_roster_is_answered_500_and_not_read_when_the_facts_source_fails() {
        Response response = given()
            .header("Authorization", "Console console-throwing owner")
            .when().get("/api/users");

        assertUnexpectedFailure(response);
        verifyNoInteractions(keycloak);
    }

    @Test
    void the_overview_is_answered_500_when_the_facts_source_fails() {
        assertUnexpectedFailure(given()
            .header("Authorization", "Console console-throwing owner")
            .when().get("/api/overview"));
    }

    private static void assertUnexpectedFailure(Response response) {
        String body = response.asString();
        assertThat(response.statusCode()).as("status, body: %s", body).isEqualTo(500);
        assertThat(body).as("the body of the failure")
            .doesNotContain(ThrowingCallFacts.MESSAGE)
            .doesNotContain("IllegalStateException")
            .doesNotContain("\tat ")
            .doesNotContain("ai.kumbuka");
    }
}
