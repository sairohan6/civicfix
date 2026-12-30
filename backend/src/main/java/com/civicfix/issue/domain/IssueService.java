package com.civicfix.issue.domain;

import com.civicfix.issue.data.CategoryRepository;
import com.civicfix.issue.data.CivicIssueRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read side of the issue module. */
@Service
public class IssueService {

    private final CategoryRepository categories;
    private final CivicIssueRepository issues;

    IssueService(CategoryRepository categories, CivicIssueRepository issues) {
        this.categories = categories;
        this.issues = issues;
    }

    public List<Category> categories() {
        return categories.findAll(Sort.by("name"));
    }

    public boolean categoryExists(long id) {
        return categories.existsById(id);
    }

    @Transactional(readOnly = true)
    public Map<Long, IssueSummary> summaries(Collection<Long> ids) {
        return issues.findWithCategory(ids).stream()
                .map(i -> new IssueSummary(
                        i.getId(), i.getCategory().getName(), i.getStatus(), i.getClosureReason()))
                .collect(Collectors.toMap(IssueSummary::id, summary -> summary));
    }
}
