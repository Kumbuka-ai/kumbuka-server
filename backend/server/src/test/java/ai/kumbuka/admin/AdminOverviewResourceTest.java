// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.admin;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;

/**
 * Read-authz on the dashboard aggregate: GET /api/overview needs
 * {@code platform.tenant.read}, and its {@code members[]}, which carries roster
 * PII (email, role, status), is projected from the facts of the call: the
 * roster where they hold {@code platform.member.read}, empty otherwise
 * ({@code AdminOverviewProjectionTest} holds the empty branch). Both catalogue
 * roles of the administration hold both, so the list is filled for each; a
 * caller with a content role only, or with the transitional {@code admin}
 * alone, is refused.
 */
@QuarkusTest
class AdminOverviewResourceTest {

    private static final String SEEDED_MEMBER = "overview-seeded-member";

    @Inject MuteTestSupport seed;

    @BeforeEach
    void seedAMember() {
        seed.setMuted(SEEDED_MEMBER, false);
    }

    @Test
    @TestSecurity(user = "owner-sub", roles = {"owner"})
    void overview_asOwner_carriesTheRoster() {
        given()
            .when().get("/api/overview")
            .then()
                .statusCode(200)
                .body("members", notNullValue())
                .body("members.subject", hasItem(SEEDED_MEMBER));
    }

    @Test
    @TestSecurity(user = "administration-sub", roles = {"administration"})
    void overview_asAdministration_carriesTheRoster() {
        given()
            .when().get("/api/overview")
            .then()
                .statusCode(200)
                .body("members.subject", hasItem(SEEDED_MEMBER));
    }

    @Test
    @TestSecurity(user = "member-sub", roles = {"memory-reader"})
    void overview_asContentRoleOnly_isForbidden() {
        given()
            .when().get("/api/overview")
            .then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "member-sub", roles = {"admin"})
    void overview_asTransitionalAdminRoleOnly_isForbidden() {
        given()
            .when().get("/api/overview")
            .then().statusCode(403);
    }
}
