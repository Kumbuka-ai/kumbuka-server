// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.admin;

import ai.kumbuka.admin.dto.AdminDtos.MemberSummary;
import ai.kumbuka.security.contract.AuthenticationContext;
import ai.kumbuka.security.contract.CallFacts;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The member summary of the overview, and the console's role label, are
 * projections of the facts of the call, not checks: the summary is the roster
 * where the facts hold {@code platform.member.read} and empty otherwise, and
 * the label is {@code admin} where they hold {@code platform.tenant.read}.
 */
class AdminOverviewProjectionTest {

    private static final MemberSummary ALICE = new MemberSummary(
        UUID.fromString("00000000-0000-0000-0000-0000000000a1"), "sub-alice", "alice@example.test",
        "Alice", "admin", "active", false);

    @Test
    void the_summary_is_empty_for_facts_without_platform_member_read() {
        AtomicInteger reads = new AtomicInteger();
        List<MemberSummary> members = AdminOverviewResource.membersFor(
            facts("platform.tenant.read", "platform.tenant.configure"), roster(reads));

        assertThat(members).isEmpty();
        assertThat(reads.get()).as("the roster is not read for a call that may not see it").isZero();
    }

    @Test
    void the_summary_is_the_roster_for_facts_with_platform_member_read() {
        AtomicInteger reads = new AtomicInteger();
        List<MemberSummary> members = AdminOverviewResource.membersFor(
            facts("platform.tenant.read", "platform.member.read"), roster(reads));

        assertThat(members).containsExactly(ALICE);
        assertThat(reads.get()).isEqualTo(1);
    }

    @Test
    void the_role_label_follows_platform_tenant_read() {
        assertThat(SessionResource.callerRole(Optional.of(facts("platform.tenant.read")))).isEqualTo("admin");
        assertThat(SessionResource.callerRole(Optional.of(facts("platform.tag.read")))).isEqualTo("member");
        assertThat(SessionResource.callerRole(Optional.of(facts()))).isEqualTo("member");
        assertThat(SessionResource.callerRole(Optional.empty())).isEqualTo("member");
    }

    private static Supplier<List<MemberSummary>> roster(AtomicInteger reads) {
        return () -> {
            reads.incrementAndGet();
            return List.of(ALICE);
        };
    }

    private static CallFacts facts(String... permissions) {
        return new CallFacts("sub-caller", Optional.empty(), Set.of(), Set.of(permissions), Set.of(),
            UUID.fromString("00000000-0000-0000-0000-000000000001"), "kumbuka-admin",
            new AuthenticationContext("", "", Instant.EPOCH));
    }
}
