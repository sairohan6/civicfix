package com.civicfix.issue.domain;

/** What the priority score is made of, with the most points each part can give. They add up to 100. */
public enum PrioritySignal {
    SEVERITY(35),
    SAFETY(25),
    REPORTERS(20),
    AGE(20);

    private final int weight;

    PrioritySignal(int weight) {
        this.weight = weight;
    }

    public int weight() {
        return weight;
    }
}
