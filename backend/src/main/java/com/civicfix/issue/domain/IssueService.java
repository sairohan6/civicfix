package com.civicfix.issue.domain;

import com.civicfix.common.errors.NotFoundException;
import com.civicfix.common.paging.Sorting;
import com.civicfix.identity.domain.Admin;
import com.civicfix.identity.domain.UserService;
import com.civicfix.issue.data.CategoryRepository;
import com.civicfix.issue.data.CivicIssueRepository;
import com.civicfix.issue.data.StatusHistoryRepository;
import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.locationtech.jts.geom.Point;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Read side of the issue module. */
@Service
public class IssueService {

    /** Not more than the smallest category radius (20 m), so switching category still offers the issue. */
    private static final double OTHER_CATEGORY_RADIUS_M = 15;

    /** Wider than any category's radius, because GPS errors can put one problem in two places. */
    private static final double MERGE_RADIUS_M = 100;

    private final CategoryRepository categories;
    private final CivicIssueRepository issues;
    private final StatusHistoryRepository history;
    private final UserService users;
    private final Clock clock;

    IssueService(
            CategoryRepository categories,
            CivicIssueRepository issues,
            StatusHistoryRepository history,
            UserService users,
            Clock clock) {
        this.categories = categories;
        this.issues = issues;
        this.history = history;
        this.users = users;
        this.clock = clock;
    }

    public List<Category> categories() {
        return categories.findAll(Sort.by("name"));
    }

    public boolean categoryExists(long id) {
        return categories.existsById(id);
    }

    public List<OpenIssue> openNear(long categoryId, Point place) {
        return toOpenIssues(issues.findOpenNear(categoryId, place.getY(), place.getX()));
    }

    /** People file one problem under different categories, so these are worth showing, but only as a hint. */
    public List<OpenIssue> openNearInOtherCategories(long categoryId, Point place) {
        return toOpenIssues(issues.findOpenNearInOtherCategories(
                categoryId, place.getY(), place.getX(), OTHER_CATEGORY_RADIUS_M));
    }

    private static List<OpenIssue> toOpenIssues(List<CivicIssueRepository.NearbyRow> rows) {
        return rows.stream()
                .map(r -> new OpenIssue(r.getId(), r.getCategoryId(), r.getCategory(), r.getStatus(),
                        r.getDistanceM(), r.getCreatedAt()))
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

    /** Most urgent deadline first by default. A department admin only ever gets their own department. */
    public Page<AdminIssue> queue(Admin admin, Set<IssueStatus> statuses, Long departmentId, Pageable pageable) {
        if (departmentId != null && !admin.manages(departmentId)) {
            throw new AccessDeniedException("Another department's queue");
        }
        Long department = departmentId != null ? departmentId : admin.departmentId();
        return issues.findQueue(statuses, department, Sorting.allowOnly(pageable, Set.of("dueAt", "createdAt")))
                .map(this::toAdminIssue);
    }

    @Transactional(readOnly = true)
    public AdminIssue forAdmin(Admin admin, long issueId) {
        CivicIssue issue = issues.findById(issueId).orElseThrow(() -> new NotFoundException("Issue not found."));
        if (!admin.manages(issue.getDepartmentId())) {
            throw new AccessDeniedException("The issue belongs to another department");
        }
        return toAdminIssue(issue);
    }

    public boolean canManage(long userId, long issueId) {
        return users.findAdmin(userId)
                .flatMap(admin -> issues.findById(issueId).filter(i -> admin.manages(i.getDepartmentId())))
                .isPresent();
    }

    /** Possible duplicates of the issue that this admin may merge it with. */
    public List<OpenIssue> openAround(Admin admin, long issueId) {
        return toOpenIssues(issues.findOpenAround(issueId, admin.departmentId(), MERGE_RADIUS_M));
    }

    public List<TimelineEntry> timeline(long issueId) {
        return history.findByIssueIdOrderByCreatedAtAscIdAsc(issueId).stream().map(StatusHistory::toEntry).toList();
    }

    private AdminIssue toAdminIssue(CivicIssue i) {
        boolean overdue = IssueStatus.OPEN.contains(i.getStatus()) && i.getDueAt().isBefore(clock.instant());
        return new AdminIssue(i.getId(), i.getVersion(), i.getCategory().getName(), i.getDepartmentId(),
                i.getStatus(), i.getClosureReason(), i.getSeverity(), i.getLocation().getY(), i.getLocation().getX(),
                i.getCreatedAt(), i.getDueAt(), overdue, i.getMergedIntoId());
    }
}
