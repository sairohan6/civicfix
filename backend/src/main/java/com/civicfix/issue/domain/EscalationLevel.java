package com.civicfix.issue.domain;

public enum EscalationLevel {
    DEPARTMENT_ADMIN(1),
    SUPER_ADMIN(2);

    private final int number;

    EscalationLevel(int number) {
        this.number = number;
    }

    public int number() {
        return number;
    }
}
