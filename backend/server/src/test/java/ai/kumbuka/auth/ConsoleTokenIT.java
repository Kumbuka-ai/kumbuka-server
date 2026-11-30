// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.auth;

import ai.kumbuka.admin.MuteTestSupport;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;

/**
 * A console call whose realm roles are in the access token and not in the ID
 * token reaches the administration with the permissions of those roles: the
 * identity goes through Quarkus' identity provider manager, so the service's
 * own augmentors run in the order Quarkus gives them ({@link ConsoleRoleClaims}
 * first, then the binding's), against the real facts source and the real
 * scope view. Nothing here grants anything; the roles decide.
 */
@QuarkusTest
@TestProfile(ConsoleTokenProfile.class)
class ConsoleTokenIT {

    private static final String SEEDED_MEMBER = "console-token-seeded-member";

    @Inject MuteTestSupport seed;

    @BeforeEach
    void seedAMember() {
        seed.setMuted(SEEDED_MEMBER, false);
    }

    @Test
    void owner_in_the_access_token_reaches_the_overview_with_its_roster() {
        given()
            .header("Authorization", "Console console-owner owner")
            .when().get("/api/overview")
            .then()
                .statusCode(200)
                .body("members.subject", hasItem(SEEDED_MEMBER));
    }

    @Test
    void owner_in_the_access_token_is_labelled_admin_by_the_session() {
        given()
            .header("Authorization", "Console console-owner-me owner")
            .when().get("/api/auth/me")
            .then()
                .statusCode(200)
                .body("subject", equalTo("console-owner-me"))
                .body("role", equalTo("admin"));
    }

    @Test
    void administration_in_the_access_token_reaches_the_settings() {
        given()
            .header("Authorization", "Console console-administration administration")
            .when().get("/api/settings")
            .then().statusCode(200);
    }

    @Test
    void the_transitional_roles_reach_nothing_of_the_administration() {
        given()
            .header("Authorization", "Console console-admin admin,member")
            .when().get("/api/overview")
            .then().statusCode(403);
        given()
            .header("Authorization", "Console console-admin admin")
            .when().get("/api/settings")
            .then().statusCode(403);
    }

    @Test
    void a_content_role_reaches_nothing_of_the_administration() {
        given()
            .header("Authorization", "Console console-reader memory-reader")
            .when().get("/api/scopes")
            .then().statusCode(403);
    }
}
