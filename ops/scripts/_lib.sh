#!/usr/bin/env bash
# Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
# SPDX-License-Identifier: AGPL-3.0-only
# This file is part of Kumbuka and is licensed under the GNU Affero
# General Public License v3.0 only. See the LICENSE file in the
# repository root for the full licence text.

# ---------------------------------------------------------------------------
# Shared helpers for the kumbuka deploy scripts. Sourced, not executed.
# AGPL-3.0.
# ---------------------------------------------------------------------------
set -euo pipefail

DEPLOY_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENVFILE="$DEPLOY_DIR/.env"
BACKUP_DIR="${KUMBUKA_BACKUP_DIR:-$HOME/kumbuka/backups}"
COMPOSE=(docker compose -f "$DEPLOY_DIR/compose.prod.yml")

log() { printf '%s %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$*"; }
die() { log "ERROR: $*"; exit 1; }

load_env() {
  [[ -f "$ENVFILE" ]] || die "missing $ENVFILE"
  # Parse .env as KEY=VALUE WITHOUT shell-sourcing it. Values may contain shell
  # metacharacters (e.g. the MCP url template's literal <alias>), which `. .env`
  # tries to EXECUTE -- the historical `alias: No such file or directory` crash
  # that silently broke the scheduled backups. export "$key=$val" sets the value
  # verbatim (the <,>,&,? are inert inside the quoted assignment argument).
  local line key val
  while IFS= read -r line || [[ -n "$line" ]]; do
    line="${line%$'\r'}"
    case "$line" in ''|\#*) continue;; *) ;; esac
    case "$line" in *=*) ;; *) continue;; esac
    key="${line%%=*}"
    val="${line#*=}"
    case "$key" in [A-Za-z_][A-Za-z0-9_]*) ;; *) continue;; esac
    export "$key=$val"
  done < "$ENVFILE"
}

# set_env KEY VALUE — update KEY in .env in place (or append).
set_env() {
  local k="$1" v="$2"
  if grep -qE "^${k}=" "$ENVFILE"; then
    # '|' delimiter; values are versions/hex — no '|' inside.
    sed -i -E "s|^${k}=.*|${k}=${v}|" "$ENVFILE"
  else
    printf '%s=%s\n' "$k" "$v" >> "$ENVFILE"
  fi
}

ghcr_login() {
  [[ -f "$GHCR_PAT_FILE" ]] || die "missing GHCR PAT at $GHCR_PAT_FILE"
  log "docker login ghcr.io as $GHCR_USERNAME"
  docker login ghcr.io -u "$GHCR_USERNAME" --password-stdin < "$GHCR_PAT_FILE" >/dev/null \
    || die "ghcr login failed"
}

# True if the kumbuka stack's postgres is already running.
postgres_running() {
  "${COMPOSE[@]}" ps --status running --services 2>/dev/null | grep -qx kumbuka-postgres
}

# dump_db DBNAME OUTFILE — custom-format (-Fc) archive, pg_restore --list-able.
# Dumps as the Postgres SUPERUSER: the kumbuka schema uses FORCE ROW LEVEL
# SECURITY (tenant isolation), so a dump as the table-owning app user is blocked by
# the RLS policy. Superusers bypass RLS, so this captures every row.
dump_db() {
  local db="$1" out="$2"
  "${COMPOSE[@]}" exec -T kumbuka-postgres pg_dump -U "$POSTGRES_USER" -Fc "$db" > "$out" \
    || die "pg_dump of $db failed"
  [[ -s "$out" ]] || die "pg_dump of $db produced an empty file"
}

# Wait until all kumbuka services with a healthcheck report healthy.
wait_containers_healthy() {
  local timeout="${1:-180}" svc cid st deadline
  deadline=$((SECONDS + timeout))
  log "waiting up to ${timeout}s for containers to become healthy"
  while :; do
    local all_ok=1
    for svc in kumbuka-postgres kumbuka-keycloak kumbuka-backend kumbuka-console; do
      cid="$("${COMPOSE[@]}" ps -q "$svc" 2>/dev/null || true)"
      if [[ -z "$cid" ]]; then all_ok=0; break; fi
      st="$(docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{else}}none{{end}}' "$cid" 2>/dev/null || echo missing)"
      if [[ "$st" != "healthy" ]]; then all_ok=0; break; fi
    done
    if [[ "$all_ok" = 1 ]]; then log "all containers healthy"; return 0; fi
    if [[ "$SECONDS" -ge "$deadline" ]]; then
      log "containers not healthy within ${timeout}s (last: $svc=$st)"
      "${COMPOSE[@]}" ps || true
      return 1
    fi
    sleep 3
  done
}

# One pass of the three public HTTPS healthchecks. Returns 0 only if all pass.
public_healthcheck_once() {
  curl -fsS -m 5 "https://${KUMBUKA_DOMAIN}/.well-known/oauth-protected-resource" 2>/dev/null \
    | grep -q authorization_servers || return 1
  curl -fsS -m 5 -o /dev/null "https://${CONSOLE_DOMAIN}/api/health" 2>/dev/null || return 1
  curl -fsS -m 5 -o /dev/null "https://${KC_HOSTNAME}/realms/kumbuka/.well-known/openid-configuration" 2>/dev/null || return 1
  return 0
}

# Loop the public healthcheck (spec: 60s timeout, 2s interval).
public_healthcheck() {
  local timeout="${1:-60}" deadline
  deadline=$((SECONDS + timeout))
  log "public healthcheck (<=${timeout}s): protected-resource@${KUMBUKA_DOMAIN}, /api/health@${CONSOLE_DOMAIN}, openid-config@${KC_HOSTNAME}"
  while :; do
    if public_healthcheck_once; then log "public healthcheck OK"; return 0; fi
    if [[ "$SECONDS" -ge "$deadline" ]]; then log "public healthcheck FAILED within ${timeout}s"; return 1; fi
    sleep 2
  done
}

# org_mapper_check — assert the kumbuka-admin client still emits the
# `organization` claim is sourced from KC-Organization
# MEMBERSHIP (not the former `tenant_alias` user attribute): the built-in
# `organization` client scope carries the `oidc-organization-membership-mapper`
# (multivalued), and that scope is a DEFAULT scope on kumbuka-admin so the claim
# flows without an explicit scope request. This is the exact config whose
# loss/tweak caused the 2026-06-13 incident: without it the
# RequestAwareTenantResolver rejects every console request as TOKEN_ORG_MISSING.
# Read-only: mints a client_credentials token with the kumbuka-backend service
# account (has view-clients) and inspects kumbuka-admin's default client scopes +
# that scope's protocol mappers via the Admin REST API. No writes.
org_mapper_check() {
  command -v jq >/dev/null 2>&1 || { log "org_mapper_check: jq not on PATH"; return 1; }
  local base="https://${KC_HOSTNAME}" realm="${KUMBUKA_REALM:-kumbuka}" tok cid sid n
  [[ -n "${KUMBUKA_BACKEND_CLIENT_SECRET:-}" ]] || { log "org_mapper_check: KUMBUKA_BACKEND_CLIENT_SECRET unset"; return 1; }
  tok="$(curl -fsS -m 10 -X POST "$base/realms/$realm/protocol/openid-connect/token" \
    -d grant_type=client_credentials -d client_id=kumbuka-backend \
    --data-urlencode "client_secret=$KUMBUKA_BACKEND_CLIENT_SECRET" 2>/dev/null \
    | jq -r '.access_token // empty')" || true
  [[ -n "$tok" ]] || { log "org_mapper_check: could not mint admin token"; return 1; }
  cid="$(curl -fsS -m 10 -H "Authorization: Bearer $tok" \
    "$base/admin/realms/$realm/clients?clientId=kumbuka-admin" 2>/dev/null | jq -r '.[0].id // empty')" || true
  [[ -n "$cid" ]] || { log "org_mapper_check: kumbuka-admin client not found"; return 1; }
  # 1) the `organization` scope must be a DEFAULT scope on kumbuka-admin
  #    (else the membership claim never reaches the token).
  sid="$(curl -fsS -m 10 -H "Authorization: Bearer $tok" \
    "$base/admin/realms/$realm/clients/$cid/default-client-scopes" 2>/dev/null \
    | jq -r '.[] | select(.name=="organization") | .id' | head -n1)" || true
  if [[ -z "$sid" ]]; then
    log "org_mapper_check FAILED -- 'organization' is not a DEFAULT client scope on kumbuka-admin; the membership-sourced 'organization' claim would not flow and tenant resolution would break (TOKEN_ORG_MISSING)."
    return 1
  fi
  # 2) that scope must carry the multivalued organization-membership mapper
  #    (multivalued=false serialises nothing — KC #34131 — so guard it).
  n="$(curl -fsS -m 10 -H "Authorization: Bearer $tok" \
    "$base/admin/realms/$realm/client-scopes/$sid/protocol-mappers/models" 2>/dev/null \
    | jq -r '[.[] | select(.protocolMapper=="oidc-organization-membership-mapper" and .config["claim.name"]=="organization" and .config["multivalued"]=="true")] | length')" || true
  if [[ "${n:-0}" -ge 1 ]]; then
    log "org_mapper_check OK -- kumbuka-admin emits 'organization' (default scope, from KC-Organization membership)"
    return 0
  fi
  log "org_mapper_check FAILED -- the 'organization' scope on kumbuka-admin is MISSING a multivalued oidc-organization-membership-mapper; tenant resolution would break (TOKEN_ORG_MISSING). See the realm template kumbuka-realm.json.tmpl."
  return 1
}

# oidc_issuer_check — assert the backend is validating tokens against the
# same issuer Keycloak is now minting. The realm's `frontendUrl`
# attribute (or any change to KC_HOSTNAME) flips the `iss` claim, but the
# backend cached the previous discovery at startup → silently rejects
# every fresh token until restart. Mint a fresh client_credentials token,
# decode the `iss` claim, compare to KUMBUKA_OIDC_ISSUER. Read-only.
oidc_issuer_check() {
  command -v jq >/dev/null 2>&1 || { log "oidc_issuer_check: jq not on PATH"; return 1; }
  local expected="${KUMBUKA_OIDC_ISSUER:-}"
  [[ -n "$expected" ]] || { log "oidc_issuer_check: KUMBUKA_OIDC_ISSUER unset — skipping"; return 0; }
  [[ -n "${KUMBUKA_BACKEND_CLIENT_SECRET:-}" ]] || { log "oidc_issuer_check: KUMBUKA_BACKEND_CLIENT_SECRET unset"; return 1; }
  local base="https://${KC_HOSTNAME}" realm="${KUMBUKA_REALM:-kumbuka}" tok iss b64
  tok="$(curl -fsS -m 10 -X POST "$base/realms/$realm/protocol/openid-connect/token" \
    -d grant_type=client_credentials -d client_id=kumbuka-backend \
    --data-urlencode "client_secret=$KUMBUKA_BACKEND_CLIENT_SECRET" 2>/dev/null \
    | jq -r '.access_token // empty')" || true
  [[ -n "$tok" ]] || { log "oidc_issuer_check: could not mint backend token"; return 1; }
  # JWT payload is the 2nd segment; base64url decode it. Pad to a multiple
  # of 4 so base64 -d doesn't choke; tr -_/+ handles the URL-safe alphabet.
  b64="$(printf '%s' "$tok" | cut -d. -f2 | tr '_-' '/+')"
  case $(( ${#b64} % 4 )) in
    2) b64="$b64==" ;;
    3) b64="$b64=" ;;
    *) ;;  # 0 or 1 — already aligned (1 is invalid base64 but base64 -d will surface it)
  esac
  iss="$(printf '%s' "$b64" | base64 -d 2>/dev/null | jq -r '.iss // empty')" || true
  [[ -n "$iss" ]] || { log "oidc_issuer_check: token had no iss claim"; return 1; }
  if [[ "$iss" == "$expected" ]]; then
    log "oidc_issuer_check OK -- token iss matches KUMBUKA_OIDC_ISSUER ($iss)"
    return 0
  fi
  log "oidc_issuer_check FAILED -- token iss=$iss but backend expects KUMBUKA_OIDC_ISSUER=$expected"
  log "  the realm's frontendUrl or KC_HOSTNAME changed; restart kumbuka-saas + ops-backend to refetch OIDC discovery"
  return 1
}
