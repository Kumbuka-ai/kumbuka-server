// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.repo;

import ai.kumbuka.repo.ScopeAccessRepository.ScopeAccess;
import ai.kumbuka.tenancy.TenantContext;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.UserTransaction;
import org.hibernate.Session;
import org.junit.jupiter.api.Test;

import java.sql.Statement;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The scope set of the facts of a call, as {@link ScopeAccessRepository}
 * reads it from {@code platform.scope_access}: the shared scopes of the
 * caller's tenant that the view answers for the caller, never the private
 * scope, never another tenant's.
 *
 * <p><b>Every case runs in one transaction that is rolled back</b>, so the
 * shared DevServices database is left untouched. DevServices hands out a
 * SUPERUSER, which row-level security never binds, so each case first gives
 * the base tables and the view to the core's runtime role {@code kumbuka} --
 * not super, not BYPASSRLS, the owner the deployment's owner normalisation
 * leaves -- and then continues AS that role, the idiom of
 * {@code TagVocabularyIT}. The repository therefore reads the view under the
 * real role and under {@code FORCE ROW LEVEL SECURITY}, as the core does in
 * production.
 */
@QuarkusTest
@org.junit.jupiter.api.Tag("integration")
class ScopeAccessRepositoryIT {

    @Inject ScopeAccessRepository scopeAccess;
    @Inject EntityManager em;
    @Inject UserTransaction tx;
    @Inject TenantContext tenantContext;

    /** The V1 seed tenant, which the test profile binds by default. */
    static final UUID TENANT_A = UUID.fromString("00000000-0000-0000-0000-000000000001");
    /** A second tenant, seeded per case and rolled back with it. */
    static final UUID TENANT_B = UUID.fromString("00000000-0000-0000-0000-0000000000c3");

    /** The core's runtime role (V25). */
    static final String CORE = "kumbuka";

    static final String MEMBER = "scope-access-it-member";
    static final String PEER = "scope-access-it-peer";
    static final String B_MEMBER = "scope-access-it-b-member";

    static final String PROJECT = "scope-access-it-project";
    static final String B_PROJECT = "scope-access-it-b-project";

    @Test
    void an_active_member_reads_the_shared_scopes_of_the_tenant_and_no_private_one() throws Exception {
        inRolledBackTx(() -> {
            seed();
            List<String> slugs = slugs(scopeAccess.sharedScopes(MEMBER));

            assertThat(slugs).as("the project and the global scope of tenant A")
                .contains(PROJECT, "global");
            assertThat(slugs).as("never the private scope, never tenant B's")
                .doesNotContain("private", B_PROJECT);
        });
    }

    @Test
    void each_scope_carries_its_technical_identity() throws Exception {
        inRolledBackTx(() -> {
            seed();
            List<ScopeAccess> shared = scopeAccess.sharedScopes(MEMBER);
            // Read after the repository: its tenant binding holds for the rest
            // of the transaction, and the runtime role sees the row under it.
            UUID expected = (UUID) em.createNativeQuery(
                    "SELECT id FROM platform.scope WHERE slug = ?1")
                .setParameter(1, PROJECT)
                .getSingleResult();

            assertThat(shared).contains(new ScopeAccess(expected, PROJECT));
        });
    }

    @Test
    void a_subject_the_tenant_does_not_know_reads_nothing() throws Exception {
        inRolledBackTx(() -> {
            seed();
            assertThat(scopeAccess.sharedScopes("scope-access-it-nobody")).isEmpty();
        });
    }

    @Test
    void a_member_of_another_tenant_reads_nothing_under_this_tenant() throws Exception {
        inRolledBackTx(() -> {
            seed();
            assertThat(scopeAccess.sharedScopes(B_MEMBER))
                .as("the binding is tenant A; tenant B's member is no member of A")
                .isEmpty();
        });
    }

    // ---- helpers ------------------------------------------------------------

    @FunctionalInterface
    interface Body { void run() throws Exception; }

    private void inRolledBackTx(Body body) throws Exception {
        try (AutoCloseable ignored = tenantContext.bind(TENANT_A)) {
            tx.begin();
            try {
                body.run();
            } finally {
                tx.rollback();
            }
        }
    }

    /**
     * As the superuser, inside the case's transaction: the production owner
     * shape, members and scopes of two tenants, tenant A's private scope
     * authored by a peer. Then the switch to the core's runtime role, which
     * the rest of the case runs as.
     */
    private void seed() {
        sql("ALTER TABLE platform.scope OWNER TO " + CORE);
        sql("ALTER TABLE platform.user_account OWNER TO " + CORE);
        sql("ALTER VIEW platform.scope_access OWNER TO " + CORE);

        sql("INSERT INTO platform.user_account (tenant_id, subject, email, role, status, muted) VALUES "
          + "('" + TENANT_A + "','" + MEMBER   + "','" + MEMBER   + "@example.test','member','active',false),"
          + "('" + TENANT_A + "','" + PEER     + "','" + PEER     + "@example.test','member','active',false),"
          + "('" + TENANT_B + "','" + B_MEMBER + "','" + B_MEMBER + "@example.test','member','active',false)");
        sql("INSERT INTO platform.scope (tenant_id, name, slug, kind, created_by, locked) VALUES "
          + "('" + TENANT_A + "','Scope access IT','"   + PROJECT   + "','project','" + MEMBER   + "',false),"
          + "('" + TENANT_B + "','Scope access IT B','" + B_PROJECT + "','project','" + B_MEMBER + "',false)");
        sql("INSERT INTO platform.scope (tenant_id, name, slug, kind) VALUES "
          + "('" + TENANT_A + "','global','global','global') ON CONFLICT DO NOTHING");
        sql("INSERT INTO platform.scope (tenant_id, name, slug, kind) VALUES "
          + "('" + TENANT_A + "','private','private','private') ON CONFLICT DO NOTHING");
        sql("UPDATE platform.scope SET created_by = '" + MEMBER + "' "
          + "WHERE tenant_id = '" + TENANT_A + "' AND kind = 'private'");

        sql("SET LOCAL SESSION AUTHORIZATION " + CORE);
    }

    private static List<String> slugs(List<ScopeAccess> scopes) {
        return scopes.stream().map(ScopeAccess::slug).toList();
    }

    /** Raw JDBC on the transaction's own connection. */
    private void sql(String statement) {
        em.unwrap(Session.class).doWork(c -> {
            try (Statement s = c.createStatement()) {
                s.execute(statement);
            }
        });
    }
}
