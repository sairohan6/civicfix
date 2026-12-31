package com.civicfix.identity.data;

import com.civicfix.identity.domain.AppUser;
import com.civicfix.identity.domain.Role;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    /** Matches the expression in the unique index ux_user_email, so the index is used. */
    @Query("select u from AppUser u where lower(u.email) = lower(:email)")
    Optional<AppUser> findByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from AppUser u where u.id = :id")
    Optional<AppUser> findForUpdate(long id);

    @Query("""
            select u from AppUser u
            where u.role <> com.civicfix.identity.domain.Role.CITIZEN and u.departmentId = :departmentId
            order by u.fullName, u.id
            """)
    List<AppUser> findStaff(long departmentId);

    /** Disabled citizens are included, because otherwise nobody could find them to enable them again. */
    @Query("""
            select u from AppUser u
            where u.role <> com.civicfix.identity.domain.Role.CITIZEN or not u.enabled
            order by u.fullName, u.id
            """)
    List<AppUser> findAllStaffAndDisabled();

    boolean existsByIdAndEnabledTrueAndSessionVersion(long id, int sessionVersion);

    List<AppUser> findByRoleAndDepartmentIdAndEnabledTrueOrderByFullName(
            Role role, Long departmentId);

    @Query("""
            select u.id from AppUser u
            where u.role = :role and u.enabled and (:departmentId is null or u.departmentId = :departmentId)
            """)
    List<Long> findEnabledIds(Role role, Long departmentId);

    boolean existsByRole(Role role);

    /** One statement, so the check and the change cannot be separated. */
    @Modifying(clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            update app_user set role = 'SUPER_ADMIN', department_id = null
            where lower(email) = lower(:email) and enabled
              and not exists (select 1 from app_user where role = 'SUPER_ADMIN')
            """)
    int promoteFirstSuperAdmin(String email);
}
