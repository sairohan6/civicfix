package com.civicfix.issue.domain;

import com.civicfix.issue.data.CategoryRepository;
import com.civicfix.issue.data.CivicIssueRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.locationtech.jts.geom.Point;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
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

    public List<OpenIssue> openNear(long categoryId, Point place) {
        return issues.findOpenNear(categoryId, place.getY(), place.getX()).stream()
                .map(r -> new OpenIssue(
                        r.getId(), r.getCategory(), r.getStatus(), r.getDistanceM(), r.getCreatedAt()))
                .toList();
    }

    /** True if the issue can take another report from this place. Holds its row until the transaction ends. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean lockForJoining(long issueId, long categoryId, Point place) {
        return issues.lockIfOpenNear(issueId, categoryId, place.getY(), place.getX()).isPresent();
    }

    public List<MapIssue> inBox(MapBox box, Set<IssueStatus> statuses, Long categoryId, int limit) {
        return issues.findInBox(box.west(), box.south(), box.east(), box.north(),
                        statuses.stream().map(Enum::name).toList(), categoryId, limit).stream()
                .map(r -> new MapIssue(r.getId(), r.getCategory(), r.getStatus(), r.getClosureReason(),
                        r.getLatitude(), r.getLongitude(), r.getCreatedAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<Long, IssueSummary> summaries(Collection<Long> ids) {
        return issues.findWithCategory(ids).stream()
                .map(i -> new IssueSummary(
                        i.getId(), i.getCategory().getName(), i.getStatus(), i.getClosureReason()))
                .collect(Collectors.toMap(IssueSummary::id, summary -> summary));
    }
}
