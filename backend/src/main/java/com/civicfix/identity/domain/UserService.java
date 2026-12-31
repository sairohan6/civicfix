package com.civicfix.identity.domain;

import com.civicfix.identity.data.AppUserRepository;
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
public class UserService {

    private final AppUserRepository users;

    UserService(AppUserRepository users) {
        this.users = users;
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

    /** Without a department: the staff of all of them. */
    public List<AppUser> staff(Long departmentId) {
        return users.findStaff(departmentId);
    }

    public List<AppUser> availableWorkers(long departmentId) {
        return users.findByRoleAndDepartmentIdAndEnabledTrueAndAvailableTrueOrderByFullName(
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
