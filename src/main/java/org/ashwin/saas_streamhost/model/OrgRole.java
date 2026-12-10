package org.ashwin.saas_streamhost.model;

public enum OrgRole {
    OWNER,
    ADMIN,
    EDITOR,
    VIEWER;

    public boolean hasAtLeast(OrgRole required) {
        return this.ordinal() <= required.ordinal();
    }
}
