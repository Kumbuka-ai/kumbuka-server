// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.admin;

import ai.kumbuka.keycloak.KeycloakAdminService;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@QuarkusTest
class AdminConnectorResourceTest {

    @InjectMock KeycloakAdminService keycloak;

    @Test
    @TestSecurity(user = "admin-sub", roles = {"owner"})
    void get_returnsClientAndMaskedSecret_andNamesNoEndpointOnCE() {
        when(keycloak.getConnectorSecretMasked(anyString()))
            .thenReturn("•••••••••••••••••••••••••••••cret");

        given()
            .when().get("/api/connector")
            .then()
                .statusCode(200)
                // The client and its secret are the core's to administer and stay.
                .body("clientId", equalTo("kumbuka-connector"))
                .body("clientSecretMasked", endsWith("cret"))
                .body("idpName", equalTo("Keycloak"))
                // The endpoint is not. With no template configured (the self-hosted
                // default of this test profile) the card names none, rather than
                // a path this service stopped serving.
                .body("endpoint", nullValue())
                .body("mcpUrl", nullValue());
    }

    @Test
    @TestSecurity(user = "admin-sub", roles = {"owner"})
    void rotate_callsKeycloakAndReturnsNewMasked() {
        when(keycloak.rotateConnectorSecret(anyString(), anyString()))
            .thenReturn("•••••••••••••••••••••••••••••w123");

        given()
            .when().post("/api/connector/secret/rotate")
            .then()
                .statusCode(200)
                .body("clientSecretMasked", endsWith("w123"));

        verify(keycloak).rotateConnectorSecret("kumbuka-connector", "admin-sub");
    }

    @Test
    @TestSecurity(user = "admin-sub", roles = {"administration"})
    void get_asAdministration_isAllowed() {
        when(keycloak.getConnectorSecretMasked(anyString()))
            .thenReturn("•••••••••••••••••••••••••••••cret");

        given()
            .when().get("/api/connector")
            .then()
                .statusCode(200)
                .body("clientId", equalTo("kumbuka-connector"));
    }

    @Test
    @TestSecurity(user = "member-sub", roles = {"memory-reader"})
    void get_asContentRoleOnly_isForbidden() {
        given()
            .when().get("/api/connector")
            .then().statusCode(403);

        verify(keycloak, never()).getConnectorSecretMasked(anyString());
    }

    @Test
    @TestSecurity(user = "member-sub", roles = {"memory-reader"})
    void rotate_asContentRoleOnly_isForbidden() {
        given()
            .when().post("/api/connector/secret/rotate")
            .then().statusCode(403);

        verify(keycloak, never()).rotateConnectorSecret(anyString(), anyString());
    }

    @Test
    void isSaas_trueOnlyWhenTemplateSet() {
        // The generic template (no <alias> placeholder) still
        // marks a hosted deployment.
        assertThat(AdminConnectorResource.isSaas("https://mcp.kumbuka.ai/mcp")).isTrue();
        assertThat(AdminConnectorResource.isSaas("")).isFalse();
        assertThat(AdminConnectorResource.isSaas("   ")).isFalse();
        assertThat(AdminConnectorResource.isSaas(null)).isFalse();
    }

    @Test
    void resolveClientId_alwaysUsesBaseClientId() {
        // one generic connector client for self-hosted and hosted alike —
        // there is no per-tenant <alias> suffix any more.
        assertThat(AdminConnectorResource.resolveClientId("kumbuka-connector"))
            .isEqualTo("kumbuka-connector");
    }

    @Test
    void mask_helper_leavesShortSecretsFullyMasked() {
        assertThat(KeycloakAdminService.mask("abcd"))
            .isEqualTo("••••");
        assertThat(KeycloakAdminService.mask("sk_live_abcdef12"))
            .isEqualTo("••••••••••••ef12");
        assertThat(KeycloakAdminService.mask(null)).isNull();
    }
}
