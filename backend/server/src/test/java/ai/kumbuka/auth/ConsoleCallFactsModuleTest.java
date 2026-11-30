// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.auth;

import ai.kumbuka.architecture.PermissionCatalogueTest;
import ai.kumbuka.config.MemoryConfig;
import ai.kumbuka.repo.ScopeAccessRepository;
import ai.kumbuka.repo.ScopeAccessRepository.ScopeAccess;
import ai.kumbuka.security.contract.CallFacts;
import ai.kumbuka.security.contract.ScopeGrant;
import ai.kumbuka.security.quarkus.CallFactsAugmentor;
import io.quarkus.security.identity.AuthenticationRequestContext;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.security.runtime.QuarkusSecurityIdentity;
import io.smallrye.mutiny.Uni;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The facts of a console call, established by the two augmentors a deployment
 * runs and the community facts source, against a mocked scope view and
 * configuration.
 *
 * <p>The identity is built as the web-application tenant {@code admin} builds
 * it: its principal is the ID token, which carries the subject and the client
 * and no realm roles, and its roles are the realm roles Quarkus read from the
 * access token ({@code quarkus.oidc.admin.roles.source=accesstoken}). The
 * expected permissions are the catalogue's rows, written out in
 * {@link PermissionCatalogueTest}.
 */
class ConsoleCallFactsModuleTest {

    private static final UUID TENANT = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID ALPHA = UUID.fromString("0a0a0a0a-0000-0000-0000-000000000001");
    private static final String SUBJECT = "console-subject";
    private static final AuthenticationRequestContext HERE = supplier -> Uni.createFrom().item(supplier);

    private ScopeAccessRepository scopes;
    private CallFactsAugmentor binding;

    @BeforeEach
    void setUp() {
        scopes = mock(ScopeAccessRepository.class);
        MemoryConfig config = mock(MemoryConfig.class);
        when(config.tenantId()).thenReturn(TENANT);
        when(scopes.sharedScopes(SUBJECT)).thenReturn(List.of(new ScopeAccess(ALPHA, "alpha")));
        binding = new CallFactsAugmentor(new CommunityCallFacts(scopes, config));
    }

    @Test
    void a_console_call_with_owner_in_the_access_token_holds_the_permissions_of_owner() {
        CallFacts facts = factsOf(consoleCall("owner"));

        assertThat(facts.permissions()).isEqualTo(PermissionCatalogueTest.ALL);
        assertThat(facts.roleAnchors()).containsExactly("owner");
    }

    @Test
    void a_console_call_with_administration_holds_every_permission_but_the_tag_vocabulary() {
        assertThat(factsOf(consoleCall("administration")).permissions())
            .isEqualTo(PermissionCatalogueTest.ADMINISTRATION);
    }

    @Test
    void the_transitional_roles_and_a_content_role_hold_no_permission_of_the_administration() {
        assertThat(factsOf(consoleCall("admin")).permissions()).isEmpty();
        assertThat(factsOf(consoleCall("admin", "member")).permissions()).isEmpty();
        assertThat(factsOf(consoleCall("memory-reader")).permissions()).containsExactly("platform.tag.read");
    }

    @Test
    void without_the_console_role_claims_the_id_token_alone_carries_no_role() {
        SecurityIdentity facts = binding.augment(consoleCall("owner"), HERE).await().indefinitely();

        assertThat(facts.<CallFacts>getAttribute(CallFactsAugmentor.FACTS_ATTRIBUTE).permissions())
            .as("the binding reads the principal's claims, and the ID token carries no realm roles: "
                + "without ConsoleRoleClaims an owner would hold nothing")
            .isEmpty();
    }

    @Test
    void the_console_role_claims_run_before_the_binding() {
        assertThat(new ConsoleRoleClaims().priority())
            .as("an augmentor of higher priority runs first")
            .isGreaterThan(binding.priority());
    }

    @Test
    void the_facts_carry_subject_tenant_channel_and_the_shared_scopes_of_the_view() {
        CallFacts facts = factsOf(consoleCall("owner"));

        assertThat(facts.subject()).isEqualTo(SUBJECT);
        assertThat(facts.actor()).isEmpty();
        assertThat(facts.tenant()).isEqualTo(TENANT);
        assertThat(facts.channel()).isEqualTo("kumbuka-admin");
        assertThat(facts.scopes()).containsExactly(new ScopeGrant(ALPHA, "alpha"));
    }

    @Test
    void the_identity_keeps_its_roles_and_its_subject() {
        SecurityIdentity augmented = new ConsoleRoleClaims().augment(consoleCall("owner"), HERE)
            .await().indefinitely();

        assertThat(augmented.getRoles()).containsExactly("owner");
        assertThat(augmented.getPrincipal().getName()).isEqualTo(SUBJECT);
    }

    private CallFacts factsOf(SecurityIdentity identity) {
        SecurityIdentity withRoles = new ConsoleRoleClaims().augment(identity, HERE).await().indefinitely();
        SecurityIdentity withFacts = binding.augment(withRoles, HERE).await().indefinitely();
        return Optional.ofNullable(withFacts.<CallFacts>getAttribute(CallFactsAugmentor.FACTS_ATTRIBUTE))
            .orElseThrow(() -> new AssertionError("the call carries no facts"));
    }

    /** A console call as the web-application tenant builds its identity. */
    private static SecurityIdentity consoleCall(String... accessTokenRoles) {
        return QuarkusSecurityIdentity.builder()
            .setPrincipal(new IdTokenPrincipal(SUBJECT))
            .addRoles(Set.of(accessTokenRoles))
            .build();
    }
}
