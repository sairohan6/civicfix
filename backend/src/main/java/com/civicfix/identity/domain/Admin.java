package com.civicfix.identity.domain;

/** Someone who may manage issues. No department means every department: a super admin. */
public record Admin(long id, Long departmentId) {

    public boolean isSuper() {
        return departmentId == null;
    }

    public boolean manages(long department) {
        return isSuper() || departmentId == department;
    }
}
