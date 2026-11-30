// Copyright (c) 2026 JBAConsult - Architekturberatung Johannes Bayer-Albert
// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of Kumbuka and is licensed under the GNU Affero
// General Public License v3.0 only. See the LICENSE file in the
// repository root for the full licence text.

package ai.kumbuka.admin;

/**
 * The permissions of this service, as the platform's permission catalogue
 * names them. Constants, because a declaration on a method takes a constant.
 * Which role grants which is {@code auth.SystemRoles}; which method declares
 * which is held by {@code FacadeConformanceTest}.
 */
public final class PlatformPermission {

    public static final String TAG_READ = "platform.tag.read";
    public static final String TAG_DECLARE = "platform.tag.declare";
    public static final String TAG_WITHDRAW = "platform.tag.withdraw";
    public static final String TENANT_READ = "platform.tenant.read";
    public static final String TENANT_CONFIGURE = "platform.tenant.configure";
    public static final String SCOPE_CREATE = "platform.scope.create";
    public static final String SCOPE_UPDATE = "platform.scope.update";
    public static final String SCOPE_DELETE = "platform.scope.delete";
    public static final String MEMBER_READ = "platform.member.read";
    public static final String MEMBER_ADMIT = "platform.member.admit";
    public static final String MEMBER_END = "platform.member.end";
    public static final String GROUP_READ = "platform.group.read";
    public static final String GROUP_UPDATE = "platform.group.update";
    public static final String ROLE_READ = "platform.role.read";
    public static final String ROLE_DEFINE = "platform.role.define";
    public static final String ASSIGNMENT_READ = "platform.assignment.read";
    public static final String ASSIGNMENT_UPDATE = "platform.assignment.update";
    public static final String IDENTITY_READ = "platform.identity.read";
    public static final String IDENTITY_SUSPEND = "platform.identity.suspend";
    public static final String DIRECTORY_SYNC = "platform.directory.sync";

    /** What a declaration of a method that addresses the tenant writes after its permission. */
    static final String AT_TENANT = ":tenant";

    private PlatformPermission() {
    }
}
