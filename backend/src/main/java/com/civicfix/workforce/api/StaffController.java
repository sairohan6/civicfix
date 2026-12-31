package com.civicfix.workforce.api;

import com.civicfix.common.security.CurrentUser;
import com.civicfix.identity.domain.Role;
import com.civicfix.workforce.domain.StaffMember;
import com.civicfix.workforce.domain.StaffService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
class StaffController {

    record DepartmentResponse(long id, String name) {}

    record RoleRequest(
            @NotBlank(message = "Enter the person's email.") String email,
            @NotNull(message = "Choose a role.") Role role,
            Long departmentId) {}

    record EnabledRequest(
            @NotBlank(message = "Enter the person's email.") String email,
            @NotNull Boolean enabled) {}

    private final StaffService staff;

    StaffController(StaffService staff) {
        this.staff = staff;
    }

    @GetMapping("/departments")
    List<DepartmentResponse> departments(@AuthenticationPrincipal Jwt jwt) {
        return staff.departments(CurrentUser.id(jwt)).stream()
                .map(d -> new DepartmentResponse(d.getId(), d.getName())).toList();
    }

    @GetMapping("/users")
    List<StaffMember> staff(@AuthenticationPrincipal Jwt jwt) {
        return staff.staff(CurrentUser.id(jwt));
    }

    @PostMapping("/users/enabled")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void setEnabled(@Valid @RequestBody EnabledRequest request, @AuthenticationPrincipal Jwt jwt) {
        staff.setEnabled(CurrentUser.id(jwt), request.email(), request.enabled());
    }

    @PostMapping("/users/role")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void setRole(@Valid @RequestBody RoleRequest request, @AuthenticationPrincipal Jwt jwt) {
        staff.setRole(CurrentUser.id(jwt), request.email(), request.role(), request.departmentId());
    }
}
