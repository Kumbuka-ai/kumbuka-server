// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.domain;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.TenantId;
import org.hibernate.type.SqlTypes;
import ai.kumbuka.tenancy.StringUuidConverter;
import jakarta.persistence.Convert;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Mirror of a Keycloak user. The Keycloak `sub` claim is the authoritative
 * identifier; this row caches email, display name, role, status, and the
 * last sign-in timestamp for fast lookups.
 */
@Entity
@Table(name = "user_account")
public class UserAccount extends PanacheEntityBase {

    public enum Role {
        MEMBER("member"),
        ADMIN("admin");

        private final String dbValue;

        Role(String dbValue) { this.dbValue = dbValue; }

        public String dbValue() { return dbValue; }

        public static Role fromDb(String value) {
            return switch (value) {
                case "member" -> MEMBER;
                case "admin"  -> ADMIN;
                default -> throw new IllegalArgumentException("unknown role: " + value);
            };
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    public UUID id;

    /** Tenant axis — auto-populated by Hibernate's discriminator multi-tenancy. */
    @Convert(converter = StringUuidConverter.class)
    @TenantId
    @Column(name = "tenant_id", nullable = false)
    public String tenantId;

    /** Keycloak `sub` claim. */
    @Column(nullable = false)
    public String subject;

    @Column(nullable = false)
    public String email;

    /** Editable in-app; mirrored to Keycloak (firstName + lastName). */
    @Column(name = "display_name")
    public String displayName;

    @Column(nullable = false)
    public String role;

    @Column(nullable = false)
    @Convert(converter = UserStatus.JpaConverter.class)
    public UserStatus status;

    /**
     * mute write-state. When true, shared-scope writes are suspended
     * (console); all reads are unaffected. Admin-set,
     * reversible; orthogonal to role and status.
     */
    @Column(nullable = false)
    public Boolean muted = false;

    /**
     * The member's console UI language preference (e.g. {@code en}, {@code de}).
     * Server-side so the choice follows the member across devices; {@code null}
     * = unset (the console falls back to a cookie / the default).
     */
    @Column(name = "locale")
    public String locale;

    /**
     * onboarding-wizard state, per-user (keyed by KC sub). {@code
     * onboardingDismissed} once the owner ticks "don't show again" OR completes
     * the wizard (both reach the dismissed state); {@code onboardingLastStep} is
     * the resume point while still pending. Server-side so the dialog stays
     * dismissed across logins/devices. V15; defaults =
     * not-yet-dismissed, step 0.
     */
    @Column(name = "onboarding_dismissed", nullable = false)
    public Boolean onboardingDismissed = false;

    @Column(name = "onboarding_last_step", nullable = false)
    public Short onboardingLastStep = 0;

    /**
     * Per-user UI presentation settings — one typed jsonb field, see the
     * boundary note on {@link UiSettings} (presentation state ONLY, never
     * anything that would reveal how a user works). NOT NULL in the schema
     * (empty object default). PATCHed field-wise via {@code UiSettings.merge},
     * never replaced whole, so two surfaces saving concurrently cannot erase
     * each other. Adding a UI switch is a field on the type, not a migration.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "settings", nullable = false)
    public UiSettings settings = new UiSettings();

    @Column(name = "last_seen_at")
    public Instant lastSeenAt;

    // `first_mcp_connected_at` (V17) is deliberately unmapped here. The column
    // stays in the chain — no migration changes in this cut — but the only
    // writer was the bearer adapter, which left with the memory engine. Mapping
    // a column nothing writes would advertise a first-connection stamp this
    // service cannot produce. Whichever participant owns the connection funnel
    // next owns the column with it.

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    public Instant createdAt;

    public Role getRole() { return Role.fromDb(role); }

    public void setRole(Role r) { this.role = r.dbValue(); }
}
