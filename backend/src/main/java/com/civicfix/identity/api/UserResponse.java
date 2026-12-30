package com.civicfix.identity.api;

import com.civicfix.identity.domain.AppUser;
import com.civicfix.identity.domain.Role;

record UserResponse(Long id, String email, String fullName, Role role, Long departmentId) {

    static UserResponse from(AppUser user) {
        return new UserResponse(
                user.getId(), user.getEmail(), user.getFullName(), user.getRole(), user.getDepartmentId());
    }
}
