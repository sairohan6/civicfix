package com.civicfix.issue.api;

import com.civicfix.issue.domain.IssueService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/categories")
class CategoryController {

    record CategoryResponse(long id, String name) {}

    private final IssueService issues;

    CategoryController(IssueService issues) {
        this.issues = issues;
    }

    @GetMapping
    List<CategoryResponse> list() {
        return issues.categories().stream().map(c -> new CategoryResponse(c.getId(), c.getName())).toList();
    }
}
