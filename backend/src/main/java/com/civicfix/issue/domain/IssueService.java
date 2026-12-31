package com.civicfix.issue.domain;

import com.civicfix.common.errors.InvalidFieldException;
import com.civicfix.common.errors.NotFoundException;
import com.civicfix.common.paging.Sorting;
import com.civicfix.identity.domain.Admin;
import com.civicfix.identity.domain.UserService;
import com.civicfix.issue.data.CategoryRepository;
import com.civicfix.issue.data.CivicIssueRepository;
import com.civicfix.issue.data.IssueCount;
import com.civicfix.issue.data.StatusHistoryRepository;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.locationtech.jts.geom.Point;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.jpa.domain.Specification;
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

    /** Few enough that the numbers do not cover each other on a phone. */
    private static final int MAP_COLUMNS = 6;
    private static final int MAP_ROWS = 5;

    /** Above this the queue says "more than". Counting a million rows for one page took most of its time. */
    private static final int MAX_COUNTED = 10_000;

    private final CategoryRepository categories;
    private final CivicIssueRepository issues;
    private final IssueCount count;
    private final MapCells cells;
    private final StatusHistoryRepository history;
    private final UserService users;
    private final Clock clock;

    IssueService(
            CategoryRepository categories,
            CivicIssueRepository issues,
            IssueCount count,
            MapCells cells,
            StatusHistoryRepository history,
            UserService users,
            Clock clock) {
        this.categories = categories;
        this.issues = issues;
        this.count = count;
        this.cells = cells;
        this.history = history;
        this.users = users;
        this.clock = clock;
    }

    public List<Category> categories() {
        return categories.findAll(Sort.by("name"));
    }

    /** @param id null for a new category. The caller has checked who may do this. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Category saveCategory(Long id, CategoryRules rules) {
        categories.findByNameIgnoreCase(rules.name()).filter(other -> !other.getId().equals(id)).ifPresent(other -> {
            throw new InvalidFieldException("name", "This name is already used.");
        });
        if (id == null) {
            return categories.saveAndFlush(new Category(rules));
        }
        Category category = categories.findById(id).orElseThrow(() -> new NotFoundException("Category not found."));
        category.change(rules);
        return categories.saveAndFlush(category);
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
                        r.getLatitude(), r.getLongitude(), r.getCreatedAt(), r.getResolutionRound()))
                .toList();
    }

    /** For a box with too many issues to show one by one. */
    public List<MapGroup> groupsInBox(MapBox box, Set<IssueStatus> statuses, Long categoryId) {
        if (cells.suit(box)) {
            return cells.groups(box, statuses, categoryId, MAP_COLUMNS, MAP_ROWS);
        }
        return issues.countInBox(box.west(), box.south(), box.east(), box.north(),
                        statuses.stream().map(Enum::name).toList(), categoryId, MAP_COLUMNS, MAP_ROWS).stream()
                .map(r -> new MapGroup(r.getCount(), r.getLatitude(), r.getLongitude())).toList();
    }

    @Transactional(readOnly = true)
    public Map<Long, IssueSummary> summaries(Collection<Long> ids) {
        return issues.findWithCategory(ids).stream()
                .map(i -> new IssueSummary(
                        i.getId(), i.getCategory().getName(), i.getStatus(), i.getClosureReason()))
                .collect(Collectors.toMap(IssueSummary::id, summary -> summary));
    }

    /** Highest priority first by default. A department admin only ever gets their own department. */
    public Page<StaffIssue> queue(Admin admin, QueueFilter filter, Pageable pageable) {
        Long departmentId = filter.departmentId();
        if (departmentId != null && !admin.manages(departmentId)) {
            throw new AccessDeniedException("Another department's queue");
        }
        Long department = departmentId != null ? departmentId : admin.departmentId();
        // Only the conditions that are asked for, so that PostgreSQL can plan each combination on its own.
        Specification<CivicIssue> wanted = (issue, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            all.add(issue.get("status").in(filter.statuses()));
            if (department != null) {
                all.add(cb.equal(issue.get("departmentId"), department));
            }
            if (filter.categoryId() != null) {
                all.add(cb.equal(issue.get("category").get("id"), filter.categoryId()));
            }
            if (filter.severity() != null) {
                all.add(cb.equal(issue.get("severity"), filter.severity()));
            }
            if (filter.onlyOverdue()) {
                all.add(issue.get("status").in(IssueStatus.OPEN));
                all.add(cb.lessThan(issue.get("dueAt"), clock.instant()));
            }
            if (filter.issueIds() != null) {
                all.add(issue.get("id").in(filter.issueIds()));
            }
            return cb.and(all.toArray(Predicate[]::new));
        };
        Pageable page = Sorting.allowOnly(pageable, Set.of("priorityScore", "dueAt", "createdAt"));
        // The category comes with each issue instead of one by one afterwards.
        List<StaffIssue> found = issues.findBy(wanted, query -> query.project("category").slice(page))
                .map(this::toStaffIssue).getContent();
        return new PageImpl<>(found, page, count.upTo(MAX_COUNTED + 1, wanted));
    }

    @Transactional(readOnly = true)
    public StaffIssue forAdmin(Admin admin, long issueId) {
        CivicIssue issue = issues.findById(issueId).orElseThrow(() -> new NotFoundException("Issue not found."));
        if (!admin.manages(issue.getDepartmentId())) {
            throw new AccessDeniedException("The issue belongs to another department");
        }
        return toStaffIssue(issue);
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

    /** What anyone may know about one issue, or nothing if it is not public. */
    @Transactional(readOnly = true)
    public Optional<MapIssue> publicIssue(long id) {
        return issues.findById(id).filter(CivicIssue::isPublic).map(i -> new MapIssue(
                i.getId(), i.getCategory().getName(), i.getStatus(), i.getClosureReason(), i.getLocation().getY(),
                i.getLocation().getX(), i.getCreatedAt(), i.getResolutionRound()));
    }

    /** Steps where the status changed. Without notes. */
    public List<PublicStep> publicSteps(long issueId) {
        return timeline(issueId).stream().filter(e -> e.from() != e.to())
                .map(e -> new PublicStep(e.to(), e.at())).toList();
    }

    /** For a worker's tasks. The caller has checked whose they are. */
    @Transactional(readOnly = true)
    public List<StaffIssue> forStaff(Collection<Long> ids) {
        return issues.findWithCategory(ids).stream().map(this::toStaffIssue).toList();
    }

    public Optional<IssueLifecycleService.Awaiting> awaiting(long issueId) {
        return issues.findById(issueId).filter(i -> i.getStatus() == IssueStatus.RESOLVED).map(CivicIssue::toAwaiting);
    }

    public boolean isPublic(long issueId) {
        return issues.findById(issueId).filter(CivicIssue::isPublic).isPresent();
    }

    /**
     * New issues of the same category that appeared next to an issue after it was marked as fixed, where
     * either of the two is in {@code ids}. People report again instead of disputing, so this is a sign
     * that the repair may have failed. An admin decides what it means.
     */
    public List<FailedFixHint> failedFixHints(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return issues.findFailedFixHints(ids).stream()
                .map(r -> new FailedFixHint(r.getNewIssueId(), r.getResolvedIssueId())).toList();
    }

    /** How far a place is from the issue, in metres. */
    public double distance(long issueId, double latitude, double longitude) {
        return issues.distanceTo(issueId, latitude, longitude);
    }

    private StaffIssue toStaffIssue(CivicIssue i) {
        boolean overdue = IssueStatus.OPEN.contains(i.getStatus()) && i.getDueAt().isBefore(clock.instant());
        return new StaffIssue(i.getId(), i.getVersion(), i.getCategory().getName(), i.getDepartmentId(),
                i.getStatus(), i.getClosureReason(), i.getSeverity(), i.getLocation().getY(), i.getLocation().getX(),
                i.getCreatedAt(), i.getDueAt(), overdue, i.getMergedIntoId(),
                i.getResolutionRound(), i.getReopenCount(), i.getPriority());
    }
}
