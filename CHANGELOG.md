<!--
Copyright (c) 2026-2027 JBAConsult - Architekturberatung Johannes Bayer-Albert
SPDX-License-Identifier: AGPL-3.0-only
This file is part of Kumbuka and is licensed under the GNU Affero
General Public License v3.0 only. See the LICENSE file in the
repository root for the full licence text.
-->

# Changelog

What changes for an operator, a caller or a user of kumbuka-server, per release: one
section `## X.Y.Z` per version, newest first, in plain language.

Before the tag, the pull request that prepares the release drafts the section
with `scripts/changelog/generate.sh --kind public` of Kumbuka-ai/workflows from
the titles of the merged pull requests and rewrites the draft for its readers.
The release workflow refuses a tag without its section, and the section becomes
the text of the GitHub release. Releases before the first section below are
not listed here; where one has a GitHub release, that describes it.

## 0.14.2

- The server now runs on Quarkus platform 3.33.5.1 (previously 3.33.4). The
  platform brings fixed versions of two transitive dependencies with known
  vulnerabilities: brotli4j 1.24.0 and its native library native-linux-x86_64
  1.24.0, replacing 1.23.0 (GHSA-x524-jrqf-vwq6, critical, fixed in 1.24.0),
  and parsson 1.1.9, replacing 1.1.7 (CVE-2026-9563, high, fixed in 1.1.8).
- From this version on, the text of each GitHub release is taken from its
  section in this file, and a release tag without its section is refused.
