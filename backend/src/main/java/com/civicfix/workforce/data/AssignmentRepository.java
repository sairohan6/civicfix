package com.civicfix.workforce.data;

import com.civicfix.workforce.domain.Assignment;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {

    List<Assignment> findByIssueIdInAndEndedAtIsNull(Collection<Long> issueIds);

    List<Assignment> findByWorkerIdAndEndedAtIsNull(Long workerId);

    boolean existsByIssueIdAndWorkerIdAndEndedAtIsNull(Long issueId, Long workerId);

    boolean existsByWorkerIdAndEndedAtIsNull(Long workerId);

    /** Runs at once, unlike a change to the entity, so the next insert meets a free unique index. */
    @Modifying
    @Query("update Assignment a set a.endedAt = :now where a.issueId = :issueId and a.endedAt is null")
    int endActive(long issueId, Instant now);

    @Query("""
            select a.workerId as workerId, count(a) as tasks from Assignment a
            where a.endedAt is null and a.workerId in :workerIds group by a.workerId
            """)
    List<TaskCount> countActive(Collection<Long> workerIds);

    interface TaskCount {
        Long getWorkerId();
        Long getTasks();
    }
}
