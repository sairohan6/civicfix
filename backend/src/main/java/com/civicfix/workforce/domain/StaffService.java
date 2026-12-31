package com.civicfix.workforce.domain;

import com.civicfix.common.errors.ConflictException;
import com.civicfix.common.errors.InvalidFieldException;
import com.civicfix.identity.domain.Admin;
import com.civicfix.identity.domain.AppUser;
import com.civicfix.identity.domain.Role;
import com.civicfix.identity.domain.UserService;
import com.civicfix.workforce.data.AssignmentRepository;
import com.civicfix.workforce.data.AssignmentRepository.TaskCount;
import com.civicfix.workforce.data.DepartmentRepository;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Departments, and who works in them. */
@Service
public class StaffService {

    private final UserService users;
    private final DepartmentRepository departments;
    private final AssignmentRepository assignments;

    StaffService(UserService users, DepartmentRepository departments, AssignmentRepository assignments) {
        this.users = users;
        this.departments = departments;
        this.assignments = assignments;
    }

    public List<Department> departments(long adminId) {
        users.requireAdmin(adminId);
        return departments.findAll(Sort.by("name"));
    }

    public String departmentName(long id) {
        return departments.findById(id).map(Department::getName)
                .orElseThrow(() -> new InvalidFieldException("departmentId", "Choose a department."));
    }

    /**
     * For super admins only. It works at once and keeps everything the person did. A disabled worker's
     * tasks stay in the list until an admin gives them to someone else.
     */
    @Transactional
    public void setEnabled(long adminId, String email, boolean enabled) {
        if (!users.requireAdmin(adminId).isSuper()) {
            throw new AccessDeniedException("Only a super admin disables accounts");
        }
        AppUser user = users.lockByEmail(email)
                .orElseThrow(() -> new InvalidFieldException("email", "No account uses this email."));
        if (user.getRole() == Role.SUPER_ADMIN) {
            throw new AccessDeniedException("Nobody disables a super admin here, themselves included");
        }
        users.setEnabled(user, enabled);
    }

    /** A department admin sees their own department, a super admin everyone who is not a citizen. */
    public List<StaffMember> staff(long adminId) {
        return describe(users.staff(users.requireAdmin(adminId).departmentId()));
    }

    public List<StaffMember> enabledWorkers(long departmentId) {
        return describe(users.enabledWorkers(departmentId));
    }

    /**
     * Gives an existing account a role. People are named by email, so an admin never browses citizens.
     * Nobody can make a super admin or change one here, themselves included.
     */
    @Transactional
    public void setRole(long adminId, String email, Role role, Long departmentId) {
        Admin admin = users.requireAdmin(adminId);
        boolean needsDepartment = role == Role.WORKER || role == Role.DEPT_ADMIN;
        if (needsDepartment && (departmentId == null || !departments.existsById(departmentId))) {
            throw new InvalidFieldException("departmentId", "Choose a department.");
        }
        Long newDepartment = needsDepartment ? departmentId : null;
        if (role == Role.SUPER_ADMIN || !admin.isSuper() && (role == Role.DEPT_ADMIN
                || role == Role.WORKER && !admin.manages(newDepartment))) {
            throw new AccessDeniedException("This admin cannot give this role");
        }

        AppUser user = users.lockByEmail(email).orElseThrow(() -> new InvalidFieldException(
                "email", "No account uses this email. Ask the person to register first."));
        boolean ownWorker = user.getRole() == Role.WORKER && admin.manages(user.getDepartmentId());
        if (user.getRole() == Role.SUPER_ADMIN
                || !admin.isSuper() && user.getRole() != Role.CITIZEN && !ownWorker) {
            throw new AccessDeniedException("This admin cannot change this person");
        }
        if (user.getRole() == role && Objects.equals(user.getDepartmentId(), newDepartment)) {
            return;
        }
        if (assignments.existsByWorkerIdAndEndedAtIsNull(user.getId())) {
            throw new ConflictException("This worker still has tasks. Give those to someone else first.");
        }
        users.changeRole(user, role, newDepartment);
    }

    private List<StaffMember> describe(List<AppUser> people) {
        Map<Long, Long> tasks = assignments.countActive(people.stream().map(AppUser::getId).toList()).stream()
                .collect(Collectors.toMap(TaskCount::getWorkerId, TaskCount::getTasks));
        return people.stream()
                .map(u -> new StaffMember(u.getId(), u.getFullName(), u.getEmail(), u.getRole(),
                        u.getDepartmentId(), u.isEnabled(), tasks.getOrDefault(u.getId(), 0L)))
                .toList();
    }
}
