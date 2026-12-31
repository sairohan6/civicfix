package com.civicfix.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "app_user")
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @Column(nullable = false)
    private String fullName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    private Long departmentId;

    @Column(nullable = false)
    private boolean available = true;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected AppUser() {}

    /** Self-registration can only ever produce a citizen, so there is no role parameter. */
    public static AppUser citizen(String email, String passwordHash, String fullName, Instant createdAt) {
        AppUser user = new AppUser();
        user.email = email;
        user.passwordHash = passwordHash;
        user.fullName = fullName;
        user.role = Role.CITIZEN;
        user.createdAt = createdAt;
        return user;
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getFullName() {
        return fullName;
    }

    public Role getRole() {
        return role;
    }

    public Long getDepartmentId() {
        return departmentId;
    }

    public boolean isAvailable() {
        return available;
    }

    /** Only through {@link UserService}. The table checks that staff have a department and others do not. */
    void changeRole(Role role, Long departmentId) {
        this.role = role;
        this.departmentId = departmentId;
    }

    public boolean isEnabled() {
        return enabled;
    }
}
