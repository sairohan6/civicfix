package com.civicfix.workforce.api;

import com.civicfix.common.security.CurrentUser;
import com.civicfix.common.validation.TextLength;
import com.civicfix.issue.domain.Category;
import com.civicfix.issue.domain.CategoryRules;
import com.civicfix.workforce.domain.CatalogService;
import com.civicfix.workforce.domain.Department;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
class CatalogController {

    record DepartmentRequest(
            @NotNull(message = "Enter a name.")
            @TextLength(min = 2, max = 60, message = "Use 2 to 60 characters.") String name) {}

    record DepartmentResponse(long id, String name) {

        static DepartmentResponse from(Department d) {
            return new DepartmentResponse(d.getId(), d.getName());
        }
    }

    record CategoryRequest(
            @NotNull(message = "Enter a name.")
            @TextLength(min = 2, max = 60, message = "Use 2 to 60 characters.") String name,
            @NotNull(message = "Choose a department.") Long departmentId,
            @NotNull(message = "Enter a distance.") @Min(value = 5, message = "Use 5 to 500 metres.")
            @Max(value = 500, message = "Use 5 to 500 metres.") Integer duplicateRadiusM,
            @NotNull(message = "Enter the hours.") @Min(value = 1, message = "Use 1 to 8760 hours.")
            @Max(value = 8760, message = "Use 1 to 8760 hours.") Integer slaHours,
            @NotNull(message = "Choose how dangerous it is.") @DecimalMin(value = "0", message = "Use 0 to 1.")
            @DecimalMax(value = "1", message = "Use 0 to 1.")
            @Digits(integer = 1, fraction = 2, message = "Use at most two decimals.") BigDecimal safetyWeight) {

        CategoryRules toRules() {
            return new CategoryRules(name.strip(), departmentId, duplicateRadiusM, slaHours, safetyWeight);
        }
    }

    record CategoryResponse(
            long id, String name, long departmentId, int duplicateRadiusM, int slaHours, BigDecimal safetyWeight) {

        static CategoryResponse from(Category c) {
            CategoryRules r = c.rules();
            return new CategoryResponse(
                    c.getId(), r.name(), r.departmentId(), r.duplicateRadiusM(), r.slaHours(), r.safetyWeight());
        }
    }

    private final CatalogService catalog;

    CatalogController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @PostMapping("/departments")
    @ResponseStatus(HttpStatus.CREATED)
    DepartmentResponse addDepartment(@Valid @RequestBody DepartmentRequest r, @AuthenticationPrincipal Jwt jwt) {
        return DepartmentResponse.from(catalog.addDepartment(CurrentUser.id(jwt), r.name()));
    }

    @PutMapping("/departments/{id}")
    DepartmentResponse renameDepartment(
            @PathVariable long id, @Valid @RequestBody DepartmentRequest r, @AuthenticationPrincipal Jwt jwt) {
        return DepartmentResponse.from(catalog.renameDepartment(CurrentUser.id(jwt), id, r.name()));
    }

    @GetMapping("/categories")
    List<CategoryResponse> categories(@AuthenticationPrincipal Jwt jwt) {
        return catalog.categories(CurrentUser.id(jwt)).stream().map(CategoryResponse::from).toList();
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    CategoryResponse addCategory(@Valid @RequestBody CategoryRequest r, @AuthenticationPrincipal Jwt jwt) {
        return CategoryResponse.from(catalog.saveCategory(CurrentUser.id(jwt), null, r.toRules()));
    }

    @PutMapping("/categories/{id}")
    CategoryResponse changeCategory(
            @PathVariable long id, @Valid @RequestBody CategoryRequest r, @AuthenticationPrincipal Jwt jwt) {
        return CategoryResponse.from(catalog.saveCategory(CurrentUser.id(jwt), id, r.toRules()));
    }
}
