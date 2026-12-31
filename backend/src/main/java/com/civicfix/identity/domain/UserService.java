package com.civicfix.identity.domain;

import com.civicfix.common.security.AccountCheck;
import com.civicfix.identity.data.AppUserRepository;
import com.civicfix.identity.data.RefreshTokenRepository;
import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Who a user is right now, according to the database. A token can be 15 minutes out of date. */
@Service
public class UserService implements AccountCheck {

    private final AppUserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final Clock clock;

    UserService(AppUserRepository users, RefreshTokenRepository refreshTokens, Clock clock) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.clock = clock;
    }

    @Override
    public boolean isCurrent(long userId, long sessionVersion) {
        return users.existsByIdAndEnabledTrueAndSessionVersion(userId, Math.toIntExact(sessionVersion));
    }

    @Transactional
    public AppUser rename(long userId, String fullName) {
        AppUser user = users.findForUpdate(userId).orElseThrow();
        user.rename(fullName.strip());
        return user;
    }

    /** Disabling signs the person out everywhere. The caller has checked who may do this. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void setEnabled(AppUser user, boolean enabled) {
        user.setEnabled(enabled);
        if (!enabled) {
            users.flush(); // The next statement empties Hibernate's memory.
            refreshTokens.revokeAllForUser(user.getId(), clock.instant());
        }
    }

    public Admin requireAdmin(long userId) {
        return findAdmin(userId).orElseThrow(() -> new AccessDeniedException("Not an admin"));
    }

    public Optional<Admin> findAdmin(long userId) {
        return users.findById(userId)
                .filter(AppUser::isEnabled)
                .filter(u -> u.getRole() == Role.DEPT_ADMIN || u.getRole() == Role.SUPER_ADMIN)
                .map(u -> new Admin(u.getId(), u.getDepartmentId()));
    }

    public void requireWorker(long userId) {
        users.findById(userId).filter(u -> u.isEnabled() && u.getRole() == Role.WORKER)
                .orElseThrow(() -> new AccessDeniedException("Not a worker"));
    }

    public Set<Long> citizensAmong(Collection<Long> ids) {
        return users.findAllById(ids).stream()
                .filter(u -> u.isEnabled() && u.getRole() == Role.CITIZEN)
                .map(AppUser::getId).collect(Collectors.toSet());
    }

    /**
     * Who looks after a department. If it has no admin yet, the super admins do, so that nothing goes
     * unnoticed.
     */
    public List<Long> adminIds(long departmentId) {
        List<Long> admins = users.findEnabledIds(Role.DEPT_ADMIN, departmentId);
        return admins.isEmpty() ? superAdminIds() : admins;
    }

    public List<Long> superAdminIds() {
        return users.findEnabledIds(Role.SUPER_ADMIN, null);
    }

    /** Without a department: the staff of all of them, and every disabled account. */
    public List<AppUser> staff(Long departmentId) {
        return departmentId == null ? users.findAllStaffAndDisabled() : users.findStaff(departmentId);
    }

    public List<AppUser> enabledWorkers(long departmentId) {
        return users.findByRoleAndDepartmentIdAndEnabledTrueOrderByFullName(
                Role.WORKER, departmentId);
    }

    public List<AppUser> byIds(Collection<Long> ids) {
        return users.findAllById(ids);
    }

    /** Holds the row, so a person cannot get a task while their role is being changed, or the reverse. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<AppUser> lock(long userId) {
        return users.findForUpdate(userId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<AppUser> lockByEmail(String email) {
        return users.findByEmail(email.strip()).map(AppUser::getId).flatMap(users::findForUpdate);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void changeRole(AppUser user, Role role, Long departmentId) {
        user.changeRole(role, departmentId);
    }
}
