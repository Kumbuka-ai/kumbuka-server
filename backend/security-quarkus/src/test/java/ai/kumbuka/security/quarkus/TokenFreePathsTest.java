// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.security.quarkus;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The declared list: health and metrics and what lies below them, the paths a
 * service declares and what lies below them, and nothing else.
 */
class TokenFreePathsTest {

    private static final TokenFreePaths NOTHING_DECLARED = TokenFreePaths.declaring(List.of());

    @Test
    void health_and_metrics_and_their_sub_paths_are_on_the_list() {
        assertThat(NOTHING_DECLARED.admits("/q/health")).isTrue();
        assertThat(NOTHING_DECLARED.admits("/q/health/live")).isTrue();
        assertThat(NOTHING_DECLARED.admits("/q/health/ready")).isTrue();
        assertThat(NOTHING_DECLARED.admits("/q/metrics")).isTrue();
        assertThat(NOTHING_DECLARED.admits("/q/metrics/json")).isTrue();
    }

    @Test
    void every_other_path_is_not() {
        assertThat(NOTHING_DECLARED.admits("/q/healthz")).isFalse();
        assertThat(NOTHING_DECLARED.admits("/q/metricsx")).isFalse();
        assertThat(NOTHING_DECLARED.admits("/q/openapi")).isFalse();
        assertThat(NOTHING_DECLARED.admits("/api/declaration")).isFalse();
        assertThat(NOTHING_DECLARED.admits("/health")).isFalse();
        assertThat(NOTHING_DECLARED.admits("/")).isFalse();
        assertThat(NOTHING_DECLARED.admits("")).isFalse();
        assertThat(NOTHING_DECLARED.admits(null)).isFalse();
    }

    @Test
    void a_service_that_declares_nothing_has_exactly_the_fixed_entries() {
        assertThat(NOTHING_DECLARED.entries()).containsExactly("/q/health", "/q/metrics");
    }

    @Test
    void a_declared_path_and_what_lies_below_it_are_on_the_list_and_its_neighbours_are_not() {
        TokenFreePaths paths = TokenFreePaths.declaring(List.of("/api/version", "/api/internal/erase-subject"));

        assertThat(paths.entries())
                .containsExactly("/q/health", "/q/metrics", "/api/version", "/api/internal/erase-subject");
        assertThat(paths.admits("/api/version")).isTrue();
        assertThat(paths.admits("/api/version/detail")).isTrue();
        assertThat(paths.admits("/api/internal/erase-subject")).isTrue();
        assertThat(paths.admits("/api/version2")).isFalse();
        assertThat(paths.admits("/api/versions")).isFalse();
        assertThat(paths.admits("/api/internal/purge-tenant")).isFalse();
        assertThat(paths.admits("/api")).isFalse();
        assertThat(paths.admits("/q/health")).isTrue();
    }

    @Test
    void a_declared_path_without_a_leading_slash_is_refused() {
        assertThatThrownBy(() -> TokenFreePaths.declaring(List.of("api/version")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("kumbuka.security.token-free-paths")
                .hasMessageContaining("'api/version'")
                .hasMessageContaining("does not begin with /");
    }

    @Test
    void a_declared_path_with_a_pattern_is_refused() {
        assertThatThrownBy(() -> TokenFreePaths.declaring(List.of("/api/*")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("'/api/*'")
                .hasMessageContaining("carries a pattern");
        assertThatThrownBy(() -> TokenFreePaths.declaring(List.of("/api/versio?")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("'/api/versio?'")
                .hasMessageContaining("carries a pattern");
    }

    @Test
    void the_root_declared_as_a_path_is_refused() {
        assertThatThrownBy(() -> TokenFreePaths.declaring(List.of("/api/version", "/")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("'/'")
                .hasMessageContaining("is the root");
    }
}
