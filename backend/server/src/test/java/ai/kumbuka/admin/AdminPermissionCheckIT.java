// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.admin;

import ai.kumbuka.erasure.MemberErasureService;
import ai.kumbuka.keycloak.KeycloakAdminService;
import ai.kumbuka.keycloak.KeycloakAdminService.KeycloakUser;
import ai.kumbuka.repo.ScopeRepository;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The permission check of the administration end to end, over every public
 * method of its five resources, under the catalogue roles.
 *
 * <ul>
 *   <li>{@code owner} and {@code administration} reach every method: each call
 *       answers the status of its method body, never 401 or 403;</li>
 *   <li>a caller holding only the content role {@code memory-reader}, and one
 *       holding only the transitional realm role {@code admin}, are refused
 *       with 403 at every method, and no method body runs: the identity
 *       provider and the erasure are never asked, and no scope is created.</li>
 * </ul>
 *
 * <p>The calls and the statuses their bodies answer are written here, one per
 * method, from the five resources' routes; the Keycloak side and the erasure
 * are mocked, the scopes, the settings and the facts of the call are the real
 * ones.
 */
@QuarkusTest
class AdminPermissionCheckIT {

    private static final String TARGET = "perm-check-target";
    private static final String TARGET_EMAIL = "perm-check-target@example.test";

    @InjectMock KeycloakAdminService keycloak;
    @InjectMock MemberErasureService erasure;
    @Inject ScopeRepository scopes;

    /** One call of a method of the administration, and the status its body answers. */
    record Call(String method, String path, String body, int answers) {

        /**
         * Sends the call as the console does, with a JSON content type even
         * where it carries no body: the resources consume JSON, and a request
         * without that type would be answered 415 before the check is reached.
         */
        Response send() {
            RequestSpecification request = given().urlEncodingEnabled(false).contentType(ContentType.JSON);
            if (body != null) {
                request = request.body(body);
            }
            return request.when().request(method, path);
        }

        @Override
        public String toString() {
            return method + " " + path;
        }
    }

    /** Every public method of the five resources, in an order in which each call can succeed. */
    static List<Call> everyMethod(String slug) {
        return List.of(
            new Call("GET", "/api/users", null, 200),
            new Call("GET", "/api/users/directory", null, 200),
            new Call("POST", "/api/users", "{\"email\":\"perm-check-new@example.test\",\"role\":\"member\"}", 201),
            new Call("PATCH", "/api/users/" + TARGET, "{}", 200),
            new Call("POST", "/api/users/" + TARGET + "/resend-invite", null, 204),
            new Call("DELETE", "/api/users/" + TARGET, null, 204),
            new Call("POST", "/api/users/" + TARGET + "/erase", "{\"typedConfirm\":\"" + TARGET_EMAIL + "\"}", 200),
            new Call("GET", "/api/scopes", null, 200),
            // Scope names are unique in the tenant and the database is shared
            // across the cases, so each name carries the case's unique slug.
            new Call("POST", "/api/scopes", "{\"slug\":\"" + slug + "\",\"name\":\"" + slug + "\"}", 201),
            new Call("PATCH", "/api/scopes/" + slug, "{\"name\":\"" + slug + " renamed\"}", 200),
            new Call("POST", "/api/scopes/" + slug + ":archive", null, 204),
            new Call("POST", "/api/scopes/" + slug + ":unarchive", null, 204),
            new Call("POST", "/api/scopes/" + slug + ":lock", null, 204),
            new Call("POST", "/api/scopes/" + slug + ":unlock", null, 204),
            new Call("GET", "/api/settings", null, 200),
            new Call("PATCH", "/api/settings", "{}", 200),
            new Call("GET", "/api/overview", null, 200),
            new Call("GET", "/api/connector", null, 200),
            new Call("POST", "/api/connector/secret/rotate", null, 200));
    }

    @BeforeEach
    void keycloakAnswers() {
        KeycloakUser target = new KeycloakUser(TARGET, TARGET, TARGET_EMAIL, "Perm", "Check", "member",
            "invited", Instant.EPOCH);
        when(keycloak.listUsers()).thenReturn(List.of(target));
        when(keycloak.findById(TARGET)).thenReturn(target);
        when(keycloak.invite(anyString(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
            anyString())).thenReturn(target);
        when(keycloak.getConnectorSecretMasked(anyString())).thenReturn("••••cret");
        when(keycloak.rotateConnectorSecret(anyString(), anyString())).thenReturn("••••w123");
        when(erasure.eraseSubject(TARGET)).thenReturn(new MemberErasureService.EraseResult(0));
    }

    @Test
    @TestSecurity(user = "perm-check-owner", roles = {"owner"})
    void owner_reaches_every_method_of_the_administration() {
        assertEveryMethodAnswersItsBody(uniqueSlug("owner"));
    }

    @Test
    @TestSecurity(user = "perm-check-administration", roles = {"administration"})
    void administration_reaches_every_method_of_the_administration() {
        assertEveryMethodAnswersItsBody(uniqueSlug("administration"));
    }

    @Test
    @TestSecurity(user = "perm-check-reader", roles = {"memory-reader"})
    void a_content_role_alone_is_refused_at_every_method_and_no_body_runs() {
        assertEveryMethodIsRefusedUnrun(uniqueSlug("reader"));
    }

    @Test
    @TestSecurity(user = "perm-check-admin", roles = {"admin"})
    void the_transitional_admin_role_alone_is_refused_at_every_method_and_no_body_runs() {
        assertEveryMethodIsRefusedUnrun(uniqueSlug("admin"));
    }

    private static void assertEveryMethodAnswersItsBody(String slug) {
        List<String> answered = new ArrayList<>();
        List<String> expected = new ArrayList<>();
        for (Call call : everyMethod(slug)) {
            answered.add(call + " " + call.send().statusCode());
            expected.add(call + " " + call.answers());
        }
        assertThat(answered).as("the status each method body answers").isEqualTo(expected);
    }

    private void assertEveryMethodIsRefusedUnrun(String slug) {
        List<String> answered = new ArrayList<>();
        List<String> expected = new ArrayList<>();
        for (Call call : everyMethod(slug)) {
            answered.add(call + " " + call.send().statusCode());
            expected.add(call + " 403");
        }
        assertThat(answered).as("every method refuses the caller").isEqualTo(expected);
        verifyNoInteractions(keycloak, erasure);
        assertThat(scopes.findBySlug(slug)).as("no scope was created").isEmpty();
    }

    private static String uniqueSlug(String role) {
        return "perm-check-" + role + "-" + UUID.randomUUID().toString().substring(0, 8);
    }
}
