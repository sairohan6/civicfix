package com.civicfix.workforce.domain;

import com.civicfix.common.errors.InvalidFieldException;
import com.civicfix.common.errors.NotFoundException;
import com.civicfix.identity.domain.UserService;
import com.civicfix.issue.domain.Category;
import com.civicfix.issue.domain.CategoryRules;
import com.civicfix.issue.domain.IssueService;
import com.civicfix.workforce.data.DepartmentRepository;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Departments and categories. Only super admins change them. Nothing is deleted, because issues use them. */
@Service
public class CatalogService {

    private static final String NAME_TAKEN = "This name is already used.";

    private final UserService users;
    private final DepartmentRepository departments;
    private final IssueService issues;

    CatalogService(UserService users, DepartmentRepository departments, IssueService issues) {
        this.users = users;
        this.departments = departments;
        this.issues = issues;
    }

    @Transactional
    public Department addDepartment(long adminId, String name) {
        requireSuper(adminId);
        return save(new Department(), name);
    }

    @Transactional
    public Department renameDepartment(long adminId, long id, String name) {
        requireSuper(adminId);
        return save(departments.findById(id).orElseThrow(() -> new NotFoundException("Department not found.")), name);
    }

    private Department save(Department department, String name) {
        String clean = name.strip();
        departments.findByNameIgnoreCase(clean).filter(other -> !other.getId().equals(department.getId()))
                .ifPresent(other -> {
                    throw new InvalidFieldException("name", NAME_TAKEN);
                });
        department.rename(clean);
        try {
            return departments.saveAndFlush(department);
        } catch (DataIntegrityViolationException e) {
            throw new InvalidFieldException("name", NAME_TAKEN); // Two admins at the same moment.
        }
    }

    public List<Category> categories(long adminId) {
        requireSuper(adminId);
        return issues.categories();
    }

    /** @param id null for a new category */
    @Transactional
    public Category saveCategory(long adminId, Long id, CategoryRules rules) {
        requireSuper(adminId);
        if (!departments.existsById(rules.departmentId())) {
            throw new InvalidFieldException("departmentId", "Choose a department.");
        }
        try {
            return issues.saveCategory(id, rules);
        } catch (DataIntegrityViolationException e) {
            throw new InvalidFieldException("name", NAME_TAKEN);
        }
    }

    private void requireSuper(long adminId) {
        if (!users.requireAdmin(adminId).isSuper()) {
            throw new AccessDeniedException("Only a super admin changes departments and categories");
        }
    }
}
