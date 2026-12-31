package com.civicfix.workforce.domain;

import com.civicfix.common.errors.InvalidFieldException;
import com.civicfix.identity.domain.Admin;
import com.civicfix.identity.domain.AppUser;
import com.civicfix.identity.domain.Role;
import com.civicfix.identity.domain.UserService;
import com.civicfix.issue.domain.IssueLifecycleService;
import com.civicfix.workforce.data.AssignmentRepository;
import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AssignmentService {

    private final AssignmentRepository assignments;
    private final IssueLifecycleService lifecycle;
    private final UserService users;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    AssignmentService(
            AssignmentRepository assignments,
            IssueLifecycleService lifecycle,
            UserService users,
            ApplicationEventPublisher events,
            Clock clock) {
        this.assignments = assignments;
        this.lifecycle = lifecycle;
        this.users = users;
        this.events = events;
        this.clock = clock;
    }

    /** Gives the issue to a worker, taking it from whoever had it. */
    @Transactional
    public void assign(long adminId, long issueId, long version, long workerId) {
        Admin admin = users.requireAdmin(adminId);
        long departmentId = lifecycle.assign(admin, issueId, version);
        users.lock(workerId)
                .filter(u -> u.getRole() == Role.WORKER && u.getDepartmentId() == departmentId)
                .filter(u -> u.isEnabled() && u.isAvailable())
                .orElseThrow(() -> new InvalidFieldException(
                        "workerId", "Choose an available worker of this issue's department."));
        Long previous = activeWorkerIds(List.of(issueId)).get(issueId);
        if (previous != null && previous == workerId) {
            throw new InvalidFieldException("workerId", "This worker already has this issue.");
        }
        assignments.endActive(issueId, clock.instant());
        assignments.save(new Assignment(issueId, workerId, adminId, clock.instant()));
        events.publishEvent(new TaskChanged(issueId, workerId, previous));
    }

    /** Takes the task from its worker, if there is one, before the work is done. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void withdraw(long issueId) {
        Long worker = activeWorkerIds(List.of(issueId)).get(issueId);
        if (worker != null) {
            endActive(issueId);
            events.publishEvent(new TaskChanged(issueId, null, worker));
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void endActive(long issueId) {
        assignments.endActive(issueId, clock.instant());
    }

    /** Names of the current workers, by issue. */
    public Map<Long, String> workerNames(Collection<Long> issueIds) {
        Map<Long, Long> workers = activeWorkerIds(issueIds);
        Map<Long, String> names = users.byIds(workers.values()).stream()
                .collect(Collectors.toMap(AppUser::getId, AppUser::getFullName));
        return workers.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> names.get(e.getValue())));
    }

    private Map<Long, Long> activeWorkerIds(Collection<Long> issueIds) {
        return assignments.findByIssueIdInAndEndedAtIsNull(issueIds).stream()
                .collect(Collectors.toMap(Assignment::getIssueId, Assignment::getWorkerId));
    }
}
