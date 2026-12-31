package com.civicfix.workforce.domain;

import com.civicfix.identity.domain.Role;

public record StaffMember(long id, String fullName, String email, Role role, Long departmentId, boolean enabled, long activeTasks) {}
