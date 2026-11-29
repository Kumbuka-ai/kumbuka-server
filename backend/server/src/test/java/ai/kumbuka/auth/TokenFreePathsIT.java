// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.auth;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;

/**
 * Without a token, exactly the endpoints that answered without one before the
 * permission check was embedded still answer, each by its own rules, and
 * everything else is refused by the check's token policy.
 *
 * <p>The expected list is written here from the measurement of the service
 * before the change, never read from its configuration: the four
 * {@code @PermitAll} resources -- {@code /api/version}, the internal
 * {@code /api/internal/erase-subject} and {@code /api/internal/purge-tenant}
 * behind their own bearer secret, and the public
 * {@code /api/public/waitlist-intake} -- and the health endpoints. Each
 * answers here with a status only the resource itself gives: the version
 * body, the 400 of an incomplete erasure request presented with the right
 * secret, the 400 of an intake request without a valid email.
 */
@QuarkusTest
class TokenFreePathsIT {

    /** The bearer secret of the internal erasure endpoints in the test profile. */
    private static final String ERASURE_SECRET = "Bearer test-erase-token";

    @Test
    void the_version_answers_without_a_token() {
        given().when().get("/api/version")
            .then().statusCode(200).body("version", notNullValue());
    }

    @Test
    void the_internal_erasure_endpoints_reach_their_own_check_without_a_token() {
        for (String path : new String[] {"/api/internal/erase-subject", "/api/internal/purge-tenant"}) {
            given().header("Authorization", ERASURE_SECRET).contentType(ContentType.JSON).body("{}")
                .when().post(path)
                .then().statusCode(400).body("error", equalTo("bad_request"));
        }
    }

    @Test
    void the_waitlist_intake_answers_without_a_token() {
        given().contentType(ContentType.JSON)
            .body("{\"email\":\"not-an-email\",\"teamName\":\"Acme\"}")
            .when().post("/api/public/waitlist-intake")
            .then().statusCode(400).body("error", equalTo("invalid_request"));
    }

    @Test
    void health_answers_without_a_token() {
        given().when().get("/q/health/live").then().statusCode(200);
    }

    @Test
    void the_administration_refuses_a_call_without_a_token() {
        given().when().get("/api/users").then().statusCode(401);
        given().when().get("/api/scopes").then().statusCode(401);
        given().contentType(ContentType.JSON).body("{\"slug\":\"x\",\"name\":\"x\"}")
            .when().post("/api/scopes").then().statusCode(401);
    }

    @Test
    void a_neighbour_of_a_declared_path_is_refused_without_a_token() {
        given().when().get("/api/versions").then().statusCode(401);
        given().when().get("/api/internal/erase-subjects").then().statusCode(401);
    }

    @Test
    void the_session_refuses_a_call_without_a_token() {
        given().when().get("/api/auth/me").then().statusCode(401);
    }
}
